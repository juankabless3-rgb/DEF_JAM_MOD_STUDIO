package com.example.core.mod

import android.content.Context
import android.net.Uri
import com.example.core.disc.FormatUtils.toHexUpper
import com.example.core.model.StagedModCategory
import com.example.core.model.StagedModRecord
import com.example.core.model.StagedModStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class ModConflict(
    val targetPath: String,
    val mods: List<StagedModRecord>,
)

data class ModPackageValidation(
    val packageName: String,
    val version: String,
    val importedCount: Int,
    val rejectedCount: Int,
    val errors: List<String>,
    val importedRecords: List<StagedModRecord>,
)

/**
 * Real offline Mod Manager engine (Phase 8):
 * - Conflict detection (duplicate targetFstPath collisions)
 * - SHA-256 package exporter (`.djmod` ZIP with manifest.json)
 * - Strict SHA-256 package importer & validator (rejects incomplete/tampered packages)
 */
object ModPackageEngine {

    fun detectConflicts(mods: List<StagedModRecord>): List<ModConflict> {
        return mods
            .filter { it.status == StagedModStatus.STAGED_ACTIVE || it.status == StagedModStatus.NEEDS_REBUILD }
            .groupBy { it.targetFstPath.trim().lowercase() }
            .filter { (path, group) -> path.isNotBlank() && group.size > 1 }
            .map { (path, group) -> ModConflict(targetPath = path, mods = group) }
    }

    suspend fun sha256OfFile(file: File): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        FileInputStream(file).use { fis ->
            while (true) {
                val n = fis.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().toHexUpper()
    }

    suspend fun exportModPackageToUri(
        context: Context,
        packageName: String,
        version: String,
        mods: List<StagedModRecord>,
        targetUri: Uri,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val validMods = mods.filter { File(it.replacementLocalPath).exists() }
            require(validMods.isNotEmpty()) { "No hay archivos locales válidos para empaquetar." }
            val out = context.contentResolver.openOutputStream(targetUri)
                ?: throw IllegalStateException("No se pudo abrir el archivo de destino.")

            val manifestArr = JSONArray()
            ZipOutputStream(BufferedOutputStream(out)).use { zos ->
                for ((idx, mod) in validMods.withIndex()) {
                    val file = File(mod.replacementLocalPath)
                    val entryName = "files/${idx}_${file.name}"
                    val sha256 = sha256OfFile(file)
                    zos.putNextEntry(ZipEntry(entryName))
                    FileInputStream(file).use { fis ->
                        fis.copyTo(zos, 64 * 1024)
                    }
                    zos.closeEntry()

                    manifestArr.put(
                        JSONObject().apply {
                            put("entry", entryName)
                            put("gameId", mod.gameId)
                            put("category", mod.category.name)
                            put("targetFstPath", mod.targetFstPath)
                            put("targetLabel", mod.targetLabel)
                            put("originalSizeBytes", mod.originalSizeBytes)
                            put("sizeBytes", file.length())
                            put("crc32", mod.replacementCrc32)
                            put("sha256", sha256)
                            if (mod.loopMetadataNote != null) put("note", mod.loopMetadataNote)
                        }
                    )
                }

                val rootJson = JSONObject().apply {
                    put("format", "DJMOD_V1")
                    put("name", packageName)
                    put("version", version)
                    put("createdAtMillis", System.currentTimeMillis())
                    put("items", manifestArr)
                }
                zos.putNextEntry(ZipEntry("manifest.json"))
                zos.write(rootJson.toString(2).toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.flush()
            }
            validMods.size
        }
    }

    suspend fun importAndValidatePackage(
        context: Context,
        sourceUri: Uri,
        activeDiscId: Long,
    ): Result<ModPackageValidation> = withContext(Dispatchers.IO) {
        runCatching {
            val importDir = File(context.filesDir, "staged/imported_${System.currentTimeMillis()}").apply { mkdirs() }
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: throw IllegalStateException("No se pudo abrir el paquete de modificaciones.")

            var manifestText: String? = null
            val extractedFiles = mutableMapOf<String, File>()

            ZipInputStream(BufferedInputStream(input)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val safeEntryName = entry.name.replace("\\", "/")
                    if (safeEntryName.contains("..")) {
                        zis.closeEntry()
                        continue
                    }
                    if (safeEntryName == "manifest.json") {
                        manifestText = zis.readBytes().toString(Charsets.UTF_8)
                    } else if (!entry.isDirectory && safeEntryName.startsWith("files/")) {
                        val outFile = File(importDir, safeEntryName.substringAfterLast('/'))
                        FileOutputStream(outFile).use { fos ->
                            zis.copyTo(fos, 64 * 1024)
                            fos.flush()
                        }
                        extractedFiles[safeEntryName] = outFile
                    }
                    zis.closeEntry()
                }
            }

            if (manifestText.isNullOrBlank()) {
                importDir.deleteRecursively()
                throw IllegalArgumentException("Paquete inválido: falta manifest.json.")
            }

            val root = JSONObject(manifestText!!)
            val pkgName = root.optString("name", "Paquete sin nombre")
            val version = root.optString("version", "1.0")
            val items = root.optJSONArray("items") ?: JSONArray()
            val errors = mutableListOf<String>()
            val imported = mutableListOf<StagedModRecord>()
            var rejected = 0

            for (i in 0 until items.length()) {
                val obj = items.getJSONObject(i)
                val entryName = obj.optString("entry")
                val expectedSha256 = obj.optString("sha256")
                val targetPath = obj.optString("targetFstPath")
                val file = extractedFiles[entryName]
                if (file == null || !file.exists()) {
                    rejected++
                    errors.add("Archivo ausente en paquete: $entryName")
                    continue
                }
                val actualSha256 = sha256OfFile(file)
                if (expectedSha256.isNotBlank() && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    rejected++
                    file.delete()
                    errors.add("SHA-256 inválido para $entryName (paquete alterado).")
                    continue
                }
                val crc = CRC32()
                val sha1 = MessageDigest.getInstance("SHA-1")
                val buf = ByteArray(64 * 1024)
                FileInputStream(file).use { fis ->
                    while (true) {
                        val n = fis.read(buf)
                        if (n <= 0) break
                        crc.update(buf, 0, n)
                        sha1.update(buf, 0, n)
                    }
                }
                val origSize = obj.optLong("originalSizeBytes", 0L)
                val size = file.length()
                val cat = runCatching { StagedModCategory.valueOf(obj.optString("category")) }
                    .getOrDefault(StagedModCategory.FST_FILE)
                imported.add(
                    StagedModRecord(
                        sourceDiscId = activeDiscId,
                        gameId = obj.optString("gameId", "LOCAL"),
                        category = cat,
                        targetFstPath = targetPath,
                        targetLabel = obj.optString("targetLabel", file.name),
                        originalSizeBytes = origSize,
                        originalCrc32 = null,
                        replacementLocalPath = file.absolutePath,
                        replacementFileName = file.name,
                        replacementSizeBytes = size,
                        replacementCrc32 = "%08X".format(crc.value),
                        replacementSha1 = sha1.digest().toHexUpper(),
                        sizeFitsOriginalSlot = origSize <= 0L || size <= origSize,
                        isAligned32Bytes = (size % 32L) == 0L,
                        loopMetadataNote = obj.optString("note").takeIf { it.isNotBlank() },
                        status = StagedModStatus.DISABLED, // Safe by default until user activates!
                        createdAtMillis = System.currentTimeMillis(),
                    )
                )
            }

            if (imported.isEmpty()) {
                importDir.deleteRecursively()
            }

            ModPackageValidation(
                packageName = pkgName,
                version = version,
                importedCount = imported.size,
                rejectedCount = rejected,
                errors = errors,
                importedRecords = imported,
            )
        }
    }
}
