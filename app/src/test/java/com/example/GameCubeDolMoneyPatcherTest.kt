package com.example

import com.example.core.disc.GameCubeDolMoneyPatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class GameCubeDolMoneyPatcherTest {
    @Test
    fun mapsGeckoAddressesThroughDolSectionsAndPatchesCopy() {
        val dol = syntheticDol()
        val original = dol.copyOf()
        val result = GameCubeDolMoneyPatcher.apply("GNWE69", dol).getOrThrow()

        assertEquals(2, result.writes.size)
        assertEquals(0x05F5E0FFL, readU32(result.outputDol, result.writes[0].fileOffset))
        assertEquals(0x80AD0000L, readU32(result.outputDol, result.writes[1].fileOffset))
        assertEquals(0, original.indices.count { original[it] != dol[it] })
        assertNotEquals(result.writes[0].fileOffset, result.writes[1].fileOffset)
    }

    @Test
    fun refusesOtherGameRevisions() {
        assertThrows(IllegalArgumentException::class.java) {
            GameCubeDolMoneyPatcher.apply("GNWP69", syntheticDol()).getOrThrow()
        }
    }

    @Test
    fun refusesUnmappedAddresses() {
        val dol = syntheticDol()
        // Move the first section away from both required code addresses.
        writeU32(dol, 0x48, 0x80000000L)
        assertThrows(IllegalArgumentException::class.java) {
            GameCubeDolMoneyPatcher.apply("GNWE69", dol).getOrThrow()
        }
    }

    private fun syntheticDol(): ByteArray {
        val bytes = ByteArray(0x12000)
        // TEXT section 0: file 0x100 -> RAM 0x80040000, size 0x8000
        writeU32(bytes, 0x00, 0x100)
        writeU32(bytes, 0x48, 0x80040000L)
        writeU32(bytes, 0x90, 0x8000)
        // DATA section 0: file 0x8100 -> RAM 0x80440000, size 0x8000
        writeU32(bytes, 0x1C, 0x8100)
        writeU32(bytes, 0x64, 0x80440000L)
        writeU32(bytes, 0xAC, 0x8000)
        writeU32(bytes, 0xE0, 0x80040000L)
        return bytes
    }

    private fun readU32(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)

    private fun writeU32(bytes: ByteArray, offset: Int, value: Long) {
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }
}
