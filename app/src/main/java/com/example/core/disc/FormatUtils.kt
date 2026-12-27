package com.example.core.disc

import java.util.Locale

object FormatUtils {
    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "—"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatHexOffset(offset: Long): String = "0x%08X".format(Locale.US, offset)

    fun formatTruncatedHash(hash: String?, prefixLen: Int = 4, suffixLen: Int = 4): String {
        if (hash.isNullOrBlank()) return "NO CALCULADO"
        val clean = hash.uppercase(Locale.US)
        if (clean.length <= prefixLen + suffixLen + 3) return clean
        return "${clean.take(prefixLen)}...${clean.takeLast(suffixLen)}"
    }

    fun readUInt32BE(buffer: ByteArray, offset: Int): Long {
        if (offset < 0 || offset + 4 > buffer.size) return 0L
        return ((buffer[offset].toLong() and 0xFFL) shl 24) or
            ((buffer[offset + 1].toLong() and 0xFFL) shl 16) or
            ((buffer[offset + 2].toLong() and 0xFFL) shl 8) or
            (buffer[offset + 3].toLong() and 0xFFL)
    }

    fun readUInt24BE(buffer: ByteArray, offset: Int): Int {
        if (offset < 0 || offset + 3 > buffer.size) return 0
        return ((buffer[offset].toInt() and 0xFF) shl 16) or
            ((buffer[offset + 1].toInt() and 0xFF) shl 8) or
            (buffer[offset + 2].toInt() and 0xFF)
    }

    fun readUInt64BE(buffer: ByteArray, offset: Int): Long {
        if (offset < 0 || offset + 8 > buffer.size) return 0L
        var value = 0L
        for (i in 0 until 8) {
            value = (value shl 8) or (buffer[offset + i].toLong() and 0xFFL)
        }
        return value
    }

    fun readNullTerminatedAscii(buffer: ByteArray, start: Int, maxLen: Int): String {
        if (start < 0 || start >= buffer.size || maxLen <= 0) return ""
        val end = (start + maxLen).coerceAtMost(buffer.size)
        val sb = StringBuilder()
        for (i in start until end) {
            val b = buffer[i].toInt() and 0xFF
            if (b == 0) break
            sb.append(if (b in 32..126) b.toChar() else ' ')
        }
        return sb.toString().trim()
    }

    fun ByteArray.toHexUpper(): String {
        val hex = CharArray(size * 2)
        val digits = "0123456789ABCDEF"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            hex[i * 2] = digits[v ushr 4]
            hex[i * 2 + 1] = digits[v and 0x0F]
        }
        return String(hex)
    }

    fun sanitizeFileName(name: String): String =
        name.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "file.bin" }
}
