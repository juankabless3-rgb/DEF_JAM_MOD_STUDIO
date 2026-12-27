package com.example

import com.example.core.disc.GameCubeFstParser
import com.example.core.disc.GameCubeHeaderParser
import com.example.core.model.ConsoleType
import com.example.core.model.RvzCompressionType
import com.example.core.rvz.PendingNativeRvzBridge
import com.example.core.rvz.RvzHeaderParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class DiscParsersTest {

    private fun buildGameCubeHeader(
        gameId: String,
        title: String,
        magic: Long = GameCubeHeaderParser.GAMECUBE_MAGIC,
        wiiMagic: Long = 0L,
        revision: Int = 0,
        dolOffset: Long = 0x1E000L,
        fstOffset: Long = 0x42000L,
        fstSize: Long = 0x800L,
    ): ByteArray {
        val bb = ByteBuffer.allocate(GameCubeHeaderParser.HEADER_SIZE_FULL).order(ByteOrder.BIG_ENDIAN)
        val idBytes = gameId.toByteArray(Charsets.US_ASCII)
        bb.put(0, idBytes, 0, idBytes.size.coerceAtMost(6))
        bb.put(0x06, 0.toByte())
        bb.put(0x07, revision.toByte())
        bb.putInt(0x18, wiiMagic.toInt())
        bb.putInt(0x1C, magic.toInt())
        val titleBytes = title.toByteArray(Charsets.US_ASCII)
        for (i in titleBytes.indices) {
            bb.put(0x20 + i, titleBytes[i])
        }
        bb.putInt(0x420, dolOffset.toInt())
        bb.putInt(0x424, fstOffset.toInt())
        bb.putInt(0x428, fstSize.toInt())
        bb.putInt(0x42C, fstSize.toInt())
        return bb.array()
    }

    @Test
    fun parsesValidDefJamFightForNyHeader() {
        val bytes = buildGameCubeHeader(gameId = "GNYE69", title = "DEF JAM FIGHT FOR NY", revision = 0)
        val info = GameCubeHeaderParser.parse(bytes)

        assertEquals("GNYE69", info.gameId)
        assertEquals(ConsoleType.GAMECUBE, info.consoleType)
        assertEquals("NTSC-U (USA)", info.regionLabel)
        assertEquals("Electronic Arts", info.makerName)
        assertEquals("Def Jam: Fight for NY", info.displayTitle)
        assertTrue(info.hasValidGameCubeMagic)
        assertTrue(info.isDefJamTitle)
        assertEquals("Rev 00 DOL", info.revisionLabel)
        assertEquals(0x42000L, info.fstOffset)
    }

    @Test
    fun rejectsInvalidMagicStrictly() {
        val bytes = buildGameCubeHeader(gameId = "GNYE69", title = "FAKE", magic = 0xDEADBEEFL)
        val info = GameCubeHeaderParser.parse(bytes)

        assertFalse(info.hasValidGameCubeMagic)
        assertFalse(info.hasValidWiiMagic)
        assertEquals(ConsoleType.UNKNOWN, info.consoleType)
    }

    @Test
    fun detectsWiiMagicSeparatelyFromGameCube() {
        val bytes = buildGameCubeHeader(
            gameId = "RMCE01",
            title = "Mario Kart Wii",
            magic = 0L,
            wiiMagic = GameCubeHeaderParser.WII_MAGIC,
        )
        val info = GameCubeHeaderParser.parse(bytes)

        assertFalse(info.hasValidGameCubeMagic)
        assertTrue(info.hasValidWiiMagic)
        assertEquals(ConsoleType.WII, info.consoleType)
    }

    @Test
    fun parsesNestedGameCubeFstBinaryTable() {
        val strings = ByteArrayOutputStream()
        fun addString(s: String): Int {
            val offset = strings.size()
            strings.write(s.toByteArray(Charsets.US_ASCII))
            strings.write(0)
            return offset
        }
        val audioDirName = addString("audio")
        val trackName = addString("track01.adx")
        val mainName = addString("main.dol")

        // 4 entries: root(0), audio dir(1..3), track01.adx(2), main.dol(3)
        val table = ByteBuffer.allocate(4 * 12).order(ByteOrder.BIG_ENDIAN)
        // Entry 0: root dir (next=4)
        table.put(0x01)
        table.put(byteArrayOf(0, 0, 0))
        table.putInt(0)
        table.putInt(4)
        // Entry 1: audio dir (parent=0, next=3)
        table.put(0x01)
        table.put(((audioDirName ushr 16) and 0xFF).toByte())
        table.put(((audioDirName ushr 8) and 0xFF).toByte())
        table.put((audioDirName and 0xFF).toByte())
        table.putInt(0)
        table.putInt(3)
        // Entry 2: /audio/track01.adx
        table.put(0x00)
        table.put(((trackName ushr 16) and 0xFF).toByte())
        table.put(((trackName ushr 8) and 0xFF).toByte())
        table.put((trackName and 0xFF).toByte())
        table.putInt(0x10000)
        table.putInt(4096)
        // Entry 3: /main.dol
        table.put(0x00)
        table.put(((mainName ushr 16) and 0xFF).toByte())
        table.put(((mainName ushr 8) and 0xFF).toByte())
        table.put((mainName and 0xFF).toByte())
        table.putInt(0x20000)
        table.putInt(16384)

        val fstBytes = table.array() + strings.toByteArray()
        val parsed = GameCubeFstParser.parse(fstBytes, discSizeBytes = 1024L * 1024L)
        assertTrue(parsed.isSuccess)
        val result = parsed.getOrThrow()
        assertEquals(2, result.fileCount)
        assertEquals(2, result.directoryCount)
        assertEquals("/audio/track01.adx", result.entries[2].fullPath)
        assertEquals(0x10000L, result.entries[2].discOffset)
        assertEquals(4096L, result.entries[2].sizeBytes)
        assertEquals("/main.dol", result.entries[3].fullPath)
        assertTrue(result.warnings.isEmpty())
    }

    @Test
    fun verifiesRvzHeader1Sha1AndExtractsEmbeddedPreview() {
        val buf = ByteBuffer.allocate(RvzHeaderParser.MIN_READ_SIZE).order(ByteOrder.BIG_ENDIAN)
        // Magic "RVZ\x01"
        buf.put(0, 'R'.code.toByte())
        buf.put(1, 'V'.code.toByte())
        buf.put(2, 'Z'.code.toByte())
        buf.put(3, 0x01)
        // Version 1.0.0
        buf.putInt(0x04, 0x01000000)
        buf.putInt(0x0C, 0xDC)
        buf.putLong(0x24, 1459978240L)
        buf.putLong(0x2C, 900000000L)
        // Header 1 SHA-1 over 0x00..0x33
        val h1Bytes = buf.array().copyOfRange(0x00, 0x34)
        val h1Hash = MessageDigest.getInstance("SHA-1").digest(h1Bytes)
        buf.position(0x34)
        buf.put(h1Hash)

        // Header 2 at 0x48: disc_type=GC(1), compression=ZSTD(5), level=5, chunk_size=131072
        buf.position(0x48)
        buf.putInt(1)
        buf.putInt(5)
        buf.putInt(5)
        buf.putInt(131072)

        // Embedded 128-byte GameCube header preview at 0x58
        val embedded = buildGameCubeHeader("GNYE69", "DEF JAM FIGHT FOR NY").copyOfRange(0, 0x80)
        buf.put(embedded)

        val result = RvzHeaderParser.parse(buf.array(), actualFileSize = 900000000L, bridge = PendingNativeRvzBridge())
        assertTrue(result.isSuccess)
        val inspection = result.getOrThrow()
        assertTrue(inspection.containerInfo.header1HashValid)
        assertEquals(RvzCompressionType.ZSTD, inspection.containerInfo.compression)
        assertEquals(131072L, inspection.containerInfo.chunkSizeBytes)
        assertFalse(inspection.containerInfo.nativeBridgeAvailable)
        assertNotNull(inspection.embeddedDiscHeader)
        assertEquals("GNYE69", inspection.embeddedDiscHeader?.gameId)

        // Corrupt a byte in Header 1 and verify SHA-1 fails honestly
        val corrupted = buf.array().copyOf()
        corrupted[0x25] = (corrupted[0x25].toInt() xor 0xFF).toByte()
        val corruptResult = RvzHeaderParser.parse(corrupted, actualFileSize = 900000000L)
        assertTrue(corruptResult.isSuccess)
        assertFalse(corruptResult.getOrThrow().containerInfo.header1HashValid)
    }
}
