package com.example.core.iso

import com.example.core.disc.GameCubeHeaderParser
import java.io.File
import java.io.RandomAccessFile

/**
 * Extracts the main.dol executable from a GameCube ISO without modifying the source disc.
 *
 * GameCube DOL section offsets are stored in the DOL header. The executable's total
 * byte length is the greatest (file offset + section size) across text and data sections.
 */
object GameCubeDolExtractor {
    private const val DOL_HEADER_SIZE = 0x100
    private const val TEXT_OFFSET_TABLE = 0x00
    private const val DATA_OFFSET_TABLE = 0x1C
    private const val TEXT_SIZE_TABLE = 0x90
    private const val DATA_SIZE_TABLE = 0xAC
    private const val SECTION_COUNT = 7
    private const val MAX_DOL_SIZE = 64L * 1024L * 1024L

    data class DolInfo(
        val discOffset: Long,
        val sizeBytes: Long,
        val textSectionCount: Int,
        val dataSectionCount: Int,
    )

    /**
     * Reads and validates the DOL header referenced by the GameCube disc header.
     * The caller must first verify that this is the intended game/revision.
     */
    fun inspect(isoFile: File): Result<DolInfo> = runCatching {
        require(isoFile.isFile) { "ISO origen no encontrada." }
        RandomAccessFile(isoFile, "r").use { raf ->
            require(raf.length() >= GameCubeHeaderParser.HEADER_SIZE_FULL) {
                "ISO demasiado pequeña para contener una cabecera GameCube."
            }

            val discHeader = ByteArray(GameCubeHeaderParser.HEADER_SIZE_FULL)
            raf.seek(0L)
            raf.readFully(discHeader)
            val parsedDisc = GameCubeHeaderParser.parse(discHeader)
            require(parsedDisc.hasValidGameCubeMagic) { "La imagen no tiene firma GameCube válida." }
            require(parsedDisc.dolOffset > 0L && parsedDisc.dolOffset + DOL_HEADER_SIZE <= raf.length()) {
                "Offset main.dol inválido o fuera de la ISO."
            }

            val dolHeader = ByteArray(DOL_HEADER_SIZE)
            raf.seek(parsedDisc.dolOffset)
            raf.readFully(dolHeader)

            var end = DOL_HEADER_SIZE.toLong()
            var textCount = 0
            var dataCount = 0

            fun inspectSections(offsetTable: Int, sizeTable: Int, count: Int, isText: Boolean) {
                for (i in 0 until count) {
                    val fileOffset = readUInt32BE(dolHeader, offsetTable + i * 4)
                    val sectionSize = readUInt32BE(dolHeader, sizeTable + i * 4)
                    if (sectionSize == 0L) continue
                    require(fileOffset >= DOL_HEADER_SIZE) { "Sección DOL #$i tiene un offset inválido." }
                    require(fileOffset + sectionSize <= MAX_DOL_SIZE) { "Sección DOL excede el límite de seguridad." }
                    end = maxOf(end, fileOffset + sectionSize)
                    if (isText) textCount++ else dataCount++
                }
            }

            inspectSections(TEXT_OFFSET_TABLE, TEXT_SIZE_TABLE, SECTION_COUNT, true)
            inspectSections(DATA_OFFSET_TABLE, DATA_SIZE_TABLE, SECTION_COUNT, false)

            require(textCount > 0) { "main.dol no contiene secciones de código." }
            require(end in DOL_HEADER_SIZE.toLong()..MAX_DOL_SIZE) { "Tamaño main.dol fuera de rango." }
            require(parsedDisc.dolOffset + end <= raf.length()) {
                "main.dol apunta fuera del tamaño de la ISO."
            }

            DolInfo(parsedDisc.dolOffset, end, textCount, dataCount)
        }
    }

    /** Copies main.dol to a separate file. The source ISO is never opened for writing. */
    fun extract(isoFile: File, outputDol: File): Result<DolInfo> = runCatching {
        require(isoFile.absolutePath != outputDol.absolutePath) {
            "El ejecutable de salida no puede sobrescribir la ISO."
        }
        val info = inspect(isoFile).getOrThrow()
        outputDol.parentFile?.mkdirs()
        RandomAccessFile(isoFile, "r").use { input ->
            RandomAccessFile(outputDol, "rw").use { output ->
                output.setLength(0L)
                input.seek(info.discOffset)
                var remaining = info.sizeBytes
                val buffer = ByteArray(64 * 1024)
                while (remaining > 0L) {
                    val count = minOf(buffer.size.toLong(), remaining).toInt()
                    input.readFully(buffer, 0, count)
                    output.write(buffer, 0, count)
                    remaining -= count
                }
                output.fd.sync()
            }
        }
        info
    }

    private fun readUInt32BE(bytes: ByteArray, offset: Int): Long {
        require(offset >= 0 && offset + 4 <= bytes.size) { "Lectura DOL fuera de límites." }
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }
}
