package com.example

import com.example.core.disc.BigArchiveEditor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.ByteArrayOutputStream

class BigArchiveEditorTest {
    @Test
    fun readsAndRebuildsBigfWithReplacement() {
        val original = makeBigf(listOf("taunt.xml" to "<taunt>A</taunt>".toByteArray(), "voice.dat" to byteArrayOf(1, 2, 3)))
        val archive = BigArchiveEditor.open(original)
        assertEquals(2, archive.entries.size)
        assertArrayEquals("<taunt>A</taunt>".toByteArray(), archive.readEntry(archive.entries[0]))

        val rebuilt = BigArchiveEditor.open(archive.replaceEntry("taunt.xml", "<taunt>B</taunt>".toByteArray()))
        assertArrayEquals("<taunt>B</taunt>".toByteArray(), rebuilt.readEntry(rebuilt.entries[0]))
        assertArrayEquals(byteArrayOf(1, 2, 3), rebuilt.readEntry(rebuilt.entries[1]))
    }

    @Test
    fun rejectsWrongMagicAndCorruptRanges() {
        assertThrows(IllegalArgumentException::class.java) {
            BigArchiveEditor.open(ByteArray(32))
        }
        val corrupt = makeBigf(listOf("x.bin" to byteArrayOf(1)))
        corrupt[16] = 0x7F
        assertThrows(IllegalArgumentException::class.java) {
            BigArchiveEditor.open(corrupt)
        }
    }

    private fun makeBigf(items: List<Pair<String, ByteArray>>): ByteArray {
        val tableSize = items.sumOf { 8 + it.first.toByteArray().size + 1 }
        val dataStart = 16 + tableSize
        val payloadStart = items.mapIndexed { index, item ->
            dataStart + items.take(index).sumOf { it.second.size }
        }
        val payloadSize = items.sumOf { it.second.size }
        val total = dataStart + payloadSize
        val out = ByteArrayOutputStream()
        fun u32(value: Int) {
            out.write((value ushr 24) and 0xFF)
            out.write((value ushr 16) and 0xFF)
            out.write((value ushr 8) and 0xFF)
            out.write(value and 0xFF)
        }
        out.write("BIGF".toByteArray())
        u32(total)
        u32(items.size)
        u32(dataStart)
        items.forEachIndexed { index, item ->
            u32(payloadStart[index])
            u32(item.second.size)
            out.write(item.first.toByteArray())
            out.write(0)
        }
        items.forEach { out.write(it.second) }
        return out.toByteArray()
    }
}
