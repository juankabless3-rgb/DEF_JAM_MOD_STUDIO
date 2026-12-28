package com.example.core.disc

/**
 * Applies the two verified-by-user Gecko 32-bit writes for Def Jam Fight for NY
 * NTSC-U (GNWE69) to a standalone main.dol copy.
 *
 * Gecko addresses are PowerPC effective/load addresses, not file offsets.
 * This class maps each address through the DOL section tables before writing.
 * It refuses unknown game IDs, unmapped/ambiguous addresses, and malformed DOLs.
 */
object GameCubeDolMoneyPatcher {
    const val TARGET_GAME_ID = "GNWE69"
    const val MONEY_VALUE = 0x05F5E0FFL

    data class PatchWrite(
        val address: Long,
        val value: Long,
        val fileOffset: Int,
        val previousValue: Long,
    )

    data class PatchReport(
        val gameId: String,
        val writes: List<PatchWrite>,
        val outputDol: ByteArray,
    )

    private val writes = listOf(
        0x804477E0L to MONEY_VALUE,
        0x800476F4L to 0x80AD0000L,
    )

    fun apply(gameId: String, dolBytes: ByteArray): Result<PatchReport> = runCatching {
        require(gameId.equals(TARGET_GAME_ID, ignoreCase = true)) {
            "Dinero ilimitado solo está habilitado para Def Jam Fight for NY NTSC-U (GNWE69)."
        }
        require(dolBytes.size >= GameCubeDolParser.DOL_HEADER_SIZE) { "main.dol está incompleto." }
        val info = GameCubeDolParser.parse(dolBytes).getOrThrow()
        require(info.isPlausibleGameCubeDol) { "La cabecera main.dol no parece válida." }

        val output = dolBytes.copyOf()
        val resolved = writes.map { (address, value) ->
            val candidates = info.sections.filter { section ->
                address >= section.loadAddress &&
                    address + 4L <= section.loadAddress + section.sizeBytes
            }
            require(candidates.size == 1) {
                "No se pudo localizar de forma única la dirección 0x${address.toString(16).uppercase()} en las secciones DOL."
            }
            val section = candidates.single()
            val offsetLong = section.fileOffset + (address - section.loadAddress)
            require(offsetLong >= GameCubeDolParser.DOL_HEADER_SIZE &&
                offsetLong + 4L <= dolBytes.size.toLong()) {
                "La dirección 0x${address.toString(16).uppercase()} apunta fuera de main.dol."
            }
            val offset = offsetLong.toInt()
            val previous = readUInt32BE(output, offset)
            writeUInt32BE(output, offset, value)
            PatchWrite(address, value, offset, previous)
        }

        // Re-parse after patching. This verifies the DOL header remained intact.
        val reparsed = GameCubeDolParser.parse(output).getOrThrow()
        require(reparsed.isPlausibleGameCubeDol) { "La verificación posterior del DOL falló." }
        PatchReport(TARGET_GAME_ID, resolved, output)
    }

    private fun readUInt32BE(bytes: ByteArray, offset: Int): Long {
        require(offset >= 0 && offset + 4 <= bytes.size) { "Lectura fuera de límites." }
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }

    private fun writeUInt32BE(bytes: ByteArray, offset: Int, value: Long) {
        require(value in 0..0xFFFF_FFFFL && offset >= 0 && offset + 4 <= bytes.size)
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }
}
