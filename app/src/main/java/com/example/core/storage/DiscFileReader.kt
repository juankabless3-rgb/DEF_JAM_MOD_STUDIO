package com.example.core.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.StatFs
import android.provider.OpenableColumns
import com.example.core.disc.FormatUtils.toHexUpper
import com.example.core.disc.GameCubeFstParser
import com.example.core.disc.GameCubeHeaderParser
import com.example.core.model.DiscContainerFormat
import com.example.core.model.DiscImageRecord
import com.example.core.model.DiscVerificationState
import com.example.core.model.FstEntry
import com.example.core.model.FstParseResult
import com.example.core.model.HashProgress
import com.example.core.model.IntegrityHashResult
import com.example.core.model.StorageStats
import com.example.core.rvz.DolphinRvzBridge
import com.example.core.rvz.PendingNativeRvzBridge
import com.example.core.rvz.RvzHeaderParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.zip.CRC32

/**
 * Low-memory streaming reader & inspector for GameCube ISO and RVZ/WIA files via Android SAF.
 * Optimized for Samsung Galaxy A51 (Android 13): uses 64 KB buffers and FileChannel positional reads
 * so a 1.35 GB disc is never loaded into RAM.
 */
class DiscFileReader(
    private val context: Context,
    private val rvzBridge: DolphinRvzBridge = PendingNativeRvzBridge(),
) {
    private val ioBufferSize = 64 * 1024 // 64 KB streaming chunk

    fun takePersistableReadPermission(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
    }

    fun getDeviceStorageStats(): StorageStats {
        return runCatching {
            val stat = StatFs(context.filesDir.absolutePath)
            StorageStats(
                freeBytes = stat.availableBytes,
                totalBytes = stat.totalBytes,
            )
        }.getOrDefault(StorageStats(freeBytes = 0L, totalBytes = 0L))
    }

    data class ImportedDiscInspection(
        val record: DiscImageRecord,
        val fstResult: FstParseResult?,
    )

    suspend fun inspectDiscUri(
        uri: Uri,
        expectedFormat: DiscContainerFormat? = null,
    ): Result<ImportedDiscInspection> = withContext(Dispatchers.IO) {
        runCatching {
            val (displayName, reportedSize) = queryDisplayNameAndSize(uri)
            val readHeaderSize = maxOf(
                GameCubeHeaderParser.HEADER_SIZE_FULL,
                RvzHeaderParser.MIN_READ_SIZE + 64,
            )
            val prefixBytes = readRange(uri, 0L, readHeaderSize)
            if (prefixBytes.isEmpty()) {
                throw IllegalStateException("No se pudo leer contenido desde el archivo seleccionado.")
            }

            val ext = displayName.substringAfterLast('.', "").lowercase()
            val isRvzOrWia = RvzHeaderParser.isRvzOrWiaMagic(prefixBytes) ||
                ext == "rvz" || ext == "wia" ||
                expectedFormat == DiscContainerFormat.RVZ || expectedFormat == DiscContainerFormat.WIA

            if (isRvzOrWia && RvzHeaderParser.isRvzOrWiaMagic(prefixBytes)) {
                val rvzResult = RvzHeaderParser.parse(prefixBytes, reportedSize, rvzBridge)
                    .getOrThrow()
                val container = rvzResult.containerInfo
                val embedded = rvzResult.embeddedDiscHeader
                val format = if (container.magic == "WIA") DiscContainerFormat.WIA else DiscContainerFormat.RVZ
                val state = when {
                    !container.header1HashValid -> DiscVerificationState.INVALID_MAGIC
                    embedded != null && embedded.hasValidGameCubeMagic -> DiscVerificationState.RVZ_PARTIAL
                    embedded != null && embedded.hasValidWiiMagic -> DiscVerificationState.INVALID_MAGIC
                    else -> DiscVerificationState.RVZ_PARTIAL
                }

                val record = DiscImageRecord(
                    uriString = uri.toString(),
                    fileName = displayName,
                    format = format,
                    fileSizeBytes = reportedSize,
                    verificationState = state,
                    gameId = embedded?.gameId.orEmpty().ifBlank { container.magic },
                    title = embedded?.displayTitle ?: displayName.substringBeforeLast('.'),
                    regionCode = embedded?.regionCode?.toString().orEmpty(),
                    regionLabel = embedded?.regionLabel ?: "N/D (RVZ)",
                    consoleLabel = embedded?.consoleType?.label ?: container.discType.label,
                    makerCode = embedded?.makerCode.orEmpty(),
                    makerName = embedded?.makerName ?: "Desconocido",
                    revision = embedded?.revision ?: 0,
                    discNumber = embedded?.discNumber ?: 1,
                    dolOffset = 0L,
                    fstOffset = 0L,
                    fstSize = 0L,
                    fstFileCount = null,
                    fstDirectoryCount = null,
                    crc32Hex = null,
                    sha1Hex = null,
                    rvzCompressionLabel = container.compression.label,
                    rvzOriginalSizeBytes = container.originalIsoSize,
                    rvzChunkSizeBytes = container.chunkSizeBytes,
                    rvzVersionLabel = container.versionLabel,
                    rvzHeaderHashValid = container.header1HashValid,
                    validationNote = container.statusNote,
                    lastAnalyzedAtMillis = null,
                    importedAtMillis = System.currentTimeMillis(),
                    isDefJamTitle = embedded?.isDefJamTitle == true,
                    isActive = true,
                )
                return@runCatching ImportedDiscInspection(record = record, fstResult = null)
            }

            if (prefixBytes.size < GameCubeHeaderParser.HEADER_SIZE_FULL) {
                throw IllegalArgumentException(
                    "Archivo demasiado pequeño (${prefixBytes.size} bytes). Una ISO de GameCube válida requiere al menos ${GameCubeHeaderParser.HEADER_SIZE_FULL} bytes de cabecera."
                )
            }

            val header = GameCubeHeaderParser.parse(prefixBytes)
            val format = if (ext == "rvz") DiscContainerFormat.RVZ else DiscContainerFormat.ISO

            val fstResult: FstParseResult?
            val verificationState: DiscVerificationState
            val validationNote: String

            when {
                header.hasValidWiiMagic && !header.hasValidGameCubeMagic -> {
                    fstResult = null
                    verificationState = DiscVerificationState.INVALID_MAGIC
                    validationNote = "Se detectó una imagen de Nintendo Wii (magic 0x5D1C9EA3). Def Jam Mod Studio requiere GameCube (0xC2339F3D)."
                }
                !header.hasValidGameCubeMagic -> {
                    fstResult = null
                    verificationState = DiscVerificationState.INVALID_MAGIC
                    validationNote = "Firma GameCube inválida (encontrado 0x${"%08X".format(header.magicWord)}, esperado 0xC2339F3D). No se declara la ROM como válida."
                }
                header.fstOffset <= 0L || header.fstSize <= 0L -> {
                    fstResult = null
                    verificationState = DiscVerificationState.ERROR
                    validationNote = "Cabecera GameCube detectada, pero el offset/tamaño de la tabla FST es cero."
                }
                header.fstSize > GameCubeFstParser.MAX_FST_BYTES -> {
                    fstResult = null
                    verificationState = DiscVerificationState.ERROR
                    validationNote = "Tamaño FST sospechosamente grande (${header.fstSize} bytes). Lectura bloqueada para proteger la memoria."
                }
                reportedSize > 0L && header.fstOffset + header.fstSize > reportedSize -> {
                    fstResult = null
                    verificationState = DiscVerificationState.ERROR
                    validationNote = "La tabla FST apunta fuera del tamaño real del archivo (${reportedSize} bytes). El archivo puede estar truncado."
                }
                else -> {
                    val fstBytes = readRange(uri, header.fstOffset, header.fstSize.toInt())
                    val parsed = GameCubeFstParser.parse(fstBytes, reportedSize)
                    if (parsed.isSuccess) {
                        fstResult = parsed.getOrThrow()
                        verificationState = DiscVerificationState.HEADER_VALID
                        validationNote = if (fstResult.warnings.isEmpty()) {
                            "Cabecera GameCube (0xC2339F3D) y tabla FST leídas correctamente (${fstResult.fileCount} archivos). Ejecuta ANALIZAR ROM para verificar CRC32 y SHA-1."
                        } else {
                            "FST leída con ${fstResult.warnings.size} advertencia(s). Revisa el explorador FST y ejecuta ANALIZAR ROM."
                        }
                    } else {
                        fstResult = null
                        verificationState = DiscVerificationState.ERROR
                        validationNote = "Error al leer FST: ${parsed.exceptionOrNull()?.message}"
                    }
                }
            }

            val record = DiscImageRecord(
                uriString = uri.toString(),
                fileName = displayName,
                format = format,
                fileSizeBytes = reportedSize,
                verificationState = verificationState,
                gameId = header.gameId,
                title = header.displayTitle,
                regionCode = header.regionCode.toString(),
                regionLabel = header.regionLabel,
                consoleLabel = header.consoleType.label,
                makerCode = header.makerCode,
                makerName = header.makerName,
                revision = header.revision,
                discNumber = header.discNumber,
                dolOffset = header.dolOffset,
                fstOffset = header.fstOffset,
                fstSize = header.fstSize,
                fstFileCount = fstResult?.fileCount,
                fstDirectoryCount = fstResult?.directoryCount,
                crc32Hex = null,
                sha1Hex = null,
                rvzCompressionLabel = null,
                rvzOriginalSizeBytes = null,
                rvzChunkSizeBytes = null,
                rvzVersionLabel = null,
                rvzHeaderHashValid = null,
                validationNote = validationNote,
                lastAnalyzedAtMillis = null,
                importedAtMillis = System.currentTimeMillis(),
                isDefJamTitle = header.isDefJamTitle,
                isActive = true,
            )

            ImportedDiscInspection(record = record, fstResult = fstResult)
        }
    }

    suspend fun loadFstForDisc(disc: DiscImageRecord): Result<FstParseResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (disc.format == DiscContainerFormat.RVZ || disc.format == DiscContainerFormat.WIA) {
                throw UnsupportedOperationException(
                    "La lectura FST directa en contenedores ${disc.format.label} requiere la biblioteca nativa Dolphin (DiscIO/Zstd) aún pendiente de integración."
                )
            }
            if (disc.fstOffset <= 0L || disc.fstSize <= 0L) {
                throw IllegalStateException("Este disco no contiene offsets FST válidos.")
            }
            if (disc.fstSize > GameCubeFstParser.MAX_FST_BYTES) {
                throw IllegalStateException("Tabla FST demasiado grande para cargar en memoria de forma segura.")
            }
            val uri = Uri.parse(disc.uriString)
            val fstBytes = readRange(uri, disc.fstOffset, disc.fstSize.toInt())
            GameCubeFstParser.parse(fstBytes, disc.fileSizeBytes).getOrThrow()
        }
    }

    suspend fun computeHashes(
        uri: Uri,
        totalBytes: Long,
        onProgress: (HashProgress) -> Unit,
    ): Result<IntegrityHashResult> = withContext(Dispatchers.IO) {
        runCatching {
            val start = System.currentTimeMillis()
            val crc = CRC32()
            val sha1 = MessageDigest.getInstance("SHA-1")
            val buffer = ByteArray(ioBufferSize)
            var processed = 0L
            var lastReportAt = 0L

            context.contentResolver.openInputStream(uri)?.use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read <= 0) break
                    crc.update(buffer, 0, read)
                    sha1.update(buffer, 0, read)
                    processed += read
                    val now = System.currentTimeMillis()
                    if (now - lastReportAt >= 120L || (totalBytes > 0L && processed >= totalBytes)) {
                        lastReportAt = now
                        onProgress(
                            HashProgress(
                                bytesProcessed = processed,
                                totalBytes = maxOf(totalBytes, processed),
                                stageLabel = "Calculando CRC32 y SHA-1",
                            )
                        )
                    }
                }
            } ?: throw IllegalStateException("No se pudo abrir el archivo. Vuelve a importarlo para renovar permisos.")

            IntegrityHashResult(
                crc32Hex = "%08X".format(crc.value),
                sha1Hex = sha1.digest().toHexUpper(),
                bytesHashed = processed,
                elapsedMillis = (System.currentTimeMillis() - start).coerceAtLeast(1L),
            )
        }
    }

    suspend fun extractFstEntryToUri(
        discUri: Uri,
        entry: FstEntry,
        targetUri: Uri,
        onProgress: (HashProgress) -> Unit,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            require(!entry.isDirectory) { "No se puede extraer una carpeta directamente." }
            val out = context.contentResolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("No se pudo abrir el archivo destino.")
            out.use { output ->
                copyRange(discUri, entry.discOffset, entry.sizeBytes, output, onProgress)
            }
        }
    }

    suspend fun readRange(uri: Uri, offset: Long, length: Int): ByteArray = withContext(Dispatchers.IO) {
        require(length >= 0) { "Longitud inválida: $length" }
        if (length == 0) return@withContext ByteArray(0)

        // Try direct positional FileChannel read first (fast O(1) seek on Galaxy A51 flash storage)
        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
            pfd.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                    val available = (channel.size() - offset).coerceAtLeast(0L)
                    if (available > 0L) {
                        val toRead = minOf(available, length.toLong()).toInt()
                        val dst = ByteBuffer.allocate(toRead)
                        var pos = offset
                        while (dst.hasRemaining()) {
                            val read = channel.read(dst, pos)
                            if (read <= 0) break
                            pos += read
                        }
                        return@withContext dst.array().copyOf(dst.position())
                    }
                }
            }
        }

        // Fallback streaming skip if provider does not expose a seekable FD
        context.contentResolver.openInputStream(uri)?.use { stream ->
            skipFully(stream, offset)
            val result = ByteArray(length)
            var filled = 0
            while (filled < length) {
                val read = stream.read(result, filled, length - filled)
                if (read <= 0) break
                filled += read
            }
            return@withContext if (filled == length) result else result.copyOf(filled)
        } ?: throw IllegalStateException("No se pudo abrir flujo de lectura para $uri.")
    }

    private suspend fun copyRange(
        uri: Uri,
        offset: Long,
        length: Long,
        output: OutputStream,
        onProgress: (HashProgress) -> Unit,
    ): Long {
        var remaining = length
        var copied = 0L
        val buffer = ByteArray(ioBufferSize)
        var lastReportAt = 0L

        val pfd = runCatching { context.contentResolver.openFileDescriptor(uri, "r") }.getOrNull()
        if (pfd != null) {
            pfd.use { descriptor ->
                FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                    var pos = offset
                    val bb = ByteBuffer.wrap(buffer)
                    while (remaining > 0L) {
                        currentCoroutineContext().ensureActive()
                        bb.clear()
                        bb.limit(minOf(remaining, buffer.size.toLong()).toInt())
                        val read = channel.read(bb, pos)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        pos += read
                        copied += read
                        remaining -= read
                        val now = System.currentTimeMillis()
                        if (now - lastReportAt >= 120L || remaining == 0L) {
                            lastReportAt = now
                            onProgress(HashProgress(copied, length, "Extrayendo archivo"))
                        }
                    }
                    output.flush()
                    return copied
                }
            }
        }

        context.contentResolver.openInputStream(uri)?.use { stream ->
            skipFully(stream, offset)
            while (remaining > 0L) {
                currentCoroutineContext().ensureActive()
                val toRead = minOf(remaining, buffer.size.toLong()).toInt()
                val read = stream.read(buffer, 0, toRead)
                if (read <= 0) break
                output.write(buffer, 0, read)
                copied += read
                remaining -= read
                val now = System.currentTimeMillis()
                if (now - lastReportAt >= 120L || remaining == 0L) {
                    lastReportAt = now
                    onProgress(HashProgress(copied, length, "Extrayendo archivo"))
                }
            }
            output.flush()
            return copied
        } ?: throw IllegalStateException("No se pudo abrir archivo fuente para extracción.")
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(16 * 1024)
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val read = stream.read(discard, 0, minOf(remaining, discard.size.toLong()).toInt())
                if (read <= 0) break
                remaining -= read
            }
        }
    }

    private fun queryDisplayNameAndSize(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "disc_image.iso"
        var size = -1L
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                    name = cursor.getString(nameIdx)
                }
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx)
                }
            }
        }
        if (size <= 0L) {
            runCatching {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                    if (pfd.statSize > 0L) size = pfd.statSize
                }
            }
        }
        return name to size.coerceAtLeast(0L)
    }

    suspend fun inspectDolHeader(disc: DiscImageRecord): Result<com.example.core.disc.DolHeaderInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(disc.format == DiscContainerFormat.ISO && disc.dolOffset > 0L) {
                    "Este disco no expone un offset DOL directo legible."
                }
                val bytes = readRange(Uri.parse(disc.uriString), disc.dolOffset, com.example.core.disc.GameCubeDolParser.DOL_HEADER_SIZE)
                com.example.core.disc.GameCubeDolParser.parse(bytes).getOrThrow()
            }
        }

    suspend fun inspectFstEntryHeader(
        disc: DiscImageRecord,
        entry: FstEntry,
        maxBytes: Int = 4096,
    ): Result<com.example.core.disc.ResourceInspectionReport> = withContext(Dispatchers.IO) {
        runCatching {
            require(!entry.isDirectory) { "Selecciona un archivo para inspeccionar su cabecera binaria." }
            val toRead = minOf(entry.sizeBytes, maxBytes.toLong()).toInt().coerceAtLeast(0)
            val prefix = if (toRead == 0) ByteArray(0) else readRange(Uri.parse(disc.uriString), entry.discOffset, toRead)
            com.example.core.disc.BinaryResourceInspector.inspect(entry.name, entry.sizeBytes, prefix)
        }
    }

    suspend fun exportMultipleFstEntriesToZip(
        discUri: Uri,
        entries: List<FstEntry>,
        targetUri: Uri,
        onProgress: (HashProgress) -> Unit,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val files = entries.filter { !it.isDirectory }
            require(files.isNotEmpty()) { "No hay archivos seleccionados para exportar." }
            val totalBytes = files.sumOf { it.sizeBytes.coerceAtLeast(0L) }.coerceAtLeast(1L)
            var exportedBytes = 0L
            val out = context.contentResolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("No se pudo abrir el archivo ZIP destino.")

            java.util.zip.ZipOutputStream(java.io.BufferedOutputStream(out)).use { zos ->
                for ((idx, entry) in files.withIndex()) {
                    currentCoroutineContext().ensureActive()
                    val entryPath = entry.fullPath.removePrefix("/").ifBlank { entry.name }
                    zos.putNextEntry(java.util.zip.ZipEntry(entryPath))
                    val copied = copyRange(discUri, entry.discOffset, entry.sizeBytes, zos) { sub ->
                        onProgress(
                            HashProgress(
                                bytesProcessed = (exportedBytes + sub.bytesProcessed).coerceAtMost(totalBytes),
                                totalBytes = totalBytes,
                                stageLabel = "ZIP (${idx + 1}/${files.size}): ${entry.name}",
                            )
                        )
                    }
                    exportedBytes += copied
                    zos.closeEntry()
                }
                zos.flush()
            }
            exportedBytes
        }
    }

    suspend fun compareFstEntryWithExternalUri(
        discUri: Uri,
        entry: FstEntry,
        externalUri: Uri,
        onProgress: (HashProgress) -> Unit,
    ): Result<com.example.core.model.BinaryComparisonResult> = withContext(Dispatchers.IO) {
        runCatching {
            val (_, extSize) = queryDisplayNameAndSize(externalUri)
            val origSize = entry.sizeBytes.coerceAtLeast(0L)
            val totalWork = maxOf(origSize, extSize, 1L)

            val origCrc = CRC32()
            val origSha1 = MessageDigest.getInstance("SHA-1")
            val replCrc = CRC32()
            val replSha1 = MessageDigest.getInstance("SHA-1")

            var matching = 0L
            var compared = 0L
            var firstDiff: Long? = null
            var offset = 0L
            val chunkSize = ioBufferSize
            val bufA = ByteArray(chunkSize)
            val bufB = ByteArray(chunkSize)

            val extStream = context.contentResolver.openInputStream(externalUri)
                ?: throw IllegalStateException("No se pudo abrir el archivo externo.")

            extStream.use { extIn ->
                val pfd = runCatching { context.contentResolver.openFileDescriptor(discUri, "r") }.getOrNull()
                if (pfd != null) {
                    pfd.use { descriptor ->
                        FileInputStream(descriptor.fileDescriptor).channel.use { channel ->
                            var origRemaining = origSize
                            var pos = entry.discOffset
                            var extEof = false

                            while (origRemaining > 0L || !extEof) {
                                currentCoroutineContext().ensureActive()
                                val rA = if (origRemaining > 0L) {
                                    val bb = ByteBuffer.wrap(bufA, 0, minOf(origRemaining, chunkSize.toLong()).toInt())
                                    val n = channel.read(bb, pos)
                                    if (n > 0) {
                                        pos += n
                                        origRemaining -= n
                                        origCrc.update(bufA, 0, n)
                                        origSha1.update(bufA, 0, n)
                                    } else {
                                        origRemaining = 0L
                                    }
                                    n.coerceAtLeast(0)
                                } else 0

                                val rB = if (!extEof) {
                                    val n = extIn.read(bufB, 0, chunkSize)
                                    if (n > 0) {
                                        replCrc.update(bufB, 0, n)
                                        replSha1.update(bufB, 0, n)
                                    } else {
                                        extEof = true
                                    }
                                    n.coerceAtLeast(0)
                                } else 0

                                val overlap = minOf(rA, rB)
                                for (i in 0 until overlap) {
                                    if (bufA[i] == bufB[i]) {
                                        matching++
                                    } else if (firstDiff == null) {
                                        firstDiff = offset + i
                                    }
                                }
                                if (firstDiff == null && rA != rB) {
                                    firstDiff = offset + overlap
                                }
                                compared += maxOf(rA, rB)
                                offset += maxOf(rA, rB)
                                onProgress(HashProgress(compared.coerceAtMost(totalWork), totalWork, "Comparando byte a byte"))
                            }
                        }
                    }
                } else {
                    throw IllegalStateException("El proveedor de archivo ISO no permite lectura por offset para comparación.")
                }
            }

            val finalOrigSha1 = origSha1.digest().toHexUpper()
            val finalReplSha1 = replSha1.digest().toHexUpper()
            val finalExtSize = if (extSize > 0L) extSize else compared
            com.example.core.model.BinaryComparisonResult(
                originalSizeBytes = origSize,
                replacementSizeBytes = finalExtSize,
                originalCrc32 = "%08X".format(origCrc.value),
                originalSha1 = finalOrigSha1,
                replacementCrc32 = "%08X".format(replCrc.value),
                replacementSha1 = finalReplSha1,
                bytesCompared = compared,
                matchingBytes = matching,
                firstDiffOffset = firstDiff,
                isIdentical = origSize == finalExtSize && finalOrigSha1 == finalReplSha1,
                fitsInOriginalSlot = finalExtSize <= origSize,
                alignedTo32Bytes = (finalExtSize % 32L) == 0L,
            )
        }
    }

    suspend fun stageExternalFile(
        sourceUri: Uri,
        subFolder: String,
        targetFileName: String? = null,
    ): Result<Triple<java.io.File, String, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val (origName, _) = queryDisplayNameAndSize(sourceUri)
            val cleanName = com.example.core.disc.FormatUtils.sanitizeFileName(targetFileName ?: origName)
            val dir = java.io.File(context.filesDir, "staged/$subFolder").apply { mkdirs() }
            val outFile = java.io.File(dir, "${System.currentTimeMillis()}_$cleanName")
            val crc = CRC32()
            val sha1 = MessageDigest.getInstance("SHA-1")
            val buf = ByteArray(ioBufferSize)
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: throw IllegalStateException("No se pudo abrir el archivo externo.")
            input.use { src ->
                java.io.FileOutputStream(outFile).use { dst ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = src.read(buf)
                        if (read <= 0) break
                        dst.write(buf, 0, read)
                        crc.update(buf, 0, read)
                        sha1.update(buf, 0, read)
                    }
                    dst.flush()
                }
            }
            Triple(outFile, "%08X".format(crc.value), sha1.digest().toHexUpper())
        }
    }
}
