package com.example.core.model

enum class StagedModCategory(val label: String) {
    FST_FILE("Archivo FST"),
    CHARACTER_FACE("Personaje • Rostro"),
    CHARACTER_BODY("Personaje • Cuerpo"),
    CHARACTER_CLOTHING("Personaje • Ropa"),
    AUDIO_TRACK("Audio / Música"),
    STYLE_OUTFIT("Estilo • Conjunto"),
    STYLE_SHOES("Estilo • Calzado"),
    STYLE_ACCESSORIES("Estilo • Accesorios"),
    STYLE_HAIR("Estilo • Cabello"),
    GRAPHICS_TEXTURE("Gráficos • Textura"),
    ARENA_BACKGROUND("Arena / Fondo"),
}

enum class StagedModStatus(val label: String) {
    STAGED_ACTIVE("ACTIVA (STAGED)"),
    DISABLED("DESACTIVADA"),
    RESTORED("RESTAURADA"),
    NEEDS_REBUILD("PEND. REBUILD"),
}

data class StagedModRecord(
    val id: Long = 0,
    val sourceDiscId: Long,
    val gameId: String,
    val category: StagedModCategory,
    val targetFstPath: String,
    val targetLabel: String,
    val originalSizeBytes: Long,
    val originalCrc32: String?,
    val replacementLocalPath: String,
    val replacementFileName: String,
    val replacementSizeBytes: Long,
    val replacementCrc32: String,
    val replacementSha1: String,
    val sizeFitsOriginalSlot: Boolean,
    val isAligned32Bytes: Boolean,
    val loopMetadataNote: String?,
    val status: StagedModStatus,
    val createdAtMillis: Long,
)

data class BinaryComparisonResult(
    val originalSizeBytes: Long,
    val replacementSizeBytes: Long,
    val originalCrc32: String,
    val originalSha1: String,
    val replacementCrc32: String,
    val replacementSha1: String,
    val bytesCompared: Long,
    val matchingBytes: Long,
    val firstDiffOffset: Long?,
    val isIdentical: Boolean,
    val fitsInOriginalSlot: Boolean,
    val alignedTo32Bytes: Boolean,
) {
    val similarityPercent: Float
        get() = if (bytesCompared > 0L) (matchingBytes.toFloat() / bytesCompared.toFloat() * 100f) else if (isIdentical) 100f else 0f
}

data class ModProfile(
    val id: Long = 0,
    val name: String,
    val description: String,
    val gameId: String,
    val enabledModIds: List<Long>,
    val loadOrderIds: List<Long>,
    val isActive: Boolean,
    val createdAtMillis: Long,
)

data class BuildHistoryRecord(
    val id: Long = 0,
    val sourceDiscId: Long,
    val gameId: String,
    val outputFileName: String,
    val outputSizeBytes: Long,
    val sha256Hex: String,
    val replacedFileCount: Int,
    val totalFileCount: Int,
    val integrityValid: Boolean,
    val warningsSummary: String,
    val createdAtMillis: Long,
)

