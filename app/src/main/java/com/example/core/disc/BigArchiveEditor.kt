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

    data class Archive(
        val magic: String,
        val declaredSize: Long,
        val dataOffset: Long,
        val reserved: ByteArray,
        val entries: List<Entry>,
        private val source: ByteArray,
    ) {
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
            out.write(reserved.copyOf(4))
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
        return Archive(magic, declaredSize, dataOffset, bytes.copyOfRange(12, 16), entries, bytes.copyOf())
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
