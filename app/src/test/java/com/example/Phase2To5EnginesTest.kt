package com.example

import com.example.core.audio.AudioPcmEngine
import com.example.core.audio.DecodedAudioInfo
import com.example.core.audio.PcmAudioBuffer
import com.example.core.character.ObjMeshParser
import com.example.core.disc.BinaryResourceInspector
import com.example.core.disc.GameCubeDolParser
import com.example.core.disc.ResourceCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sin

class Phase2To5EnginesTest {

    @Test
    fun parsesValidGameCubeDolHeader() {
        val bb = ByteBuffer.allocate(0x100).order(ByteOrder.BIG_ENDIAN)
        bb.putInt(0x00, 0x0100)       // text0 file offset
        bb.putInt(0x48, 0x80003100.toInt()) // text0 load addr
        bb.putInt(0x90, 0x2000)       // text0 size
        bb.putInt(0x1C, 0x2100)       // data0 file offset
        bb.putInt(0x64, 0x80005100.toInt()) // data0 load addr
        bb.putInt(0xAC, 0x800)        // data0 size
        bb.putInt(0xD8, 0x80010000.toInt()) // BSS addr
        bb.putInt(0xDC, 0x4000)       // BSS size
        bb.putInt(0xE0, 0x80003100.toInt()) // entry point

        val info = GameCubeDolParser.parse(bb.array()).getOrThrow()
        assertTrue(info.isPlausibleGameCubeDol)
        assertEquals(0x80003100L, info.entryPoint)
        assertEquals(1, info.textSectionCount)
        assertEquals(1, info.dataSectionCount)
        assertEquals(0x2800L, info.totalMappedBytes)
    }

    @Test
    fun inspectsBinaryHeadersWithoutTrustingExtension() {
        // Fake .adx file containing random garbage must be reported UNKNOWN
        val fakeAdx = byteArrayOf(0x11, 0x22, 0x33, 0x44, 0x55, 0x66)
        val unknown = BinaryResourceInspector.inspect("song.adx", fakeAdx.size.toLong(), fakeAdx)
        assertEquals(ResourceCategory.UNKNOWN, unknown.category)
        assertFalse(unknown.extensionMatchesContent)

        // Real Nintendo TPL magic disguised with .bin extension
        val tpl = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0x0020AF30)
            putInt(2)
            putInt(12)
        }.array()
        val tplReport = BinaryResourceInspector.inspect("mystery.bin", 1024L, tpl)
        assertEquals(ResourceCategory.TEXTURE, tplReport.category)
        assertTrue(tplReport.detectedFormat.contains("TPL"))

        // Real EA BIGF archive header with 1 internal entry
        val big = ByteBuffer.allocate(64).order(ByteOrder.BIG_ENDIAN)
        big.put("BIGF".toByteArray(Charsets.US_ASCII))
        big.order(ByteOrder.LITTLE_ENDIAN).putInt(4096)
        big.order(ByteOrder.BIG_ENDIAN).putInt(1)
        big.putInt(64)
        big.putInt(64)
        big.putInt(512)
        big.put("fighter.o\u0000".toByteArray(Charsets.US_ASCII))
        val bigReport = BinaryResourceInspector.inspect("roster.viv", 4096L, big.array())
        assertEquals(ResourceCategory.ARCHIVE, bigReport.category)
        assertEquals(1, bigReport.bigArchiveEntries.size)
        assertEquals("fighter.o", bigReport.bigArchiveEntries[0].name)
    }

    @Test
    fun wavRoundTripConvertWaveformAndZeroCrossing() {
        val sr = 44100
        val frames = 22050 // 0.5 s sine wave
        val samples = ShortArray(frames * 2) { idx ->
            val f = idx / 2
            (sin(2.0 * Math.PI * 440.0 * f / sr) * 16000.0).toInt().toShort()
        }
        val orig = PcmAudioBuffer(
            info = DecodedAudioInfo("TEST", sr, 2, frames, loopEndSample = frames),
            samples = samples,
        )

        val wavBytes = AudioPcmEngine.writeWavBytes(orig)
        val decoded = AudioPcmEngine.parseWav(wavBytes).getOrThrow()
        assertEquals(sr, decoded.info.sampleRate)
        assertEquals(2, decoded.info.channels)
        assertEquals(frames, decoded.info.sampleCountPerChannel)

        val resampled = AudioPcmEngine.convertPcm(decoded, targetSampleRate = 32000, targetChannels = 1)
        assertEquals(32000, resampled.info.sampleRate)
        assertEquals(1, resampled.info.channels)

        val peaks = AudioPcmEngine.extractWaveformPeaks(resampled, barCount = 40)
        assertEquals(40, peaks.size)
        assertTrue(peaks.maxOrNull()!! > 0.9f)

        val snapped = AudioPcmEngine.snapToZeroCrossing(resampled, 5000, windowFrames = 256)
        assertTrue(snapped in 4744..5256)
    }

    @Test
    fun gcDspAdpcmEncodeDecodeRoundTrip() {
        val sr = 32000
        val frames = 1400
        val mono = ShortArray(frames) { i ->
            (sin(2.0 * Math.PI * 300.0 * i / sr) * 12000.0).toInt().toShort()
        }
        val src = PcmAudioBuffer(
            info = DecodedAudioInfo("PCM", sr, 1, frames, loopEnabled = true, loopStartSample = 140, loopEndSample = 1260),
            samples = mono,
        )
        val dspBytes = AudioPcmEngine.encodeGcDsp(src).getOrThrow()
        assertTrue(dspBytes.size >= 0x60)

        val decoded = AudioPcmEngine.decodeGcDsp(dspBytes).getOrThrow()
        assertEquals(sr, decoded.info.sampleRate)
        assertEquals(1, decoded.info.channels)
        assertEquals(frames, decoded.info.sampleCountPerChannel)
        assertTrue(decoded.info.loopEnabled)
    }

    @Test
    fun parsesWavefrontObjAndProvidesCalibrationRig() {
        val obj = """
            # Simple triangle
            v 0.0 0.0 0.0
            v 1.0 0.0 0.0
            v 0.0 1.0 0.0
            f 1 2 3
        """.trimIndent()
        val parsed = ObjMeshParser.parseObj(obj, "tri.obj").getOrThrow()
        assertFalse(parsed.isCalibrationRig)
        assertEquals(3, parsed.vertexCount)
        assertEquals(1, parsed.faceCount)

        val rig = ObjMeshParser.createMaterialCalibrationRig()
        assertTrue(rig.isCalibrationRig)
        assertTrue(rig.faceCount >= 30)
    }
}
