package com.example

import com.example.core.disc.GameCubeFstParser
import com.example.core.disc.GameCubeHeaderParser
import com.example.core.graphics.GxPaletteFormat
import com.example.core.graphics.GxTextureEngine
import com.example.core.graphics.GxTextureFormat
import com.example.core.iso.GameCubeIsoBuilder
import com.example.core.mod.ModPackageEngine
import com.example.core.model.StagedModCategory
import com.example.core.model.StagedModRecord
import com.example.core.model.StagedModStatus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files

class Phase6To9EnginesTest {

    @Test
    fun tplHeaderAndRgb565TileDecodeSucceeds() {
        // Build minimal 4x4 RGB565 TPL:
        // Header (12 bytes): magic, imageCount=1, tableOffset=12
        // Entry table (8 bytes): imgHeaderOff=20, palHeaderOff=0
        // Image header (36 bytes): height=4, width=4, fmt=4 (RGB565), dataOff=64
        // Pixel data at 64: 16 pixels * 2 bytes = 32 bytes (all pure red 0xF800)
        val tpl = ByteArray(96)
        writeU32BE(tpl, 0, GxTextureEngine.TPL_MAGIC)
        writeU32BE(tpl, 4, 1L)
        writeU32BE(tpl, 8, 12L)
        writeU32BE(tpl, 12, 20L)
        writeU32BE(tpl, 16, 0L)
        // Image header at 20
        writeU16BE(tpl, 20, 4) // height
        writeU16BE(tpl, 22, 4) // width
        writeU32BE(tpl, 24, GxTextureFormat.RGB565.code.toLong())
        writeU32BE(tpl, 28, 64L)
        // Pixel data at 64: solid red (0xF800)
        for (i in 0 until 16) {
            writeU16BE(tpl, 64 + i * 2, 0xF800)
        }

        val info = GxTextureEngine.parseTplHeader(tpl).getOrThrow()
        assertEquals(1, info.imageCount)
        assertEquals(4, info.textures[0].width)
        assertEquals(4, info.textures[0].height)
        assertEquals(GxTextureFormat.RGB565, info.textures[0].format)
        assertEquals(GxPaletteFormat.NONE, info.textures[0].paletteFormat)

        val pixels = GxTextureEngine.decodeTplPixelsToArgb(tpl, info.textures[0]).getOrThrow()
        assertEquals(16, pixels.size)
        // Expect pure opaque red 0xFFFF0000
        assertEquals(0xFFFF0000.toInt(), pixels[0])
        assertEquals(0xFFFF0000.toInt(), pixels[15])
    }

    @Test
    fun tplRgb5A3AndRgba8AndI8DecodeAccurately() {
        // RGB5A3 4x4 translucent pixel (top bit 0: A=4, R=15, G=0, B=0 -> 0x4F00)
        val tpl5a3 = ByteArray(96)
        writeU32BE(tpl5a3, 0, GxTextureEngine.TPL_MAGIC)
        writeU32BE(tpl5a3, 4, 1L)
        writeU32BE(tpl5a3, 8, 12L)
        writeU32BE(tpl5a3, 12, 20L)
        writeU16BE(tpl5a3, 20, 4)
        writeU16BE(tpl5a3, 22, 4)
        writeU32BE(tpl5a3, 24, GxTextureFormat.RGB5A3.code.toLong())
        writeU32BE(tpl5a3, 28, 64L)
        writeU16BE(tpl5a3, 64, 0x4F00)
        val info5a3 = GxTextureEngine.parseTplHeader(tpl5a3).getOrThrow()
        val px5a3 = GxTextureEngine.decodeTplPixelsToArgb(tpl5a3, info5a3.textures[0]).getOrThrow()
        val alpha = (px5a3[0] ushr 24) and 0xFF
        val red = (px5a3[0] ushr 16) and 0xFF
        assertTrue("Expected translucent alpha, got $alpha", alpha in 140..150)
        assertEquals(255, red)

        // RGBA8 4x4 block (64 bytes at offset 64): pixel 0 has A=200, R=10, G=20, B=30
        val tplRgba = ByteArray(128)
        writeU32BE(tplRgba, 0, GxTextureEngine.TPL_MAGIC)
        writeU32BE(tplRgba, 4, 1L)
        writeU32BE(tplRgba, 8, 12L)
        writeU32BE(tplRgba, 12, 20L)
        writeU16BE(tplRgba, 20, 4)
        writeU16BE(tplRgba, 22, 4)
        writeU32BE(tplRgba, 24, GxTextureFormat.RGBA8.code.toLong())
        writeU32BE(tplRgba, 28, 64L)
        tplRgba[64] = 200.toByte()
        tplRgba[65] = 10.toByte()
        tplRgba[96] = 20.toByte()
        tplRgba[97] = 30.toByte()
        val infoRgba = GxTextureEngine.parseTplHeader(tplRgba).getOrThrow()
        val pxRgba = GxTextureEngine.decodeTplPixelsToArgb(tplRgba, infoRgba.textures[0]).getOrThrow()
        assertEquals(0xC80A141E.toInt(), pxRgba[0])

        // I8 8x4 tile
        val tplI8 = ByteArray(96)
        writeU32BE(tplI8, 0, GxTextureEngine.TPL_MAGIC)
        writeU32BE(tplI8, 4, 1L)
        writeU32BE(tplI8, 8, 12L)
        writeU32BE(tplI8, 12, 20L)
        writeU16BE(tplI8, 20, 4)
        writeU16BE(tplI8, 22, 8)
        writeU32BE(tplI8, 24, GxTextureFormat.I8.code.toLong())
        writeU32BE(tplI8, 28, 64L)
        tplI8[64] = 0x7F.toByte()
        val infoI8 = GxTextureEngine.parseTplHeader(tplI8).getOrThrow()
        val pxI8 = GxTextureEngine.decodeTplPixelsToArgb(tplI8, infoI8.textures[0]).getOrThrow()
        assertEquals(0xFF7F7F7F.toInt(), pxI8[0])
    }

    @Test
    fun modConflictDetectorFlagsOnlyActiveDuplicatePaths() {
        val base = StagedModRecord(
            id = 1,
            sourceDiscId = 1,
            gameId = "GNYE69",
            category = StagedModCategory.CHARACTER_CLOTHING,
            targetFstPath = "/style/jacket.tpl",
            targetLabel = "Jacket A",
            originalSizeBytes = 100,
            originalCrc32 = null,
            replacementLocalPath = "/tmp/a",
            replacementFileName = "a",
            replacementSizeBytes = 100,
            replacementCrc32 = "00000001",
            replacementSha1 = "AA",
            sizeFitsOriginalSlot = true,
            isAligned32Bytes = false,
            loopMetadataNote = null,
            status = StagedModStatus.STAGED_ACTIVE,
            createdAtMillis = 1L,
        )
        val dupActive = base.copy(id = 2, targetFstPath = "/STYLE/JACKET.TPL", targetLabel = "Jacket B")
        val dupDisabled = base.copy(id = 3, targetFstPath = "/style/shoes.tpl", status = StagedModStatus.DISABLED)
        val uniqueActive = base.copy(id = 4, targetFstPath = "/style/shoes.tpl", status = StagedModStatus.STAGED_ACTIVE)

        val conflicts = ModPackageEngine.detectConflicts(listOf(base, dupActive, dupDisabled, uniqueActive))
        assertEquals(1, conflicts.size)
        assertEquals("/style/jacket.tpl", conflicts[0].targetPath)
        assertEquals(2, conflicts[0].mods.size)
    }

    @Test
    fun syntheticGameCubeIsoRebuildPreservesUnmodifiedFilesAndVerifiesSha256() = runBlocking {
        val tmpDir = Files.createTempDirectory("gc_iso_test").toFile()
        try {
            val srcIso = File(tmpDir, "source.iso")
            val outIso = File(tmpDir, "rebuilt.iso")
            val replacementFile = File(tmpDir, "new_music.bin")

            val keepContent = "ORIGINAL_DEFJAM_KEEP_FILE_DATA_0123456789".toByteArray(Charsets.UTF_8)
            val oldMusic = "OLD_TRACK_BYTES_12345".toByteArray(Charsets.UTF_8)
            val newMusic = "NEW_CUSTOM_REMIX_LONGER_THAN_ORIGINAL_TRACK_9876543210_OK".toByteArray(Charsets.UTF_8)
            replacementFile.writeBytes(newMusic)

            // Build FST with 3 entries: root dir + music.bin + keep.bin
            val strTable = "music.bin\u0000keep.bin\u0000".toByteArray(Charsets.UTF_8)
            val fstSize = 3 * GameCubeFstParser.ENTRY_SIZE_BYTES + strTable.size
            val fstOffset = 0x2500L
            val file1Offset = 0x2600L // 32-byte aligned
            val file2Offset = 0x2640L // 32-byte aligned

            val fst = ByteArray(fstSize)
            // Entry 0: root dir (flags=1, nameOff=0, parent=0, next=3)
            fst[0] = 1
            writeU32BE(fst, 4, 0L)
            writeU32BE(fst, 8, 3L)
            // Entry 1: music.bin (flags=0, nameOff=0)
            fst[12] = 0
            fst[15] = 0
            writeU32BE(fst, 16, file1Offset)
            writeU32BE(fst, 20, oldMusic.size.toLong())
            // Entry 2: keep.bin (flags=0, nameOff=10)
            fst[24] = 0
            fst[27] = 10
            writeU32BE(fst, 28, file2Offset)
            writeU32BE(fst, 32, keepContent.size.toLong())
            System.arraycopy(strTable, 0, fst, 36, strTable.size)

            val header = ByteArray(GameCubeHeaderParser.HEADER_SIZE_FULL)
            System.arraycopy("GNYE69".toByteArray(Charsets.US_ASCII), 0, header, 0, 6)
            writeU32BE(header, 0x1C, GameCubeHeaderParser.GAMECUBE_MAGIC)
            System.arraycopy("Def Jam Test".toByteArray(Charsets.US_ASCII), 0, header, 0x20, 12)
            writeU32BE(header, 0x420, 0x1000L) // DOL offset
            writeU32BE(header, 0x424, fstOffset)
            writeU32BE(header, 0x428, fstSize.toLong())
            writeU32BE(header, 0x42C, fstSize.toLong())

            RandomAccessFile(srcIso, "rw").use { raf ->
                raf.setLength(file2Offset + 128L)
                raf.seek(0L)
                raf.write(header)
                raf.seek(fstOffset)
                raf.write(fst)
                raf.seek(file1Offset)
                raf.write(oldMusic)
                raf.seek(file2Offset)
                raf.write(keepContent)
            }

            val report = GameCubeIsoBuilder.rebuildIsoFromFile(
                sourceIso = srcIso,
                outputIso = outIso,
                replacementsByFstPath = mapOf("/music.bin" to replacementFile),
            ).getOrThrow()

            assertTrue("Expected valid integrity report: ${report.warnings}", report.integrityValid)
            assertEquals(1, report.replacedFileCount)
            assertEquals(2, report.totalFileCount)
            assertEquals(64, report.sha256Hex.length)

            // Re-parse rebuilt ISO header & FST and check actual bytes
            RandomAccessFile(outIso, "r").use { raf ->
                val outHdr = ByteArray(GameCubeHeaderParser.HEADER_SIZE_FULL)
                raf.readFully(outHdr)
                val parsedHdr = GameCubeHeaderParser.parse(outHdr)
                assertTrue(parsedHdr.hasValidGameCubeMagic)

                val outFstBytes = ByteArray(parsedHdr.fstSize.toInt())
                raf.seek(parsedHdr.fstOffset)
                raf.readFully(outFstBytes)
                val outFst = GameCubeFstParser.parse(outFstBytes, outIso.length()).getOrThrow()

                val musicEntry = outFst.entries.first { it.fullPath == "/music.bin" }
                val keepEntry = outFst.entries.first { it.fullPath == "/keep.bin" }

                assertEquals(0L, musicEntry.discOffset % 32L)
                assertEquals(0L, keepEntry.discOffset % 32L)
                assertEquals(newMusic.size.toLong(), musicEntry.sizeBytes)
                assertEquals(keepContent.size.toLong(), keepEntry.sizeBytes)

                val actualMusic = ByteArray(musicEntry.sizeBytes.toInt())
                raf.seek(musicEntry.discOffset)
                raf.readFully(actualMusic)
                assertArrayEquals(newMusic, actualMusic)

                val actualKeep = ByteArray(keepEntry.sizeBytes.toInt())
                raf.seek(keepEntry.discOffset)
                raf.readFully(actualKeep)
                assertArrayEquals(keepContent, actualKeep)
            }

            // Confirm original ISO was never altered
            RandomAccessFile(srcIso, "r").use { raf ->
                val origCheck = ByteArray(oldMusic.size)
                raf.seek(file1Offset)
                raf.readFully(origCheck)
                assertArrayEquals(oldMusic, origCheck)
            }
        } finally {
            tmpDir.deleteRecursively()
        }
    }

    private fun writeU16BE(buf: ByteArray, off: Int, value: Int) {
        buf[off] = ((value ushr 8) and 0xFF).toByte()
        buf[off + 1] = (value and 0xFF).toByte()
    }

    private fun writeU32BE(buf: ByteArray, off: Int, value: Long) {
        buf[off] = ((value ushr 24) and 0xFFL).toByte()
        buf[off + 1] = ((value ushr 16) and 0xFFL).toByte()
        buf[off + 2] = ((value ushr 8) and 0xFFL).toByte()
        buf[off + 3] = (value and 0xFFL).toByte()
    }
}
