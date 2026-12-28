package com.example.core.iso

import com.example.core.disc.FormatUtils
import com.example.core.disc.FormatUtils.toHexUpper
import com.example.core.disc.GameCubeFstParser
import com.example.core.disc.GameCubeHeaderParser
import com.example.core.model.HashProgress
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileInputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

data class IsoBuildReport(
    val outputSizeBytes: Long,
    val sha256Hex: String,
    val replacedFileCount: Int,
    val totalFileCount: Int,
    val newFstOffset: Long,
    val newFstSize: Long,
    val integrityValid: Boolean,
    val warnings: List<String>,
    val executablePatchApplied: Boolean = false,
)

/**
 * REAL Pure-Kotlin Nintendo GameCube ISO (GCM) FST Rebuilder & Streaming Disc Generator (Phase 9).
 * - Never modifies the original source ISO.
 * - Streams unmodified files directly in 64 KB chunks from RandomAccessFile/FileChannel.
 * - Aligns every disc file to 32 bytes (0x20) per GameCube optical disc layout requirements.
 * - Rebuilds `fst.bin` offsets/sizes, updates header 0x424..0x42F, computes SHA-256, and verifies output.
 */
object GameCubeIsoBuilder {
    private const val CHUNK_SIZE = 64 * 1024
    private const val ALIGN_BYTES = 32L

    suspend fun rebuildIsoFromFile(
        sourceIso: File,
        outputIso: File,
        replacementsByFstPath: Map<String, File>,
        patchedMainDol: File? = null,
        onProgress: (HashProgress) -> Unit = {},
    ): Result<IsoBuildReport> = runCatching {
        require(sourceIso.exists() && sourceIso.isFile) { "ISO origen no encontrada." }
        require(sourceIso.absolutePath != outputIso.absolutePath) { "No se permite sobrescribir la ISO original." }

        val srcSize = sourceIso.length()
        require(srcSize >= GameCubeHeaderParser.HEADER_SIZE_FULL) { "ISO origen demasiado pequeña." }

        val header = ByteArray(GameCubeHeaderParser.HEADER_SIZE_FULL)
        RandomAccessFile(sourceIso, "r").use { raf ->
            raf.seek(0L)
            raf.readFully(header)
            val parsedHeader = GameCubeHeaderParser.parse(header)
            require(parsedHeader.hasValidGameCubeMagic) { "Firma GameCube inválida (esperado 0xC2339F3D)." }
            require(parsedHeader.fstOffset > 0L && parsedHeader.fstSize > 0L) { "Offsets FST inválidos." }
            require(parsedHeader.fstOffset + parsedHeader.fstSize <= srcSize) { "Tabla FST fuera de límites." }

            if (patchedMainDol != null) {
                require(patchedMainDol.isFile) { "main.dol parcheado no encontrado." }
                val dolInfo = GameCubeDolExtractor.inspect( sourceIso ).getOrThrow()
                require(patchedMainDol.length() == dolInfo.sizeBytes) {
                    "El main.dol parcheado debe conservar exactamente el tamaño original."
                }
            }

            val origFstOffset = parsedHeader.fstOffset
            val origFstSize = parsedHeader.fstSize.toInt()
            val origFstBytes = ByteArray(origFstSize)
            raf.seek(origFstOffset)
            raf.readFully(origFstBytes)

            val parsedFst = GameCubeFstParser.parse(origFstBytes, srcSize).getOrThrow()
            val fileEntries = parsedFst.entries.filter { !it.isDirectory }
            val minFileOffset = fileEntries.minOfOrNull { it.discOffset } ?: (origFstOffset + origFstSize)
            val dataAreaStart = alignUp(maxOf(minFileOffset, origFstOffset + origFstSize), ALIGN_BYTES)

            val totalWork = maxOf(srcSize, 1L)
            val newFstBytes = origFstBytes.copyOf()
            val warnings = mutableListOf<String>()

            // Normalize replacement lookup keys (lowercase, leading slash)
            val normalizedMap = replacementsByFstPath.entries.associate { (k, v) ->
                val norm = (if (k.startsWith("/")) k else "/$k").lowercase()
                norm to v
            }

            outputIso.parentFile?.mkdirs()
            val partFile = File(outputIso.parentFile, "${outputIso.name}.part")
            var replacedCount = 0

            try {
                RandomAccessFile(partFile, "rw").use { outRaf ->
                    outRaf.setLength(0L)

                    // 1. Copy system area [0x0000 .. dataAreaStart) in 64 KB chunks
                    val buf = ByteArray(CHUNK_SIZE)
                    raf.seek(0L)
                    var copiedSys = 0L
                    while (copiedSys < dataAreaStart) {
                        currentCoroutineContext().ensureActive()
                        val toRead = minOf(CHUNK_SIZE.toLong(), dataAreaStart - copiedSys).toInt()
                        val n = raf.read(buf, 0, toRead)
                        if (n <= 0) break
                        outRaf.write(buf, 0, n)
                        copiedSys += n
                        onProgress(HashProgress(copiedSys.coerceAtMost(totalWork), totalWork, "Copiando sistema (DOL/Apploader)"))
                    }

                    // Optional same-size executable patch. The original ISO remains read-only.
                    if (patchedMainDol != null) {
                        val dolInfo = GameCubeDolExtractor.inspect(sourceIso).getOrThrow()
                        RandomAccessFile(patchedMainDol, "r").use { dolInput ->
                            outRaf.seek(dolInfo.discOffset)
                            var remaining = dolInfo.sizeBytes
                            while (remaining > 0L) {
                                currentCoroutineContext().ensureActive()
                                val n = minOf(CHUNK_SIZE.toLong(), remaining).toInt()
                                dolInput.readFully(buf, 0, n)
                                outRaf.write(buf, 0, n)
                                remaining -= n
                            }
                        }
                    }

                    // 2. Stream every FST file aligned to 32 bytes; inject staged replacements
                    var writePos = outRaf.filePointer
                    var lastReport = 0L
                    val padBuf = ByteArray(ALIGN_BYTES.toInt())

                    for ((idx, entry) in parsedFst.entries.withIndex()) {
                        if (entry.isDirectory) continue
                        currentCoroutineContext().ensureActive()

                        val alignedPos = alignUp(writePos, ALIGN_BYTES)
                        val padLen = (alignedPos - writePos).toInt()
                        if (padLen > 0) {
                            outRaf.write(padBuf, 0, padLen)
                            writePos += padLen
                        }

                        val key = entry.fullPath.lowercase()
                        val replacement = normalizedMap[key]?.takeIf { it.exists() && it.isFile }
                        val newOffset = writePos
                        val newSize: Long

                        if (replacement != null) {
                            replacedCount++
                            FileInputStream(replacement).use { fis ->
                                var written = 0L
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val n = fis.read(buf)
                                    if (n <= 0) break
                                    outRaf.write(buf, 0, n)
                                    written += n
                                }
                                newSize = written
                            }
                        } else {
                            raf.seek(entry.discOffset)
                            var remaining = entry.sizeBytes
                            var written = 0L
                            while (remaining > 0L) {
                                currentCoroutineContext().ensureActive()
                                val toRead = minOf(CHUNK_SIZE.toLong(), remaining).toInt()
                                val n = raf.read(buf, 0, toRead)
                                if (n <= 0) {
                                    warnings.add("Archivo truncado al copiar: ${entry.fullPath}")
                                    break
                                }
                                outRaf.write(buf, 0, n)
                                remaining -= n
                                written += n
                            }
                            newSize = written
                        }

                        // Update 12-byte FST entry offset & size (big-endian)
                        val entryOff = idx * GameCubeFstParser.ENTRY_SIZE_BYTES
                        writeUInt32BE(newFstBytes, entryOff + 4, newOffset)
                        writeUInt32BE(newFstBytes, entryOff + 8, newSize)

                        writePos += newSize
                        val now = System.currentTimeMillis()
                        if (now - lastReport >= 120L) {
                            lastReport = now
                            onProgress(HashProgress(writePos.coerceAtMost(totalWork), totalWork, "Reconstruyendo FST: ${entry.name}"))
                        }
                    }

                    // 3. Write updated FST back into its reserved slot (keeps DOL/FST layout intact)
                    outRaf.seek(origFstOffset)
                    outRaf.write(newFstBytes)

                    // 4. Update FST size fields in header (0x424..0x42F)
                    val outHeader = header.copyOf()
                    writeUInt32BE(outHeader, 0x424, origFstOffset)
                    writeUInt32BE(outHeader, 0x428, newFstBytes.size.toLong())
                    writeUInt32BE(outHeader, 0x42C, maxOf(parsedHeader.fstMaxSize, newFstBytes.size.toLong()))
                    outRaf.seek(0L)
                    outRaf.write(outHeader)
                }

                if (outputIso.exists()) outputIso.delete()
                if (!partFile.renameTo(outputIso)) {
                    partFile.copyTo(outputIso, overwrite = true)
                    partFile.delete()
                }
            } catch (t: Throwable) {
                partFile.delete()
                throw t
            }

            // 5. Real Post-Build Integrity Check + SHA-256
            onProgress(HashProgress(0L, outputIso.length(), "Verificando integridad y SHA-256"))
            val verify = verifyRebuiltIso(outputIso, onProgress)
            IsoBuildReport(
                outputSizeBytes = outputIso.length(),
                sha256Hex = verify.sha256Hex,
                replacedFileCount = replacedCount,
                totalFileCount = fileEntries.size,
                newFstOffset = origFstOffset,
                newFstSize = newFstBytes.size.toLong(),
                integrityValid = verify.integrityValid,
                warnings = warnings + verify.warnings,
                executablePatchApplied = patchedMainDol != null,
            )
        }
    }

    data class IntegrityCheckResult(
        val integrityValid: Boolean,
        val sha256Hex: String,
        val warnings: List<String>,
    )

    suspend fun verifyRebuiltIso(
        isoFile: File,
        onProgress: (HashProgress) -> Unit = {},
    ): IntegrityCheckResult {
        val warnings = mutableListOf<String>()
        var structuralOk = false
        val size = isoFile.length()

        if (size >= GameCubeHeaderParser.HEADER_SIZE_FULL) {
            RandomAccessFile(isoFile, "r").use { raf ->
                val hdr = ByteArray(GameCubeHeaderParser.HEADER_SIZE_FULL)
                raf.readFully(hdr)
                val parsed = GameCubeHeaderParser.parse(hdr)
                if (!parsed.hasValidGameCubeMagic) {
                    warnings.add("Magic GameCube inválido tras reconstrucción.")
                } else if (parsed.fstOffset + parsed.fstSize > size) {
                    warnings.add("FST apunta fuera del tamaño generado.")
                } else {
                    val fst = ByteArray(parsed.fstSize.toInt())
                    raf.seek(parsed.fstOffset)
                    raf.readFully(fst)
                    val fstRes = GameCubeFstParser.parse(fst, size)
                    if (fstRes.isFailure) {
                        warnings.add("Error releyendo FST reconstruida: ${fstRes.exceptionOrNull()?.message}")
                    } else {
                        val parsedFst = fstRes.getOrThrow()
                        val badOffsets = parsedFst.entries.filter { !it.isDirectory && (it.discOffset + it.sizeBytes > size || (it.discOffset % ALIGN_BYTES) != 0L) }
                        if (badOffsets.isNotEmpty()) {
                            warnings.add("${badOffsets.size} archivo(s) con offset desalineado o fuera de rango.")
                        }
                        structuralOk = parsedFst.warnings.isEmpty() && badOffsets.isEmpty()
                        warnings.addAll(parsedFst.warnings)
                    }
                }
            }
        } else {
            warnings.add("Archivo ISO resultante truncado.")
        }

        val sha = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(CHUNK_SIZE)
        var hashed = 0L
        var lastReport = 0L
        FileInputStream(isoFile).use { fis ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val n = fis.read(buf)
                if (n <= 0) break
                sha.update(buf, 0, n)
                hashed += n
                val now = System.currentTimeMillis()
                if (now - lastReport >= 120L || hashed >= size) {
                    lastReport = now
                    onProgress(HashProgress(hashed, maxOf(size, 1L), "Calculando SHA-256 de salida"))
                }
            }
        }

        return IntegrityCheckResult(
            integrityValid = structuralOk,
            sha256Hex = sha.digest().toHexUpper(),
            warnings = warnings,
        )
    }

    private fun alignUp(value: Long, alignment: Long): Long {
        val rem = value % alignment
        return if (rem == 0L) value else value + (alignment - rem)
    }

    private fun writeUInt32BE(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = ((value ushr 24) and 0xFFL).toByte()
        buf[offset + 1] = ((value ushr 16) and 0xFFL).toByte()
        buf[offset + 2] = ((value ushr 8) and 0xFFL).toByte()
        buf[offset + 3] = (value and 0xFFL).toByte()
    }
}
