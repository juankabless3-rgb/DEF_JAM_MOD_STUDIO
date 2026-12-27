package com.example.core.disc

import com.example.core.model.FstEntry
import com.example.core.model.FstParseResult

/**
 * Real Nintendo GameCube File System Table (fst.bin) parser.
 * Memory-safe for low-RAM devices (Galaxy A51): caps entry count and uses iterative stack traversal.
 */
object GameCubeFstParser {
    const val ENTRY_SIZE_BYTES = 12
    const val MAX_FST_BYTES = 16 * 1024 * 1024 // 16 MB hard cap to avoid OOM on corrupt files
    private const val MAX_ENTRIES = 100_000

    fun parse(fstBytes: ByteArray, discSizeBytes: Long): Result<FstParseResult> {
        if (fstBytes.size < ENTRY_SIZE_BYTES) {
            return Result.failure(IllegalArgumentException("Tabla FST demasiado pequeña (${fstBytes.size} bytes)."))
        }

        val rootFlags = fstBytes[0].toInt() and 0xFF
        if (rootFlags != 1) {
            return Result.failure(IllegalArgumentException("Entrada raíz FST inválida (flag=$rootFlags, esperado 1)."))
        }

        val entryCountLong = FormatUtils.readUInt32BE(fstBytes, 8)
        if (entryCountLong <= 0L || entryCountLong > MAX_ENTRIES) {
            return Result.failure(IllegalArgumentException("Cantidad de entradas FST fuera de rango: $entryCountLong."))
        }

        val entryCount = entryCountLong.toInt()
        val stringTableStart = entryCount * ENTRY_SIZE_BYTES
        if (stringTableStart > fstBytes.size) {
            return Result.failure(
                IllegalArgumentException(
                    "Tabla FST truncada: se requieren al menos $stringTableStart bytes, disponibles ${fstBytes.size}."
                )
            )
        }

        val entries = ArrayList<FstEntry>(entryCount)
        val warnings = mutableListOf<String>()
        var fileCount = 0
        var dirCount = 0
        var totalListedBytes = 0L

        // Stack of (directoryEndIndex, directoryFullPath)
        val dirStack = ArrayDeque<Pair<Int, String>>()

        for (i in 0 until entryCount) {
            while (dirStack.isNotEmpty() && i >= dirStack.last().first) {
                dirStack.removeLast()
            }

            val base = i * ENTRY_SIZE_BYTES
            val flags = fstBytes[base].toInt() and 0xFF
            val isDir = flags == 1
            val nameOffset = FormatUtils.readUInt24BE(fstBytes, base + 1)
            val offsetOrParent = FormatUtils.readUInt32BE(fstBytes, base + 4)
            val sizeOrNext = FormatUtils.readUInt32BE(fstBytes, base + 8)

            val name = if (i == 0) {
                "root"
            } else {
                val absNamePos = stringTableStart + nameOffset
                if (absNamePos >= fstBytes.size) {
                    warnings.add("Entrada #$i con offset de nombre fuera de rango ($nameOffset).")
                    "entry_$i"
                } else {
                    readFstString(fstBytes, absNamePos).ifBlank { "entry_$i" }
                }
            }

            val depth = dirStack.size
            val parentPath = dirStack.lastOrNull()?.second ?: ""
            val fullPath = when {
                i == 0 -> "/"
                parentPath == "/" -> "/$name"
                else -> "$parentPath/$name"
            }

            if (isDir) {
                dirCount++
                val nextIndex = sizeOrNext.toInt().coerceIn(i + 1, entryCount)
                entries.add(
                    FstEntry(
                        index = i,
                        name = name,
                        fullPath = fullPath,
                        isDirectory = true,
                        discOffset = 0L,
                        sizeBytes = 0L,
                        parentIndex = offsetOrParent.toInt(),
                        nextEntryIndex = nextIndex,
                        depth = depth,
                    )
                )
                dirStack.addLast(nextIndex to fullPath)
            } else {
                fileCount++
                totalListedBytes += sizeOrNext
                if (discSizeBytes > 0L && (offsetOrParent < 0L || offsetOrParent + sizeOrNext > discSizeBytes)) {
                    if (warnings.size < 12) {
                        warnings.add("Archivo $fullPath excede el tamaño del disco (${FormatUtils.formatHexOffset(offsetOrParent)}).")
                    }
                }
                entries.add(
                    FstEntry(
                        index = i,
                        name = name,
                        fullPath = fullPath,
                        isDirectory = false,
                        discOffset = offsetOrParent,
                        sizeBytes = sizeOrNext,
                        parentIndex = -1,
                        nextEntryIndex = i + 1,
                        depth = depth,
                    )
                )
            }
        }

        return Result.success(
            FstParseResult(
                entries = entries,
                fileCount = fileCount,
                directoryCount = dirCount,
                totalListedBytes = totalListedBytes,
                warnings = warnings,
            )
        )
    }

    private fun readFstString(bytes: ByteArray, startOffset: Int): String {
        val sb = StringBuilder()
        var idx = startOffset
        val maxEnd = (startOffset + 256).coerceAtMost(bytes.size)
        while (idx < maxEnd) {
            val b = bytes[idx].toInt() and 0xFF
            if (b == 0) break
            sb.append(if (b in 32..126) b.toChar() else '_')
            idx++
        }
        return sb.toString()
    }
}
