package com.example.core.rvz

import com.example.core.disc.FormatUtils
import com.example.core.disc.GameCubeHeaderParser
import com.example.core.model.ConsoleType
import com.example.core.model.DiscHeaderInfo
import com.example.core.model.RvzCompressionType
import com.example.core.model.RvzContainerInfo
import java.security.MessageDigest

/**
 * Contract prepared for integrating Dolphin's native RVZ/WIA reader (libdiscio + zstd/lzma/bzip2)
 * via JNI or a compatible native library without changing upper layers.
 */
interface DolphinRvzBridge {
    val bridgeName: String
    val isNativeLibraryLoaded: Boolean
    val supportedCompressions: List<RvzCompressionType>

    /**
     * Reads uncompressed bytes from inside an RVZ container at the logical ISO offset.
     * Returns failure cleanly when the native decompression bridge is not yet bundled.
     */
    fun readLogicalRange(
        filePathOrUri: String,
        logicalOffset: Long,
        length: Int,
    ): Result<ByteArray>
}

/**
 * Default adapter shipped in the pure-Kotlin build.
 * Clearly reports pending native linkage instead of simulating decompression.
 */
class PendingNativeRvzBridge : DolphinRvzBridge {
    override val bridgeName: String = "Dolphin DiscIO / Zstd JNI Adapter (v1)"
    override val isNativeLibraryLoaded: Boolean = false
    override val supportedCompressions: List<RvzCompressionType> = listOf(
        RvzCompressionType.NONE,
        RvzCompressionType.ZSTD,
        RvzCompressionType.BZIP2,
        RvzCompressionType.LZMA,
        RvzCompressionType.LZMA2,
    )

    override fun readLogicalRange(
        filePathOrUri: String,
        logicalOffset: Long,
        length: Int,
    ): Result<ByteArray> = Result.failure(
        UnsupportedOperationException(
            "Descompresión RVZ pendiente: vincula la biblioteca nativa compatible con Dolphin (DiscIO/Zstd) vía NDK/JNI o importa la imagen en formato .ISO."
        )
    )
}

data class RvzInspectionResult(
    val containerInfo: RvzContainerInfo,
    val embeddedDiscHeader: DiscHeaderInfo?,
)

/**
 * Real binary parser for Dolphin WIA/RVZ container headers (wia_file_head_t + wia_disc_t).
 * Verifies magic ("RVZ\x01" / "WIA\x01"), checks SHA-1 of Header 1, and reads the uncompressed
 * 128-byte disc header preview embedded inside Header 2 when present.
 */
object RvzHeaderParser {
    const val HEADER_1_SIZE = 0x48 // 72 bytes
    const val MIN_READ_SIZE = 0x100 // 256 bytes covers Header 1 + Header 2 disc_type..d[0x80]
    private val RVZ_MAGIC = byteArrayOf('R'.code.toByte(), 'V'.code.toByte(), 'Z'.code.toByte(), 0x01)
    private val WIA_MAGIC = byteArrayOf('W'.code.toByte(), 'I'.code.toByte(), 'A'.code.toByte(), 0x01)

    fun isRvzOrWiaMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 4) return false
        return matchesMagic(bytes, RVZ_MAGIC) || matchesMagic(bytes, WIA_MAGIC)
    }

    fun parse(
        bytes: ByteArray,
        actualFileSize: Long,
        bridge: DolphinRvzBridge = PendingNativeRvzBridge(),
    ): Result<RvzInspectionResult> {
        if (bytes.size < HEADER_1_SIZE) {
            return Result.failure(
                IllegalArgumentException("Archivo demasiado pequeño para cabecera RVZ/WIA (${bytes.size} bytes).")
            )
        }

        val isRvz = matchesMagic(bytes, RVZ_MAGIC)
        val isWia = matchesMagic(bytes, WIA_MAGIC)
        if (!isRvz && !isWia) {
            return Result.failure(
                IllegalArgumentException("Firma binaria RVZ/WIA no reconocida.")
            )
        }

        val magicStr = if (isRvz) "RVZ" else "WIA"
        val versionRaw = FormatUtils.readUInt32BE(bytes, 0x04)
        val major = ((versionRaw ushr 24) and 0xFFL).toInt()
        val minor = ((versionRaw ushr 16) and 0xFFL).toInt()
        val patch = ((versionRaw ushr 8) and 0xFFL).toInt()

        val header2Size = FormatUtils.readUInt32BE(bytes, 0x0C)
        val isoFileSize = FormatUtils.readUInt64BE(bytes, 0x24)
        val wiaFileSize = FormatUtils.readUInt64BE(bytes, 0x2C)

        // Real SHA-1 check over bytes 0x00..0x33 against stored header_1_hash at 0x34..0x47
        val computedH1 = MessageDigest.getInstance("SHA-1").digest(bytes.copyOfRange(0x00, 0x34))
        val storedH1 = bytes.copyOfRange(0x34, 0x48)
        val header1HashValid = computedH1.contentEquals(storedH1)

        var discType = ConsoleType.UNKNOWN
        var compression = RvzCompressionType.UNKNOWN
        var compressionLevel = 0
        var chunkSizeBytes = 0L
        var embeddedHeader: DiscHeaderInfo? = null

        if (bytes.size >= HEADER_1_SIZE + 16) {
            val h2 = HEADER_1_SIZE
            val rawDiscType = FormatUtils.readUInt32BE(bytes, h2).toInt()
            discType = when (rawDiscType) {
                1 -> ConsoleType.GAMECUBE
                2 -> ConsoleType.WII
                else -> ConsoleType.UNKNOWN
            }
            val rawCompression = FormatUtils.readUInt32BE(bytes, h2 + 4).toInt()
            compression = RvzCompressionType.fromCode(rawCompression)
            compressionLevel = FormatUtils.readUInt32BE(bytes, h2 + 8).toInt()
            chunkSizeBytes = FormatUtils.readUInt32BE(bytes, h2 + 12)

            // wia_disc_t.d[0x80] stores the first 128 bytes of the original disc header uncompressed
            val discPreviewStart = h2 + 16
            if (bytes.size >= discPreviewStart + GameCubeHeaderParser.HEADER_SIZE_PREVIEW) {
                val preview = bytes.copyOfRange(
                    discPreviewStart,
                    discPreviewStart + GameCubeHeaderParser.HEADER_SIZE_PREVIEW
                )
                embeddedHeader = runCatching { GameCubeHeaderParser.parse(preview) }.getOrNull()
            }
        }

        val statusNote = when {
            !header1HashValid ->
                "Firma $magicStr detectada, pero el hash SHA-1 de cabecera #1 no coincide. Verifica la integridad del archivo."
            bridge.isNativeLibraryLoaded ->
                "Puente nativo Dolphin cargado (${bridge.bridgeName})."
            compression == RvzCompressionType.NONE ->
                "Contenedor $magicStr sin compresión. Cabecera leída; lectura FST de RVZ requiere puente nativo Dolphin (${bridge.bridgeName}) o archivo .ISO."
            else ->
                "Contenedor $magicStr (${compression.label}) verificado a nivel de cabecera. Para leer la tabla FST comprimida se requiere vincular la biblioteca nativa Dolphin (DiscIO/Zstd) o convertir a .ISO."
        }

        return Result.success(
            RvzInspectionResult(
                containerInfo = RvzContainerInfo(
                    magic = magicStr,
                    versionMajor = major,
                    versionMinor = minor,
                    versionPatch = patch,
                    header1HashValid = header1HashValid,
                    header2Size = header2Size,
                    originalIsoSize = isoFileSize,
                    compressedFileSize = if (wiaFileSize > 0L) wiaFileSize else actualFileSize,
                    discType = discType,
                    compression = compression,
                    compressionLevel = compressionLevel,
                    chunkSizeBytes = chunkSizeBytes,
                    nativeBridgeAvailable = bridge.isNativeLibraryLoaded,
                    statusNote = statusNote,
                ),
                embeddedDiscHeader = embeddedHeader,
            )
        )
    }

    private fun matchesMagic(bytes: ByteArray, magic: ByteArray): Boolean {
        for (i in magic.indices) {
            if (bytes[i] != magic[i]) return false
        }
        return true
    }
}
