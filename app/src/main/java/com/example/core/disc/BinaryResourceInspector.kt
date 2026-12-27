package com.example.core.disc

import java.util.Locale

enum class ResourceCategory(val label: String) {
    AUDIO("Audio"),
    TEXTURE("Textura"),
    ARCHIVE("Paquete / Contenedor"),
    VIDEO("Video"),
    EXECUTABLE("Ejecutable"),
    UNKNOWN("Desconocido"),
}

data class BigArchiveEntry(
    val name: String,
    val offset: Long,
    val sizeBytes: Long,
)

data class ResourceInspectionReport(
    val detectedFormat: String,
    val category: ResourceCategory,
    val confidenceLabel: String,
    val extensionMatchesContent: Boolean,
    val technicalDetails: List<Pair<String, String>>,
    val hexDump: String,
    val bigArchiveEntries: List<BigArchiveEntry> = emptyList(),
)

/**
 * Real binary header inspector (never relies solely on file extension).
 * Safely inspects a small prefix buffer (typically 256–4096 bytes) on low-RAM devices.
 */
object BinaryResourceInspector {

    fun inspect(
        fileName: String,
        fileSizeBytes: Long,
        prefixBytes: ByteArray,
    ): ResourceInspectionReport {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val hexDump = buildHexDump(prefixBytes, maxBytes = 128)
        val details = mutableListOf<Pair<String, String>>()
        details.add("Tamaño real" to FormatUtils.formatBytes(fileSizeBytes))
        details.add("Extensión" to if (ext.isBlank()) "ninguna" else ".$ext")
        details.add("Bytes analizados" to "${prefixBytes.size} B")

        if (prefixBytes.isEmpty()) {
            return ResourceInspectionReport(
                detectedFormat = "Archivo vacío (0 B)",
                category = ResourceCategory.UNKNOWN,
                confidenceLabel = "EXACTO",
                extensionMatchesContent = true,
                technicalDetails = details,
                hexDump = "(sin bytes)",
            )
        }

        // 1. Nintendo GameCube / Wii TPL Texture (0x0020AF30)
        if (prefixBytes.size >= 12 && FormatUtils.readUInt32BE(prefixBytes, 0) == 0x0020AF30L) {
            val imageCount = FormatUtils.readUInt32BE(prefixBytes, 4)
            val tableOffset = FormatUtils.readUInt32BE(prefixBytes, 8)
            details.add("Magic" to "0x0020AF30 (TPL)")
            details.add("Texturas internas" to imageCount.toString())
            details.add("Offset tabla" to FormatUtils.formatHexOffset(tableOffset))
            return ResourceInspectionReport(
                detectedFormat = "Nintendo TPL (Textura)",
                category = ResourceCategory.TEXTURE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext == "tpl",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 2. DirectDraw Surface (DDS)
        if (matchesAscii(prefixBytes, 0, "DDS ") && prefixBytes.size >= 28) {
            val height = readUInt32LE(prefixBytes, 12)
            val width = readUInt32LE(prefixBytes, 16)
            val mipMaps = readUInt32LE(prefixBytes, 28)
            val fourCc = if (prefixBytes.size >= 88) FormatUtils.readNullTerminatedAscii(prefixBytes, 84, 4) else ""
            details.add("Dimensiones" to "${width}x${height} px")
            details.add("Mipmaps" to mipMaps.toString())
            if (fourCc.isNotBlank()) details.add("FourCC" to fourCc)
            return ResourceInspectionReport(
                detectedFormat = "DDS Texture (${fourCc.ifBlank { "RGBA" }})",
                category = ResourceCategory.TEXTURE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext == "dds",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 3. EA FSH / SHPI / SHPP Texture Container
        if (matchesAscii(prefixBytes, 0, "SHPI") || matchesAscii(prefixBytes, 0, "SHPP") || matchesAscii(prefixBytes, 0, "SHPG")) {
            val sig = String(prefixBytes, 0, 4, Charsets.US_ASCII)
            val declaredSize = readUInt32LE(prefixBytes, 4)
            val entryCount = readUInt32LE(prefixBytes, 8)
            details.add("Firma EA" to sig)
            details.add("Entradas" to entryCount.toString())
            details.add("Tamaño declarado" to FormatUtils.formatBytes(declaredSize))
            return ResourceInspectionReport(
                detectedFormat = "EA $sig (Contenedor de texturas)",
                category = ResourceCategory.TEXTURE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext in setOf("fsh", "ssh", "gsh", "psh"),
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 4. Standard image signatures (PNG / JPEG / BMP)
        if (prefixBytes.size >= 8 &&
            (prefixBytes[0].toInt() and 0xFF) == 0x89 &&
            matchesAscii(prefixBytes, 1, "PNG")
        ) {
            if (prefixBytes.size >= 24) {
                val w = FormatUtils.readUInt32BE(prefixBytes, 16)
                val h = FormatUtils.readUInt32BE(prefixBytes, 20)
                details.add("Dimensiones" to "${w}x${h} px")
            }
            return ResourceInspectionReport(
                detectedFormat = "Imagen PNG",
                category = ResourceCategory.TEXTURE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext == "png",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }
        if (prefixBytes.size >= 3 &&
            (prefixBytes[0].toInt() and 0xFF) == 0xFF &&
            (prefixBytes[1].toInt() and 0xFF) == 0xD8 &&
            (prefixBytes[2].toInt() and 0xFF) == 0xFF
        ) {
            return ResourceInspectionReport(
                detectedFormat = "Imagen JPEG",
                category = ResourceCategory.TEXTURE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext in setOf("jpg", "jpeg"),
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 5. EA BIGF / BIG4 Archive (Def Jam: Fight for NY primary pack format)
        if (matchesAscii(prefixBytes, 0, "BIGF") || matchesAscii(prefixBytes, 0, "BIG4")) {
            val sig = String(prefixBytes, 0, 4, Charsets.US_ASCII)
            val declaredSize = readUInt32LE(prefixBytes, 4)
            val count = FormatUtils.readUInt32BE(prefixBytes, 8)
            val firstOffset = FormatUtils.readUInt32BE(prefixBytes, 12)
            details.add("Firma EA" to sig)
            details.add("Archivos internos" to count.toString())
            details.add("Tamaño declarado" to FormatUtils.formatBytes(declaredSize))
            details.add("Offset datos" to FormatUtils.formatHexOffset(firstOffset))
            val parsedEntries = parseBigArchiveDirectory(prefixBytes, count.toInt().coerceAtMost(200))
            return ResourceInspectionReport(
                detectedFormat = "EA $sig Archive (VIV/BIG)",
                category = ResourceCategory.ARCHIVE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext in setOf("viv", "big"),
                technicalDetails = details,
                hexDump = hexDump,
                bigArchiveEntries = parsedEntries,
            )
        }

        // 6. CRI ADX Audio (header starts with 0x80 0x00 and contains "(c)CRI" at copyrightOffset - 2)
        if (prefixBytes.size >= 20 &&
            (prefixBytes[0].toInt() and 0xFF) == 0x80 &&
            (prefixBytes[1].toInt() and 0xFF) == 0x00
        ) {
            val copyrightOff = (((prefixBytes[2].toInt() and 0xFF) shl 8) or (prefixBytes[3].toInt() and 0xFF))
            val hasCriMarker = copyrightOff in 20..(prefixBytes.size - 4) &&
                matchesAscii(prefixBytes, copyrightOff - 2, "(c)CRI")
            val encoding = prefixBytes[4].toInt() and 0xFF
            val blockSize = prefixBytes[5].toInt() and 0xFF
            val bitDepth = prefixBytes[6].toInt() and 0xFF
            val channels = prefixBytes[7].toInt() and 0xFF
            val sampleRate = FormatUtils.readUInt32BE(prefixBytes, 8)
            val totalSamples = FormatUtils.readUInt32BE(prefixBytes, 12)
            if (hasCriMarker || (encoding in 2..4 && blockSize == 18 && bitDepth == 4 && channels in 1..2 && sampleRate in 8000..96000)) {
                details.add("Canales" to channels.toString())
                details.add("Frecuencia" to "$sampleRate Hz")
                details.add("Muestras" to totalSamples.toString())
                if (sampleRate > 0L) {
                    val secs = totalSamples.toDouble() / sampleRate.toDouble()
                    details.add("Duración aprox." to "%.2f s".format(Locale.US, secs))
                }
                details.add("Bloque ADX" to "$blockSize B / $bitDepth-bit (tipo $encoding)")
                details.add("Marca (c)CRI" to if (hasCriMarker) "Verificada" else "No encontrada en prefijo")
                return ResourceInspectionReport(
                    detectedFormat = "CRI ADX Audio",
                    category = ResourceCategory.AUDIO,
                    confidenceLabel = if (hasCriMarker) "FIRMA EXACTA" else "HEURÍSTICA ALTA",
                    extensionMatchesContent = ext == "adx",
                    technicalDetails = details,
                    hexDump = hexDump,
                )
            }
        }

        // 7. EA Audio Stream / Bank ("SCHl" / "SCCl")
        if (matchesAscii(prefixBytes, 0, "SCHl") || matchesAscii(prefixBytes, 0, "SCCl")) {
            val sig = String(prefixBytes, 0, 4, Charsets.US_ASCII)
            details.add("Firma EA Audio" to sig)
            if (prefixBytes.size >= 8) {
                details.add("Tamaño cabecera" to "${readUInt32LE(prefixBytes, 4)} B")
            }
            return ResourceInspectionReport(
                detectedFormat = "EA ASF/MUS Stream ($sig)",
                category = ResourceCategory.AUDIO,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext in setOf("asf", "mus", "abk", "bnk", "sfx"),
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 8. RIFF / WAVE
        if (prefixBytes.size >= 12 && matchesAscii(prefixBytes, 0, "RIFF") && matchesAscii(prefixBytes, 8, "WAVE")) {
            if (prefixBytes.size >= 36 && matchesAscii(prefixBytes, 12, "fmt ")) {
                val audioFmt = readUInt16LE(prefixBytes, 20)
                val ch = readUInt16LE(prefixBytes, 22)
                val sr = readUInt32LE(prefixBytes, 24)
                val bits = readUInt16LE(prefixBytes, 34)
                details.add("Códec WAV" to if (audioFmt == 1) "PCM sin compresión" else "Formato #$audioFmt")
                details.add("Canales / Hz" to "$ch ch • $sr Hz • $bits-bit")
            }
            return ResourceInspectionReport(
                detectedFormat = "RIFF/WAVE Audio",
                category = ResourceCategory.AUDIO,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext == "wav",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 9. OGG Vorbis / Opus
        if (matchesAscii(prefixBytes, 0, "OggS")) {
            return ResourceInspectionReport(
                detectedFormat = "Ogg Audio Stream",
                category = ResourceCategory.AUDIO,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext in setOf("ogg", "oga", "opus"),
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 10. MP3 (ID3v2 or MPEG frame sync)
        if (matchesAscii(prefixBytes, 0, "ID3") ||
            (prefixBytes.size >= 2 && (prefixBytes[0].toInt() and 0xFF) == 0xFF && (prefixBytes[1].toInt() and 0xE0) == 0xE0)
        ) {
            return ResourceInspectionReport(
                detectedFormat = "MP3 Audio",
                category = ResourceCategory.AUDIO,
                confidenceLabel = "FIRMA DETECTADA",
                extensionMatchesContent = ext == "mp3",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 11. Nintendo AST Stream ("STRM")
        if (matchesAscii(prefixBytes, 0, "STRM") && prefixBytes.size >= 20) {
            val sr = FormatUtils.readUInt32BE(prefixBytes, 16)
            val ch = FormatUtils.readUInt32BE(prefixBytes, 12)
            details.add("Canales / Hz" to "$ch ch • $sr Hz")
            return ResourceInspectionReport(
                detectedFormat = "Nintendo AST Audio",
                category = ResourceCategory.AUDIO,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext == "ast",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 12. THP Video
        if (matchesAscii(prefixBytes, 0, "THP\u0000")) {
            if (prefixBytes.size >= 24) {
                val frameCount = FormatUtils.readUInt32BE(prefixBytes, 20)
                details.add("Fotogramas" to frameCount.toString())
            }
            return ResourceInspectionReport(
                detectedFormat = "Nintendo THP Video",
                category = ResourceCategory.VIDEO,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext == "thp",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 13. RARC / Yaz0
        if (matchesAscii(prefixBytes, 0, "RARC")) {
            return ResourceInspectionReport(
                detectedFormat = "Nintendo RARC Archive",
                category = ResourceCategory.ARCHIVE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext in setOf("arc", "rarc"),
                technicalDetails = details,
                hexDump = hexDump,
            )
        }
        if (matchesAscii(prefixBytes, 0, "Yaz0")) {
            val uncompressed = FormatUtils.readUInt32BE(prefixBytes, 4)
            details.add("Tamaño descomprimido" to FormatUtils.formatBytes(uncompressed))
            return ResourceInspectionReport(
                detectedFormat = "Nintendo Yaz0 (SZS)",
                category = ResourceCategory.ARCHIVE,
                confidenceLabel = "FIRMA EXACTA",
                extensionMatchesContent = ext in setOf("szs", "yaz0"),
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 14. Nintendo GameCube DSP ADPCM (structural heuristic — no fixed magic string!)
        if (prefixBytes.size >= 0x60) {
            val numSamples = FormatUtils.readUInt32BE(prefixBytes, 0x00)
            val numNibbles = FormatUtils.readUInt32BE(prefixBytes, 0x04)
            val sampleRate = FormatUtils.readUInt32BE(prefixBytes, 0x08)
            val loopFlag = (((prefixBytes[0x0C].toInt() and 0xFF) shl 8) or (prefixBytes[0x0D].toInt() and 0xFF))
            val fmt = (((prefixBytes[0x0E].toInt() and 0xFF) shl 8) or (prefixBytes[0x0F].toInt() and 0xFF))
            val expectedMinBytes = 0x60L + (numNibbles + 1L) / 2L
            val nibblePlausible = numSamples > 0L && numNibbles >= numSamples && numNibbles <= numSamples * 2L
            val sizeMatches = fileSizeBytes <= 0L || (fileSizeBytes >= 0x60L && kotlin.math.abs(fileSizeBytes - expectedMinBytes) <= 64L)
            if (fmt == 0 && loopFlag in 0..1 && sampleRate in 4000..96000 && nibblePlausible && sizeMatches) {
                val secs = numSamples.toDouble() / sampleRate.toDouble()
                details.add("Frecuencia" to "$sampleRate Hz")
                details.add("Muestras" to numSamples.toString())
                details.add("Duración" to "%.2f s".format(Locale.US, secs))
                details.add("Loop" to if (loopFlag == 1) "Activado" else "No")
                return ResourceInspectionReport(
                    detectedFormat = "Nintendo GC DSP ADPCM",
                    category = ResourceCategory.AUDIO,
                    confidenceLabel = "ESTRUCTURA VALIDADA",
                    extensionMatchesContent = ext == "dsp",
                    technicalDetails = details,
                    hexDump = hexDump,
                )
            }
        }

        // 15. GameCube DOL Executable check
        val dolCheck = GameCubeDolParser.parse(prefixBytes).getOrNull()
        if (dolCheck != null && dolCheck.isPlausibleGameCubeDol) {
            details.add("Entry Point" to FormatUtils.formatHexOffset(dolCheck.entryPoint))
            details.add("Secciones TEXT/DATA" to "${dolCheck.textSectionCount} / ${dolCheck.dataSectionCount}")
            details.add("BSS" to "${FormatUtils.formatHexOffset(dolCheck.bssAddress)} (${FormatUtils.formatBytes(dolCheck.bssSizeBytes)})")
            return ResourceInspectionReport(
                detectedFormat = "GameCube DOL Ejecutable",
                category = ResourceCategory.EXECUTABLE,
                confidenceLabel = "ESTRUCTURA VALIDADA",
                extensionMatchesContent = ext == "dol",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // 16. Standard Wavefront OBJ text mesh check
        val previewAscii = FormatUtils.readNullTerminatedAscii(prefixBytes, 0, prefixBytes.size.coerceAtMost(200))
        if (previewAscii.lines().any { it.startsWith("v ") || it.startsWith("vt ") || it.startsWith("vn ") }) {
            return ResourceInspectionReport(
                detectedFormat = "Malla 3D Wavefront OBJ",
                category = ResourceCategory.ARCHIVE,
                confidenceLabel = "TEXTO DETECTADO",
                extensionMatchesContent = ext == "obj",
                technicalDetails = details,
                hexDump = hexDump,
            )
        }

        // Fallback: honestly report unknown format instead of guessing from extension
        val hint = when (ext) {
            "viv", "big", "o", "bin" -> " (candidato binario EA/AKI; parser experimental)"
            "dds", "fsh", "tpl", "tex" -> " (sin cabecera estándar al offset 0x00)"
            "adx", "dsp", "mus", "asf" -> " (sin firma de audio estándar al offset 0x00)"
            else -> ""
        }
        return ResourceInspectionReport(
            detectedFormat = "Formato desconocido$hint",
            category = ResourceCategory.UNKNOWN,
            confidenceLabel = "NO VERIFICADO",
            extensionMatchesContent = false,
            technicalDetails = details,
            hexDump = hexDump,
        )
    }

    fun parseBigArchiveDirectory(bytes: ByteArray, maxEntries: Int = 200): List<BigArchiveEntry> {
        if (bytes.size < 16) return emptyList()
        if (!matchesAscii(bytes, 0, "BIGF") && !matchesAscii(bytes, 0, "BIG4")) return emptyList()
        val count = FormatUtils.readUInt32BE(bytes, 8).toInt().coerceIn(0, maxEntries)
        val entries = mutableListOf<BigArchiveEntry>()
        var pos = 16
        for (i in 0 until count) {
            if (pos + 9 > bytes.size) break
            val offset = FormatUtils.readUInt32BE(bytes, pos)
            val size = FormatUtils.readUInt32BE(bytes, pos + 4)
            pos += 8
            val nameStart = pos
            while (pos < bytes.size && bytes[pos].toInt() != 0 && (pos - nameStart) < 128) {
                pos++
            }
            if (pos >= bytes.size) break
            val name = String(bytes, nameStart, pos - nameStart, Charsets.US_ASCII)
                .replace(Regex("[^\\x20-\\x7E]"), "_")
                .ifBlank { "entry_$i" }
            pos++ // skip null terminator
            entries.add(BigArchiveEntry(name = name, offset = offset, sizeBytes = size))
        }
        return entries
    }

    fun buildHexDump(bytes: ByteArray, maxBytes: Int = 128): String {
        val len = bytes.size.coerceAtMost(maxBytes)
        if (len == 0) return "(vacío)"
        val sb = StringBuilder()
        var offset = 0
        while (offset < len) {
            sb.append("%04X: ".format(Locale.US, offset))
            val end = (offset + 8).coerceAtMost(len)
            for (i in offset until offset + 8) {
                if (i < end) {
                    sb.append("%02X ".format(Locale.US, bytes[i].toInt() and 0xFF))
                } else {
                    sb.append("   ")
                }
            }
            sb.append(" ")
            for (i in offset until end) {
                val v = bytes[i].toInt() and 0xFF
                sb.append(if (v in 32..126) v.toChar() else '.')
            }
            if (offset + 8 < len) sb.append('\n')
            offset += 8
        }
        return sb.toString()
    }

    private fun matchesAscii(bytes: ByteArray, offset: Int, text: String): Boolean {
        if (offset < 0 || offset + text.length > bytes.size) return false
        for (i in text.indices) {
            if ((bytes[offset + i].toInt() and 0xFF) != text[i].code) return false
        }
        return true
    }

    private fun readUInt32LE(bytes: ByteArray, offset: Int): Long {
        if (offset < 0 || offset + 4 > bytes.size) return 0L
        return (bytes[offset].toLong() and 0xFFL) or
            ((bytes[offset + 1].toLong() and 0xFFL) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFFL) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFFL) shl 24)
    }

    private fun readUInt16LE(bytes: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 2 > bytes.size) return 0
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }
}
