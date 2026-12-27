package com.example.core.model

enum class DiscContainerFormat(val label: String) {
    ISO("ISO"),
    RVZ("RVZ"),
    WIA("WIA"),
    UNKNOWN("DESCONOCIDO"),
}

enum class DiscVerificationState(val badgeLabel: String) {
    UNVERIFIED("SIN VERIFICAR"),
    HEADER_VALID("CABECERA OK"),
    HASH_VERIFIED("CRC32 OK"),
    RVZ_PARTIAL("RVZ PARCIAL"),
    INVALID_MAGIC("NO VÁLIDO"),
    ERROR("ERROR"),
}

enum class ConsoleType(val label: String) {
    GAMECUBE("Nintendo GameCube"),
    WII("Nintendo Wii"),
    UNKNOWN("Desconocido"),
}

enum class RvzCompressionType(val code: Int, val label: String) {
    NONE(0, "Sin compresión"),
    PURGE(1, "Purge"),
    BZIP2(2, "BZip2"),
    LZMA(3, "LZMA"),
    LZMA2(4, "LZMA2"),
    ZSTD(5, "Zstandard (Zstd)"),
    UNKNOWN(-1, "Desconocido");

    companion object {
        fun fromCode(code: Int): RvzCompressionType =
            entries.firstOrNull { it.code == code } ?: UNKNOWN
    }
}

data class DiscHeaderInfo(
    val gameId: String,
    val consoleType: ConsoleType,
    val regionCode: Char,
    val regionLabel: String,
    val makerCode: String,
    val makerName: String,
    val discNumber: Int,
    val revision: Int,
    val audioStreamingEnabled: Boolean,
    val streamBufferSize: Int,
    val rawTitle: String,
    val knownDisplayTitle: String?,
    val isDefJamTitle: Boolean,
    val magicWord: Long,
    val hasValidGameCubeMagic: Boolean,
    val hasValidWiiMagic: Boolean,
    val dolOffset: Long,
    val fstOffset: Long,
    val fstSize: Long,
    val fstMaxSize: Long,
) {
    val displayTitle: String
        get() = knownDisplayTitle ?: rawTitle.ifBlank { gameId.ifBlank { "Disco sin título" } }

    val revisionLabel: String
        get() = if (dolOffset > 0L) {
            "Rev %02d DOL".format(revision)
        } else {
            "Rev %02d".format(revision)
        }
}

data class RvzContainerInfo(
    val magic: String,
    val versionMajor: Int,
    val versionMinor: Int,
    val versionPatch: Int,
    val header1HashValid: Boolean,
    val header2Size: Long,
    val originalIsoSize: Long,
    val compressedFileSize: Long,
    val discType: ConsoleType,
    val compression: RvzCompressionType,
    val compressionLevel: Int,
    val chunkSizeBytes: Long,
    val nativeBridgeAvailable: Boolean,
    val statusNote: String,
) {
    val versionLabel: String
        get() = "v$versionMajor.$versionMinor.$versionPatch"
}

data class FstEntry(
    val index: Int,
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val discOffset: Long,
    val sizeBytes: Long,
    val parentIndex: Int,
    val nextEntryIndex: Int,
    val depth: Int,
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()
}

data class FstParseResult(
    val entries: List<FstEntry>,
    val fileCount: Int,
    val directoryCount: Int,
    val totalListedBytes: Long,
    val warnings: List<String>,
)

data class DiscImageRecord(
    val id: Long = 0,
    val uriString: String,
    val fileName: String,
    val format: DiscContainerFormat,
    val fileSizeBytes: Long,
    val verificationState: DiscVerificationState,
    val gameId: String,
    val title: String,
    val regionCode: String,
    val regionLabel: String,
    val consoleLabel: String,
    val makerCode: String,
    val makerName: String,
    val revision: Int,
    val discNumber: Int,
    val dolOffset: Long,
    val fstOffset: Long,
    val fstSize: Long,
    val fstFileCount: Int?,
    val fstDirectoryCount: Int?,
    val crc32Hex: String?,
    val sha1Hex: String?,
    val rvzCompressionLabel: String?,
    val rvzOriginalSizeBytes: Long?,
    val rvzChunkSizeBytes: Long?,
    val rvzVersionLabel: String?,
    val rvzHeaderHashValid: Boolean?,
    val validationNote: String,
    val lastAnalyzedAtMillis: Long?,
    val importedAtMillis: Long,
    val isDefJamTitle: Boolean,
    val isActive: Boolean,
)

data class StorageStats(
    val freeBytes: Long,
    val totalBytes: Long,
) {
    val usedBytes: Long
        get() = (totalBytes - freeBytes).coerceAtLeast(0L)

    val usedFraction: Float
        get() = if (totalBytes > 0L) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class HashProgress(
    val bytesProcessed: Long,
    val totalBytes: Long,
    val stageLabel: String,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesProcessed.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class IntegrityHashResult(
    val crc32Hex: String,
    val sha1Hex: String,
    val bytesHashed: Long,
    val elapsedMillis: Long,
)

enum class BackupType(val label: String) {
    HEADER_FST_SNAPSHOT("Snapshot Cabecera + FST"),
    FULL_ISO_COPY("Copia completa ISO/RVZ"),
}

enum class BackupVerificationState(val label: String) {
    VERIFIED("VERIFICADO"),
    UNVERIFIED("SIN VERIFICAR"),
    MISSING_FILE("ARCHIVO AUSENTE"),
    CORRUPT("CORRUPTO"),
}

data class BackupRecord(
    val id: Long = 0,
    val sourceDiscId: Long,
    val gameId: String,
    val gameTitle: String,
    val type: BackupType,
    val localFilePath: String,
    val fileName: String,
    val sizeBytes: Long,
    val crc32Hex: String,
    val sha1Hex: String,
    val verificationState: BackupVerificationState,
    val createdAtMillis: Long,
)
