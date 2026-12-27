package com.example.core.backup

import android.content.Context
import android.net.Uri
import com.example.core.disc.FormatUtils
import com.example.core.disc.FormatUtils.toHexUpper
import com.example.core.disc.GameCubeFstParser
import com.example.core.disc.GameCubeHeaderParser
import com.example.core.model.BackupRecord
import com.example.core.model.BackupType
import com.example.core.model.BackupVerificationState
import com.example.core.model.DiscContainerFormat
import com.example.core.model.DiscImageRecord
import com.example.core.model.HashProgress
import com.example.core.storage.DiscFileReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32

/**
 * Local streaming backup engine.
 * Supports:
 * 1) Fast Header + FST Snapshot (`.djbak`) — tiny footprint, ideal for Galaxy A51 storage limits.
 * 2) Full Disc Copy (`.iso` / `.rvz`) — checks free StatFs space with safety margin before copying.
 */
class BackupManager(
    private val context: Context,
    private val discFileReader: DiscFileReader,
) {
    private val ioBufferSize = 64 * 1024
    private val safetyMarginBytes = 128L * 1024L * 1024L // 128 MB free headroom

    private val backupsDir: File
        get() = File(context.filesDir, "backups").apply { mkdirs() }

    suspend fun createHeaderFstSnapshot(
        disc: DiscImageRecord,
        onProgress: (HashProgress) -> Unit,
    ): Result<BackupRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(disc.uriString)
            val stamp = timestampTag()
            val safeId = FormatUtils.sanitizeFileName(disc.gameId.ifBlank { "DISC" })
            val fileName = "${safeId}_snapshot_${stamp}.djbak"
            val outFile = File(backupsDir, fileName)

            onProgress(HashProgress(0L, 100L, "Leyendo cabecera del disco"))
            val headerLen = if (disc.format == DiscContainerFormat.ISO) {
                GameCubeHeaderParser.HEADER_SIZE_FULL
            } else {
                512
            }
            val headerBytes = discFileReader.readRange(uri, 0L, headerLen)
            if (headerBytes.isEmpty()) {
                throw IllegalStateException("No se pudo leer la cabecera del archivo fuente.")
            }

            onProgress(HashProgress(45L, 100L, "Leyendo tabla FST"))
            val fstBytes = if (
                disc.format == DiscContainerFormat.ISO &&
                disc.fstOffset > 0L &&
                disc.fstSize in 1..GameCubeFstParser.MAX_FST_BYTES.toLong()
            ) {
                discFileReader.readRange(uri, disc.fstOffset, disc.fstSize.toInt())
            } else {
                ByteArray(0)
            }

            val requiredBytes = headerBytes.size.toLong() + fstBytes.size.toLong() + 1024L
            val free = discFileReader.getDeviceStorageStats().freeBytes
            if (free in 1 until requiredBytes) {
                throw IllegalStateException("Espacio insuficiente para guardar el snapshot (${FormatUtils.formatBytes(requiredBytes)}).")
            }

            // Custom compact binary envelope: "DJBAK001" + metadata lengths + raw header + raw fst
            val crc = CRC32()
            val sha1 = MessageDigest.getInstance("SHA-1")

            FileOutputStream(outFile).use { fos ->
                DataOutputStream(fos).use { dos ->
                    val magic = "DJBAK001".toByteArray(Charsets.US_ASCII)
                    dos.write(magic)
                    dos.writeInt(disc.format.ordinal)
                    dos.writeLong(disc.fstOffset)
                    dos.writeInt(headerBytes.size)
                    dos.writeInt(fstBytes.size)
                    dos.write(headerBytes)
                    dos.write(fstBytes)
                    dos.flush()
                }
            }

            // Hash the written backup file for real integrity verification
            val buffer = ByteArray(ioBufferSize)
            var totalRead = 0L
            FileInputStream(outFile).use { fis ->
                while (true) {
                    val read = fis.read(buffer)
                    if (read <= 0) break
                    crc.update(buffer, 0, read)
                    sha1.update(buffer, 0, read)
                    totalRead += read
                }
            }
            onProgress(HashProgress(100L, 100L, "Snapshot verificado"))

            BackupRecord(
                sourceDiscId = disc.id,
                gameId = disc.gameId,
                gameTitle = disc.title,
                type = BackupType.HEADER_FST_SNAPSHOT,
                localFilePath = outFile.absolutePath,
                fileName = fileName,
                sizeBytes = totalRead,
                crc32Hex = "%08X".format(crc.value),
                sha1Hex = sha1.digest().toHexUpper(),
                verificationState = BackupVerificationState.VERIFIED,
                createdAtMillis = System.currentTimeMillis(),
            )
        }
    }

    suspend fun createFullDiscBackup(
        disc: DiscImageRecord,
        onProgress: (HashProgress) -> Unit,
    ): Result<BackupRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val freeBytes = discFileReader.getDeviceStorageStats().freeBytes
            val required = disc.fileSizeBytes + safetyMarginBytes
            if (disc.fileSizeBytes <= 0L) {
                throw IllegalStateException("No se pudo determinar el tamaño real del archivo fuente.")
            }
            if (freeBytes < required) {
                throw IllegalStateException(
                    "Espacio insuficiente: se necesitan ${FormatUtils.formatBytes(required)} (incluye margen de seguridad de 128 MB) y solo hay ${FormatUtils.formatBytes(freeBytes)} libres."
                )
            }

            val ext = disc.format.label.lowercase(Locale.US).ifBlank { "iso" }
            val stamp = timestampTag()
            val safeId = FormatUtils.sanitizeFileName(disc.gameId.ifBlank { "DISC" })
            val fileName = "${safeId}_backup_${stamp}.$ext"
            val outFile = File(backupsDir, fileName)
            val tempFile = File(backupsDir, "$fileName.part")

            val crc = CRC32()
            val sha1 = MessageDigest.getInstance("SHA-1")
            val buffer = ByteArray(ioBufferSize)
            var processed = 0L
            var lastReportAt = 0L

            try {
                val input = context.contentResolver.openInputStream(Uri.parse(disc.uriString))
                    ?: throw IllegalStateException("No se pudo abrir la imagen original para respaldo.")

                input.use { src ->
                    FileOutputStream(tempFile).use { dst ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = src.read(buffer)
                            if (read <= 0) break
                            dst.write(buffer, 0, read)
                            crc.update(buffer, 0, read)
                            sha1.update(buffer, 0, read)
                            processed += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportAt >= 120L || processed >= disc.fileSizeBytes) {
                                lastReportAt = now
                                onProgress(
                                    HashProgress(
                                        bytesProcessed = processed,
                                        totalBytes = maxOf(disc.fileSizeBytes, processed),
                                        stageLabel = "Copiando y calculando SHA-1",
                                    )
                                )
                            }
                        }
                        dst.flush()
                    }
                }
                if (!tempFile.renameTo(outFile)) {
                    tempFile.copyTo(outFile, overwrite = true)
                    tempFile.delete()
                }
            } catch (t: Throwable) {
                tempFile.delete()
                throw t
            }

            BackupRecord(
                sourceDiscId = disc.id,
                gameId = disc.gameId,
                gameTitle = disc.title,
                type = BackupType.FULL_ISO_COPY,
                localFilePath = outFile.absolutePath,
                fileName = fileName,
                sizeBytes = processed,
                crc32Hex = "%08X".format(crc.value),
                sha1Hex = sha1.digest().toHexUpper(),
                verificationState = BackupVerificationState.VERIFIED,
                createdAtMillis = System.currentTimeMillis(),
            )
        }
    }

    suspend fun verifyBackup(
        record: BackupRecord,
        onProgress: (HashProgress) -> Unit,
    ): Result<BackupVerificationState> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(record.localFilePath)
            if (!file.exists() || !file.isFile) {
                return@runCatching BackupVerificationState.MISSING_FILE
            }
            val crc = CRC32()
            val sha1 = MessageDigest.getInstance("SHA-1")
            val buffer = ByteArray(ioBufferSize)
            val total = file.length()
            var processed = 0L
            var lastReportAt = 0L

            FileInputStream(file).use { fis ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = fis.read(buffer)
                    if (read <= 0) break
                    crc.update(buffer, 0, read)
                    sha1.update(buffer, 0, read)
                    processed += read
                    val now = System.currentTimeMillis()
                    if (now - lastReportAt >= 120L || processed >= total) {
                        lastReportAt = now
                        onProgress(HashProgress(processed, maxOf(total, 1L), "Verificando respaldo"))
                    }
                }
            }

            val actualCrc = "%08X".format(crc.value)
            val actualSha1 = sha1.digest().toHexUpper()
            if (actualCrc.equals(record.crc32Hex, ignoreCase = true) &&
                actualSha1.equals(record.sha1Hex, ignoreCase = true)
            ) {
                BackupVerificationState.VERIFIED
            } else {
                BackupVerificationState.CORRUPT
            }
        }
    }

    suspend fun exportBackupToUri(
        record: BackupRecord,
        targetUri: Uri,
        onProgress: (HashProgress) -> Unit,
    ): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(record.localFilePath)
            if (!file.exists()) {
                throw IllegalStateException("El archivo de respaldo ya no existe en el dispositivo.")
            }
            val out = context.contentResolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("No se pudo abrir el destino seleccionado.")
            val total = file.length()
            var copied = 0L
            var lastReportAt = 0L
            val buffer = ByteArray(ioBufferSize)
            FileInputStream(file).use { src ->
                out.use { dst ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = src.read(buffer)
                        if (read <= 0) break
                        dst.write(buffer, 0, read)
                        copied += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportAt >= 120L || copied >= total) {
                            lastReportAt = now
                            onProgress(HashProgress(copied, maxOf(total, 1L), "Exportando copia"))
                        }
                    }
                    dst.flush()
                }
            }
            copied
        }
    }

    fun deleteBackupFile(record: BackupRecord): Boolean {
        val file = File(record.localFilePath)
        return if (file.exists()) file.delete() else true
    }

    private fun timestampTag(): String =
        SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
}
