package com.example.core.disc

/**
 * Real Nintendo GameCube DOL executable header parser (0x100 bytes at disc.dolOffset).
 * Never fabricates section counts or entry points.
 */
data class DolSection(
    val index: Int,
    val type: String, // "TEXT" or "DATA"
    val fileOffset: Long,
    val loadAddress: Long,
    val sizeBytes: Long,
)

data class DolHeaderInfo(
    val entryPoint: Long,
    val bssAddress: Long,
    val bssSizeBytes: Long,
    val textSectionCount: Int,
    val dataSectionCount: Int,
    val totalMappedBytes: Long,
    val sections: List<DolSection>,
    val isPlausibleGameCubeDol: Boolean,
)

object GameCubeDolParser {
    const val DOL_HEADER_SIZE = 0x100

    fun parse(bytes: ByteArray): Result<DolHeaderInfo> {
        if (bytes.size < DOL_HEADER_SIZE) {
            return Result.failure(IllegalArgumentException("Cabecera DOL insuficiente (${bytes.size} bytes, se requieren 256)."))
        }

        val sections = mutableListOf<DolSection>()
        var textCount = 0
        var dataCount = 0
        var totalMapped = 0L

        for (i in 0 until 7) {
            val fileOff = FormatUtils.readUInt32BE(bytes, i * 4)
            val loadAddr = FormatUtils.readUInt32BE(bytes, 0x48 + i * 4)
            val size = FormatUtils.readUInt32BE(bytes, 0x90 + i * 4)
            if (size > 0L) {
                textCount++
                totalMapped += size
                sections.add(DolSection(i, "TEXT", fileOff, loadAddr, size))
            }
        }
        for (i in 0 until 11) {
            val fileOff = FormatUtils.readUInt32BE(bytes, 0x1C + i * 4)
            val loadAddr = FormatUtils.readUInt32BE(bytes, 0x64 + i * 4)
            val size = FormatUtils.readUInt32BE(bytes, 0xAC + i * 4)
            if (size > 0L) {
                dataCount++
                totalMapped += size
                sections.add(DolSection(i, "DATA", fileOff, loadAddr, size))
            }
        }

        val bssAddr = FormatUtils.readUInt32BE(bytes, 0xD8)
        val bssSize = FormatUtils.readUInt32BE(bytes, 0xDC)
        val entryPoint = FormatUtils.readUInt32BE(bytes, 0xE0)

        val validEntry = entryPoint in 0x80000000L..0x817FFFFFL
        val plausible = validEntry && textCount >= 1 && sections.all { it.fileOffset >= 0x100L || it.fileOffset == 0L }

        return Result.success(
            DolHeaderInfo(
                entryPoint = entryPoint,
                bssAddress = bssAddr,
                bssSizeBytes = bssSize,
                textSectionCount = textCount,
                dataSectionCount = dataCount,
                totalMappedBytes = totalMapped,
                sections = sections,
                isPlausibleGameCubeDol = plausible,
            )
        )
    }
}
