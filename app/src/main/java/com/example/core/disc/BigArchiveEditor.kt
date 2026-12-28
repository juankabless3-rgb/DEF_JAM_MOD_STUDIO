package com.example.core.disc

import java.io.ByteArrayOutputStream
import java.nio.charset.Charset

/** Safe, immutable BIGF/BIG4 reader and archive rebuilder. */
object BigArchiveEditor {
    private val ASCII: Charset = Charsets.US_ASCII
    private const val FIXED_HEADER_SIZE = 16
    private const val MAX_ENTRIES = 100_000
    private const val MAX_NAME_BYTES = 255

    data class Entry(val name: String, val offset: Long, val size: Long, val index: Int)

    enum class PayloadKind(val label: String) {
        XML_OR_TEXT("Texto / XML"),
        PNG("Imagen PNG"),
        JPEG("Imagen JPEG"),
        DDS("Textura DDS"),
        RIFF("Contenedor RIFF"),
        OGG("Audio OGG"),
        ADX_CANDIDATE("Posible audio ADX"),
        UNKNOWN("Formato interno no identificado"),
    }

    data class EntryAnalysis(
        val entry: Entry,
        val kind: PayloadKind,
        val signatureHex: String,
        val preview: String?,
    )

    data class Analysis(
        val magic: String,
        val declaredSize: Long,
        val dataOffset: Long,
        val entryCount: Int,
        val totalPayloadBytes: Long,
        val duplicateNames: List<String>,
        val entries: List<EntryAnalysis>,
        val warnings: List<String>,
    )

    data class Archive(
        val magic: String,
        val declaredSize: Long,
        val dataOffset: Long,
        val entries: List<Entry>,
        private val source: ByteArray,
    ) {

        /**
         * Read-only structural analysis. Signature matches are deliberately conservative:
         * they identify recognizable byte patterns, not guaranteed editable resources.
         */
        fun analyze(): Analysis {
            val duplicateNames = entries.groupBy { it.name }.filterValues { it.size > 1 }.keys.toList()
            val analyzed = entries.map { entry ->
                val sample = source.copyOfRange(
                    entry.offset.toInt(),
                    minOf(entry.offset + entry.size, entry.offset + 16L).toInt(),
                )
                val kind = detectPayloadKind(sample)
                val preview = if (kind == PayloadKind.XML_OR_TEXT) {
                    val text = source.copyOfRange(
                        entry.offset.toInt(),
                        minOf(entry.offset + entry.size, entry.offset + 96L).toInt(),
                    ).toString(Charsets.UTF_8)
                    text.filter { it == '\\n' || it == '\\r' || it == '\\t' || it >= ' ' }
                        .take(96).ifBlank { null }
                } else null
                EntryAnalysis(entry, kind, sample.take(8).joinToString(" ") { "%02X".format(it) }, preview)
            }
            val warnings = buildList {
                if (duplicateNames.isNotEmpty()) add("Hay nombres internos duplicados; no se permite sustituirlos por nombre.")
                if (entries.any { it.size == 0L }) add("Hay entradas vacías.")
                add("La firma detectada no garantiza que el recurso sea editable ni que el juego acepte una sustitución.")
                if (magic == "BIG4") add("BIG4 se reconoce por cabecera, pero sus variantes deben validarse con archivos reales del juego.")
            }
            return Analysis(
                magic = magic,
                declaredSize = declaredSize,
                dataOffset = dataOffset,
                entryCount = entries.size,
                totalPayloadBytes = entries.sumOf { it.size },
                duplicateNames = duplicateNames,
                entries = analyzed,
                warnings = warnings,
            )
        }

        fun readEntry(entry: Entry): ByteArray {
            require(entries.any { it.index == entry.index && it.name == entry.name }) {
                "La entrada no pertenece a este archivo."
            }
            return source.copyOfRange(entry.offset.toInt(), (entry.offset + entry.size).toInt())
        }

        fun replaceEntry(name: String, replacement: ByteArray): ByteArray {
            val target = entries.firstOrNull { it.name == name }
                ?: throw IllegalArgumentException("No existe la entrada: " + name)
            return rebuild(mapOf(target.index to replacement))
        }

        fun rebuild(replacementsByIndex: Map<Int, ByteArray>): ByteArray {
            require(replacementsByIndex.keys.all { key -> entries.any { it.index == key } }) {
                "Se indicó un índice interno inexistente."
            }
            val names = entries.map { it.name }
            require(names.distinct().size == names.size) {
                "Hay nombres internos duplicados; se cancela para evitar una sustitución ambigua."
            }
            val payloads = entries.map { entry -> replacementsByIndex[entry.index] ?: readEntry(entry) }
            val encodedNames = names.map { name ->
                val bytes = name.toByteArray(ASCII)
                require(bytes.isNotEmpty() && bytes.size <= MAX_NAME_BYTES && bytes.none { it == 0.toByte() }) {
                    "Nombre interno no válido: " + name
                }
                bytes
            }
            val tableSize = encodedNames.sumOf { 8L + it.size + 1L }
            val dataStart = FIXED_HEADER_SIZE.toLong() + tableSize
            require(dataStart <= Int.MAX_VALUE) { "Tabla BIGF demasiado grande." }
            var cursor = dataStart
            val offsets = ArrayList<Long>(entries.size)
            payloads.forEach { payload ->
                offsets.add(cursor)
                cursor = Math.addExact(cursor, payload.size.toLong())
                require(cursor <= Int.MAX_VALUE) { "El archivo reconstruido supera el límite de 2 GB." }
            }
            val out = ByteArrayOutputStream(cursor.toInt())
            out.write(magic.toByteArray(ASCII))
            writeU32(out, cursor)
            writeU32(out, entries.size.toLong())
            writeU32(out, dataStart)
            entries.forEachIndexed { index, _ ->
                writeU32(out, offsets[index])
                writeU32(out, payloads[index].size.toLong())
                out.write(encodedNames[index])
                out.write(0)
            }
            payloads.forEach { out.write(it) }
            return out.toByteArray()
        }
    }

    fun open(bytes: ByteArray): Archive {
        require(bytes.size >= FIXED_HEADER_SIZE) { "BIGF incompleto: cabecera menor de 16 bytes." }
        val magic = String(bytes, 0, 4, ASCII)
        require(magic == "BIGF" || magic == "BIG4") { "Firma no compatible: " + magic }
        val declaredSize = u32(bytes, 4)
        val count = u32(bytes, 8)
        val dataOffset = u32(bytes, 12)
        require(declaredSize == bytes.size.toLong()) {
            "Tamaño declarado (" + declaredSize + ") distinto del tamaño real (" + bytes.size + ")."
        }
        require(count in 1..MAX_ENTRIES.toLong()) { "Cantidad de entradas fuera de rango: " + count }
        require(dataOffset in FIXED_HEADER_SIZE.toLong()..bytes.size.toLong()) { "Offset inicial de datos inválido." }
        val entries = ArrayList<Entry>(count.toInt())
        var pos = FIXED_HEADER_SIZE
        repeat(count.toInt()) { index ->
            require(pos + 9 <= dataOffset) { "Tabla BIGF truncada en la entrada " + index + "." }
            val offset = u32(bytes, pos)
            val size = u32(bytes, pos + 4)
            pos += 8
            val nameStart = pos
            while (pos < dataOffset && bytes[pos] != 0.toByte() && pos - nameStart <= MAX_NAME_BYTES) pos++
            require(pos < dataOffset && bytes[pos] == 0.toByte()) { "Nombre interno truncado en entrada " + index + "." }
            val name = String(bytes, nameStart, pos - nameStart, ASCII)
            require(name.isNotBlank()) { "Nombre vacío en entrada " + index + "." }
            pos++
            require(offset >= dataOffset && offset <= bytes.size.toLong()) { "Offset inválido en " + name + "." }
            require(size <= bytes.size.toLong() - offset) { "Rango fuera del archivo en " + name + "." }
            entries.add(Entry(name, offset, size, index))
        }
        val sorted = entries.sortedBy { it.offset }
        for (i in 1 until sorted.size) {
            val previousEnd = sorted[i - 1].offset + sorted[i - 1].size
            require(previousEnd <= sorted[i].offset) {
                "Las entradas " + sorted[i - 1].name + " y " + sorted[i].name + " se solapan."
            }
        }
        require(pos <= dataOffset) { "La tabla de entradas excede el offset de datos." }
        return Archive(magic, declaredSize, dataOffset, entries, bytes.copyOf())
    }


    private fun detectPayloadKind(sample: ByteArray): PayloadKind {
        if (sample.isEmpty()) return PayloadKind.UNKNOWN
        if (sample.size >= 8 && sample.copyOfRange(0, 8).contentEquals(
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
            )) return PayloadKind.PNG
        if (sample.size >= 3 && sample[0] == 0xFF.toByte() &&
            sample[1] == 0xD8.toByte() && sample[2] == 0xFF.toByte()
        ) return PayloadKind.JPEG
        if (sample.size >= 4 && String(sample, 0, 4, ASCII) == "DDS ") return PayloadKind.DDS
        if (sample.size >= 4 && String(sample, 0, 4, ASCII) == "RIFF") return PayloadKind.RIFF
        if (sample.size >= 4 && String(sample, 0, 4, ASCII) == "OggS") return PayloadKind.OGG
        if (sample[0] == 0x80.toByte()) return PayloadKind.ADX_CANDIDATE
        val first = sample.firstOrNull { it != 0x20.toByte() && it != 0x09.toByte() &&
            it != 0x0A.toByte() && it != 0x0D.toByte() }?.toInt()?.toChar()
        if (first == '<' || sample.all { b ->
                val ch = b.toInt() and 0xFF
                ch == 9 || ch == 10 || ch == 13 || ch in 32..126
            }) return PayloadKind.XML_OR_TEXT
        return PayloadKind.UNKNOWN
    }

    private fun u32(bytes: ByteArray, offset: Int): Long {
        require(offset >= 0 && offset + 4 <= bytes.size) { "Lectura fuera de límites." }
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }

    private fun writeU32(out: ByteArrayOutputStream, value: Long) {
        require(value in 0..0xFFFF_FFFFL) { "Valor fuera del rango uint32." }
        out.write(((value ushr 24) and 0xFF).toInt())
        out.write(((value ushr 16) and 0xFF).toInt())
        out.write(((value ushr 8) and 0xFF).toInt())
        out.write((value and 0xFF).toInt())
    }
}
