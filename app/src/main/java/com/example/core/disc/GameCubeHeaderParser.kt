package com.example.core.disc

import com.example.core.model.ConsoleType
import com.example.core.model.DiscHeaderInfo

/**
 * Pure Kotlin parser for Nintendo GameCube (DOL/GCM/ISO) disc headers.
 * Strict validation: never reports a GameCube disc as valid unless magic 0xC2339F3D matches.
 */
object GameCubeHeaderParser {
    const val HEADER_SIZE_FULL = 0x440
    const val HEADER_SIZE_PREVIEW = 0x80
    const val GAMECUBE_MAGIC = 0xC2339F3DL
    const val WII_MAGIC = 0x5D1C9EA3L

    private val knownDefJamTitles = mapOf(
        "GNWE69" to "Def Jam: Fight for NY",
        "GNWP69" to "Def Jam: Fight for NY",
        "GNYE69" to "Def Jam: Fight for NY",
        "GNYP69" to "Def Jam: Fight for NY",
        "GNYJ69" to "Def Jam: Fight for NY",
        "GVDE69" to "Def Jam Vendetta",
        "GVDP69" to "Def Jam Vendetta",
        "GVDJ69" to "Def Jam Vendetta",
    )

    private val knownMakers = mapOf(
        "69" to "Electronic Arts",
        "01" to "Nintendo",
        "08" to "Capcom",
        "41" to "Ubisoft",
        "4F" to "Eidos",
        "52" to "Activision",
        "54" to "Take-Two Interactive",
        "78" to "THQ",
        "8P" to "Sega",
        "A4" to "Konami",
        "AF" to "Namco",
    )

    fun parse(headerBytes: ByteArray): DiscHeaderInfo {
        require(headerBytes.size >= HEADER_SIZE_PREVIEW) {
            "Cabecera insuficiente: ${headerBytes.size} bytes (mínimo $HEADER_SIZE_PREVIEW bytes)"
        }

        val rawGameId = FormatUtils.readNullTerminatedAscii(headerBytes, 0x00, 6)
            .uppercase()
            .filter { it.isLetterOrDigit() }
            .take(6)

        val consoleByte = headerBytes[0x00].toInt().toChar().uppercaseChar()
        val regionChar = if (rawGameId.length >= 4) rawGameId[3] else '?'
        val makerCode = if (rawGameId.length >= 6) rawGameId.substring(4, 6) else ""
        val discNumber = (headerBytes[0x06].toInt() and 0xFF) + 1
        val revision = headerBytes[0x07].toInt() and 0xFF
        val audioStreamingEnabled = (headerBytes[0x08].toInt() and 0xFF) != 0
        val streamBufferSize = headerBytes[0x09].toInt() and 0xFF

        val wiiMagic = FormatUtils.readUInt32BE(headerBytes, 0x18)
        val gcMagic = FormatUtils.readUInt32BE(headerBytes, 0x1C)
        val hasGcMagic = gcMagic == GAMECUBE_MAGIC
        val hasWiiMagic = wiiMagic == WII_MAGIC

        val consoleType = when {
            hasGcMagic -> ConsoleType.GAMECUBE
            hasWiiMagic -> ConsoleType.WII
            consoleByte == 'G' -> ConsoleType.UNKNOWN
            else -> ConsoleType.UNKNOWN
        }

        val titleMaxLen = (headerBytes.size - 0x20).coerceAtMost(0x3E0)
        val rawTitle = FormatUtils.readNullTerminatedAscii(headerBytes, 0x20, titleMaxLen)

        val dolOffset = if (headerBytes.size >= 0x424) FormatUtils.readUInt32BE(headerBytes, 0x420) else 0L
        val fstOffset = if (headerBytes.size >= 0x428) FormatUtils.readUInt32BE(headerBytes, 0x424) else 0L
        val fstSize = if (headerBytes.size >= 0x42C) FormatUtils.readUInt32BE(headerBytes, 0x428) else 0L
        val fstMaxSize = if (headerBytes.size >= 0x430) FormatUtils.readUInt32BE(headerBytes, 0x42C) else 0L

        val knownTitle = knownDefJamTitles[rawGameId]
        val isDefJam = knownTitle != null ||
            rawTitle.contains("def jam", ignoreCase = true) ||
            rawGameId.startsWith("GNY") ||
            rawGameId.startsWith("GVD")

        return DiscHeaderInfo(
            gameId = rawGameId,
            consoleType = consoleType,
            regionCode = regionChar,
            regionLabel = decodeRegion(regionChar),
            makerCode = makerCode,
            makerName = knownMakers[makerCode] ?: if (makerCode.isNotBlank()) "ID $makerCode" else "Desconocido",
            discNumber = discNumber,
            revision = revision,
            audioStreamingEnabled = audioStreamingEnabled,
            streamBufferSize = streamBufferSize,
            rawTitle = rawTitle,
            knownDisplayTitle = knownTitle,
            isDefJamTitle = isDefJam,
            magicWord = if (hasWiiMagic && !hasGcMagic) wiiMagic else gcMagic,
            hasValidGameCubeMagic = hasGcMagic,
            hasValidWiiMagic = hasWiiMagic,
            dolOffset = dolOffset,
            fstOffset = fstOffset,
            fstSize = fstSize,
            fstMaxSize = fstMaxSize,
        )
    }

    fun decodeRegion(code: Char): String = when (code.uppercaseChar()) {
        'E' -> "NTSC-U (USA)"
        'P' -> "PAL (EUR)"
        'J' -> "NTSC-J (JPN)"
        'D' -> "PAL (DEU)"
        'F' -> "PAL (FRA)"
        'S' -> "PAL (ESP)"
        'I' -> "PAL (ITA)"
        'K' -> "NTSC-K (KOR)"
        'W' -> "NTSC (TWN)"
        'X', 'Y', 'Z' -> "PAL (Multi)"
        else -> "Desconocida ($code)"
    }
}
