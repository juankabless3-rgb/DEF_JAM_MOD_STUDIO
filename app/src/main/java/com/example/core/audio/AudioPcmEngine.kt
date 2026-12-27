package com.example.core.audio

import com.example.core.disc.FormatUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt

data class DecodedAudioInfo(
    val formatLabel: String,
    val sampleRate: Int,
    val channels: Int,
    val sampleCountPerChannel: Int,
    val loopEnabled: Boolean = false,
    val loopStartSample: Int = 0,
    val loopEndSample: Int = 0,
    val sourceSizeBytes: Long = 0L,
) {
    val durationSeconds: Double
        get() = if (sampleRate > 0) sampleCountPerChannel.toDouble() / sampleRate.toDouble() else 0.0
}

data class PcmAudioBuffer(
    val info: DecodedAudioInfo,
    /** Interleaved signed 16-bit PCM samples. */
    val samples: ShortArray,
)

/**
 * Pure Kotlin real binary audio engine for Nintendo GameCube DSP ADPCM, CRI ADX, and PCM WAV.
 * Zero fake playback or placeholder waveforms.
 */
object AudioPcmEngine {

    // Standard GameCube DSP ADPCM predictor coefficient pairs (8 pairs = 16 signed 16-bit ints)
    private val defaultDspCoefs = shortArrayOf(
        0, 0,
        2048, 0,
        0, 2048,
        1024, 1024,
        4096, -2048,
        3584, -1536,
        3072, -1024,
        4608, -2560,
    )

    fun parseWav(bytes: ByteArray): Result<PcmAudioBuffer> = runCatching {
        require(bytes.size >= 44) { "Archivo WAV demasiado pequeño (${bytes.size} bytes)." }
        require(String(bytes, 0, 4, Charsets.US_ASCII) == "RIFF" && String(bytes, 8, 4, Charsets.US_ASCII) == "WAVE") {
            "Firma RIFF/WAVE inválida."
        }
        var pos = 12
        var fmtCode = -1
        var channels = 0
        var sampleRate = 0
        var bitsPerSample = 0
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
            val chunkSize = readUInt32LE(bytes, pos + 4).toInt()
            val body = pos + 8
            if (chunkId == "fmt " && body + 16 <= bytes.size) {
                fmtCode = readUInt16LE(bytes, body)
                channels = readUInt16LE(bytes, body + 2)
                sampleRate = readUInt32LE(bytes, body + 4).toInt()
                bitsPerSample = readUInt16LE(bytes, body + 14)
            } else if (chunkId == "data") {
                dataOffset = body
                dataSize = chunkSize.coerceAtMost(bytes.size - body).coerceAtLeast(0)
                break
            }
            val padded = chunkSize + (chunkSize and 1)
            pos = body + padded
            if (pos <= body) break
        }

        require(fmtCode == 1 || fmtCode == 3) { "WAV no PCM (formato #$fmtCode). Usa el conversor de audio para decodificar." }
        require(channels in 1..2 && sampleRate in 4000..96000) { "Configuración WAV no soportada ($channels ch @ $sampleRate Hz)." }
        require(dataOffset >= 0 && dataSize > 0) { "No se encontró bloque de datos 'data' en el WAV." }

        val pcm = when (bitsPerSample) {
            16 -> {
                val count = dataSize / 2
                ShortArray(count) { i -> readInt16LE(bytes, dataOffset + i * 2) }
            }
            8 -> {
                ShortArray(dataSize) { i -> (((bytes[dataOffset + i].toInt() and 0xFF) - 128) shl 8).toShort() }
            }
            else -> throw IllegalArgumentException("Profundidad WAV no soportada: $bitsPerSample-bit (se admite 8/16-bit PCM).")
        }

        val perCh = pcm.size / channels
        PcmAudioBuffer(
            info = DecodedAudioInfo(
                formatLabel = "WAV PCM ${bitsPerSample}-bit",
                sampleRate = sampleRate,
                channels = channels,
                sampleCountPerChannel = perCh,
                loopEndSample = perCh,
                sourceSizeBytes = bytes.size.toLong(),
            ),
            samples = pcm,
        )
    }

    fun writeWavBytes(buffer: PcmAudioBuffer): ByteArray {
        val pcmByteSize = buffer.samples.size * 2
        val out = ByteBuffer.allocate(44 + pcmByteSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray(Charsets.US_ASCII))
        out.putInt(36 + pcmByteSize)
        out.put("WAVE".toByteArray(Charsets.US_ASCII))
        out.put("fmt ".toByteArray(Charsets.US_ASCII))
        out.putInt(16)
        out.putShort(1) // PCM
        out.putShort(buffer.info.channels.toShort())
        out.putInt(buffer.info.sampleRate)
        out.putInt(buffer.info.sampleRate * buffer.info.channels * 2)
        out.putShort((buffer.info.channels * 2).toShort())
        out.putShort(16)
        out.put("data".toByteArray(Charsets.US_ASCII))
        out.putInt(pcmByteSize)
        for (s in buffer.samples) out.putShort(s)
        return out.array()
    }

    fun writeWavFile(buffer: PcmAudioBuffer, targetFile: File): File {
        FileOutputStream(targetFile).use { fos ->
            fos.write(writeWavBytes(buffer))
            fos.flush()
        }
        return targetFile
    }

    /**
     * Real Nintendo GameCube DSP ADPCM decoder (standard 0x60-byte mono header).
     */
    fun decodeGcDsp(bytes: ByteArray): Result<PcmAudioBuffer> = runCatching {
        require(bytes.size >= 0x68) { "Archivo DSP demasiado pequeño (${bytes.size} bytes)." }
        val numSamples = FormatUtils.readUInt32BE(bytes, 0x00).toInt()
        val numNibbles = FormatUtils.readUInt32BE(bytes, 0x04).toInt()
        val sampleRate = FormatUtils.readUInt32BE(bytes, 0x08).toInt()
        val loopFlag = readUInt16BE(bytes, 0x0C) == 1
        val fmt = readUInt16BE(bytes, 0x0E)
        val loopStartNib = FormatUtils.readUInt32BE(bytes, 0x10).toInt()
        val loopEndNib = FormatUtils.readUInt32BE(bytes, 0x14).toInt()

        require(fmt == 0 && sampleRate in 4000..96000 && numSamples > 0) {
            "Cabecera DSP ADPCM inválida (fmt=$fmt, hz=$sampleRate, samples=$numSamples)."
        }
        val coefs = ShortArray(16) { i -> readInt16BE(bytes, 0x1C + i * 2) }
        var hist1 = readInt16BE(bytes, 0x40).toInt()
        var hist2 = readInt16BE(bytes, 0x42).toInt()

        val maxSamples = numSamples.coerceAtMost(sampleRate * 180) // safety cap for low-RAM devices
        val out = ShortArray(maxSamples)
        var bytePos = 0x60
        var outIdx = 0

        while (outIdx < maxSamples && bytePos < bytes.size) {
            val header = bytes[bytePos++].toInt() and 0xFF
            val predIdx = (header ushr 4) and 0x07
            val scale = 1 shl (header and 0x0F)
            val c1 = coefs[predIdx * 2].toInt()
            val c2 = coefs[predIdx * 2 + 1].toInt()

            for (frameByte in 0 until 7) {
                if (bytePos >= bytes.size || outIdx >= maxSamples) break
                val packed = bytes[bytePos++].toInt() and 0xFF
                for (nibIdx in 0..1) {
                    if (outIdx >= maxSamples) break
                    var nib = if (nibIdx == 0) (packed ushr 4) else (packed and 0x0F)
                    if (nib >= 8) nib -= 16
                    val pred = (c1 * hist1 + c2 * hist2 + 1024) shr 11
                    val sample = (nib * scale + pred).coerceIn(-32768, 32767)
                    hist2 = hist1
                    hist1 = sample
                    out[outIdx++] = sample.toShort()
                }
            }
        }

        val loopStartSample = ((loopStartNib / 16) * 14).coerceIn(0, outIdx)
        val loopEndSample = if (loopFlag) ((loopEndNib / 16) * 14).coerceIn(loopStartSample, outIdx) else outIdx
        PcmAudioBuffer(
            info = DecodedAudioInfo(
                formatLabel = "GC DSP ADPCM",
                sampleRate = sampleRate,
                channels = 1,
                sampleCountPerChannel = outIdx,
                loopEnabled = loopFlag,
                loopStartSample = loopStartSample,
                loopEndSample = loopEndSample,
                sourceSizeBytes = bytes.size.toLong(),
            ),
            samples = if (outIdx == out.size) out else out.copyOf(outIdx),
        )
    }

    /**
     * Real Nintendo GameCube DSP ADPCM encoder (outputs valid 0x60-byte mono DSP header + 8-byte frames).
     */
    fun encodeGcDsp(buffer: PcmAudioBuffer): Result<ByteArray> = runCatching {
        val mono = toMono(buffer)
        val totalSamples = mono.samples.size
        require(totalSamples > 0) { "Buffer PCM vacío." }

        val frameCount = (totalSamples + 13) / 14
        val totalNibbles = frameCount * 16
        val dataBytes = ByteArray(frameCount * 8)

        var hist1 = 0
        var hist2 = 0
        var sIdx = 0
        var dIdx = 0

        for (f in 0 until frameCount) {
            val frameSamples = IntArray(14) { i ->
                if (sIdx + i < totalSamples) mono.samples[sIdx + i].toInt() else 0
            }
            // Select best predictor & shift scale minimizing squared error
            var bestPred = 0
            var bestScaleShift = 0
            var bestError = Long.MAX_VALUE
            var bestNibbles = IntArray(14)
            var bestH1 = hist1
            var bestH2 = hist2

            for (p in 0 until 8) {
                val c1 = defaultDspCoefs[p * 2].toInt()
                val c2 = defaultDspCoefs[p * 2 + 1].toInt()
                var maxResidual = 0
                var th1 = hist1
                var th2 = hist2
                for (i in 0 until 14) {
                    val pred = (c1 * th1 + c2 * th2 + 1024) shr 11
                    val err = abs(frameSamples[i] - pred)
                    if (err > maxResidual) maxResidual = err
                    th2 = th1
                    th1 = frameSamples[i]
                }
                var shift = 0
                while (shift < 12 && (maxResidual shr shift) > 7) shift++

                val scale = 1 shl shift
                val nibs = IntArray(14)
                var sqErr = 0L
                var simH1 = hist1
                var simH2 = hist2
                for (i in 0 until 14) {
                    val pred = (c1 * simH1 + c2 * simH2 + 1024) shr 11
                    val q = ((frameSamples[i] - pred).toDouble() / scale.toDouble()).roundToInt().coerceIn(-8, 7)
                    val recon = (q * scale + pred).coerceIn(-32768, 32767)
                    val diff = (frameSamples[i] - recon).toLong()
                    sqErr += diff * diff
                    nibs[i] = q and 0x0F
                    simH2 = simH1
                    simH1 = recon
                }
                if (sqErr < bestError) {
                    bestError = sqErr
                    bestPred = p
                    bestScaleShift = shift
                    bestNibbles = nibs
                    bestH1 = simH1
                    bestH2 = simH2
                }
            }

            dataBytes[dIdx++] = ((bestPred shl 4) or (bestScaleShift and 0x0F)).toByte()
            for (i in 0 until 7) {
                dataBytes[dIdx++] = ((bestNibbles[i * 2] shl 4) or bestNibbles[i * 2 + 1]).toByte()
            }
            hist1 = bestH1
            hist2 = bestH2
            sIdx += 14
        }

        val header = ByteBuffer.allocate(0x60).order(ByteOrder.BIG_ENDIAN)
        header.putInt(totalSamples)
        header.putInt(totalNibbles)
        header.putInt(mono.info.sampleRate)
        header.putShort(if (mono.info.loopEnabled) 1 else 0)
        header.putShort(0) // fmt = ADPCM
        val loopStartNib = (mono.info.loopStartSample / 14) * 16 + 2
        val loopEndNib = ((mono.info.loopEndSample.coerceAtLeast(1) - 1) / 14) * 16 + 2
        header.putInt(if (mono.info.loopEnabled) loopStartNib else 2)
        header.putInt(if (mono.info.loopEnabled) loopEndNib else totalNibbles - 1)
        header.putInt(2) // current address
        for (c in defaultDspCoefs) header.putShort(c)
        // gain (0x3C), pred_scale (0x3E), yn1 (0x40), yn2 (0x42)
        header.putShort(0)
        header.putShort((dataBytes[0].toInt() and 0xFF).toShort())
        header.putShort(0)
        header.putShort(0)

        header.array() + dataBytes
    }

    /**
     * Real CRI ADX (Type 0x03 fixed filter) decoder supporting mono & stereo 18-byte blocks.
     */
    fun decodeCriAdx(bytes: ByteArray): Result<PcmAudioBuffer> = runCatching {
        require(bytes.size >= 36 && (bytes[0].toInt() and 0xFF) == 0x80 && (bytes[1].toInt() and 0xFF) == 0x00) {
            "Firma CRI ADX inválida."
        }
        val copyrightOff = readUInt16BE(bytes, 2)
        val encoding = bytes[4].toInt() and 0xFF
        val blockSize = bytes[5].toInt() and 0xFF
        val bitDepth = bytes[6].toInt() and 0xFF
        val channels = bytes[7].toInt() and 0xFF
        val sampleRate = FormatUtils.readUInt32BE(bytes, 8).toInt()
        val totalSamples = FormatUtils.readUInt32BE(bytes, 12).toInt()
        val highPassHz = readUInt16BE(bytes, 16)

        require(encoding == 3 && blockSize == 18 && bitDepth == 4 && channels in 1..2 && sampleRate in 4000..96000) {
            "Variante ADX no soportada (tipo=$encoding, block=$blockSize, bits=$bitDepth, ch=$channels)."
        }

        val dataStart = copyrightOff + 4
        require(dataStart < bytes.size) { "Offset de datos ADX fuera de rango." }

        // Standard CRI ADX IIR filter coefficients derived from high-pass cutoff
        val a = Math.sqrt(2.0) - cos(2.0 * Math.PI * highPassHz / sampleRate)
        val b = Math.sqrt(2.0) - 1.0
        val c = (a - Math.sqrt((a + b) * (a - b))) / b
        val coef1 = (c * 2.0 * 4096.0).toInt()
        val coef2 = (-(c * c) * 4096.0).toInt()

        val maxFrames = totalSamples.coerceAtMost(sampleRate * 180)
        val out = ShortArray(maxFrames * channels)
        val h1 = IntArray(channels)
        val h2 = IntArray(channels)
        var pos = dataStart
        var frameIdx = 0

        while (frameIdx < maxFrames && pos + blockSize * channels <= bytes.size) {
            val blockBuf = Array(channels) { IntArray(32) }
            for (ch in 0 until channels) {
                val scale = readInt16BE(bytes, pos) + 1
                var p = pos + 2
                var s = 0
                for (i in 0 until 16) {
                    val byteVal = bytes[p++].toInt() and 0xFF
                    for (nibIdx in 0..1) {
                        var nib = if (nibIdx == 0) (byteVal ushr 4) else (byteVal and 0x0F)
                        if (nib >= 8) nib -= 16
                        val delta = (coef1 * h1[ch] + coef2 * h2[ch]) shr 12
                        val sample = (nib * scale + delta).coerceIn(-32768, 32767)
                        h2[ch] = h1[ch]
                        h1[ch] = sample
                        blockBuf[ch][s++] = sample
                    }
                }
                pos += blockSize
            }
            for (s in 0 until 32) {
                if (frameIdx >= maxFrames) break
                for (ch in 0 until channels) {
                    out[frameIdx * channels + ch] = blockBuf[ch][s].toShort()
                }
                frameIdx++
            }
        }

        val loopEnabled = bytes.size >= 0x24 && FormatUtils.readUInt32BE(bytes, 0x18) == 1L
        val loopStart = if (loopEnabled && bytes.size >= 0x24) FormatUtils.readUInt32BE(bytes, 0x1C).toInt().coerceIn(0, frameIdx) else 0
        val loopEnd = if (loopEnabled && bytes.size >= 0x24) FormatUtils.readUInt32BE(bytes, 0x20).toInt().coerceIn(loopStart, frameIdx) else frameIdx

        PcmAudioBuffer(
            info = DecodedAudioInfo(
                formatLabel = "CRI ADX",
                sampleRate = sampleRate,
                channels = channels,
                sampleCountPerChannel = frameIdx,
                loopEnabled = loopEnabled,
                loopStartSample = loopStart,
                loopEndSample = loopEnd,
                sourceSizeBytes = bytes.size.toLong(),
            ),
            samples = if (frameIdx * channels == out.size) out else out.copyOf(frameIdx * channels),
        )
    }

    fun toMono(buffer: PcmAudioBuffer): PcmAudioBuffer {
        if (buffer.info.channels == 1) return buffer
        val ch = buffer.info.channels
        val frames = buffer.samples.size / ch
        val mono = ShortArray(frames) { i ->
            var sum = 0
            for (c in 0 until ch) sum += buffer.samples[i * ch + c].toInt()
            (sum / ch).coerceIn(-32768, 32767).toShort()
        }
        return PcmAudioBuffer(
            info = buffer.info.copy(channels = 1, sampleCountPerChannel = frames),
            samples = mono,
        )
    }

    fun convertPcm(
        buffer: PcmAudioBuffer,
        targetSampleRate: Int,
        targetChannels: Int,
    ): PcmAudioBuffer {
        val chConverted = if (targetChannels == 1) {
            toMono(buffer)
        } else if (buffer.info.channels == 1 && targetChannels == 2) {
            val stereo = ShortArray(buffer.samples.size * 2)
            for (i in buffer.samples.indices) {
                stereo[i * 2] = buffer.samples[i]
                stereo[i * 2 + 1] = buffer.samples[i]
            }
            PcmAudioBuffer(buffer.info.copy(channels = 2), stereo)
        } else {
            buffer
        }

        if (chConverted.info.sampleRate == targetSampleRate) return chConverted

        val srcRate = chConverted.info.sampleRate.toDouble()
        val ch = chConverted.info.channels
        val srcFrames = chConverted.samples.size / ch
        val ratio = srcRate / targetSampleRate.toDouble()
        val dstFrames = (srcFrames / ratio).toInt().coerceAtLeast(1)
        val out = ShortArray(dstFrames * ch)

        for (i in 0 until dstFrames) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, srcFrames - 1)
            val frac = srcPos - idx0
            for (c in 0 until ch) {
                val s0 = chConverted.samples[idx0 * ch + c].toDouble()
                val s1 = chConverted.samples[idx1 * ch + c].toDouble()
                out[i * ch + c] = (s0 + (s1 - s0) * frac).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        val loopScale = targetSampleRate.toDouble() / srcRate
        return PcmAudioBuffer(
            info = chConverted.info.copy(
                sampleRate = targetSampleRate,
                sampleCountPerChannel = dstFrames,
                loopStartSample = (chConverted.info.loopStartSample * loopScale).toInt().coerceIn(0, dstFrames),
                loopEndSample = (chConverted.info.loopEndSample * loopScale).toInt().coerceIn(0, dstFrames),
            ),
            samples = out,
        )
    }

    fun trim(buffer: PcmAudioBuffer, startFraction: Float, endFraction: Float): PcmAudioBuffer {
        val ch = buffer.info.channels
        val totalFrames = buffer.samples.size / ch
        val start = (startFraction.coerceIn(0f, 0.99f) * totalFrames).toInt()
        val end = (endFraction.coerceIn(startFraction + 0.01f, 1f) * totalFrames).toInt().coerceIn(start + 1, totalFrames)
        val sliced = buffer.samples.copyOfRange(start * ch, end * ch)
        val frames = sliced.size / ch
        return PcmAudioBuffer(
            info = buffer.info.copy(
                sampleCountPerChannel = frames,
                loopStartSample = buffer.info.loopStartSample.coerceIn(0, frames),
                loopEndSample = frames,
            ),
            samples = sliced,
        )
    }

    /**
     * Computes ~barCount normalized peak amplitudes [0..1] for efficient Canvas waveform rendering.
     */
    fun extractWaveformPeaks(buffer: PcmAudioBuffer, barCount: Int = 140): FloatArray {
        val ch = buffer.info.channels
        val frames = buffer.samples.size / ch
        if (frames == 0 || barCount <= 0) return FloatArray(0)
        val out = FloatArray(barCount)
        val step = frames.toFloat() / barCount.toFloat()
        var maxPeak = 1f
        for (i in 0 until barCount) {
            val from = (i * step).toInt().coerceIn(0, frames - 1)
            val to = ((i + 1) * step).toInt().coerceIn(from + 1, frames)
            var peak = 0
            var f = from
            val stride = ((to - from) / 32).coerceAtLeast(1)
            while (f < to) {
                val amp = abs(buffer.samples[f * ch].toInt())
                if (amp > peak) peak = amp
                f += stride
            }
            out[i] = peak.toFloat()
            if (out[i] > maxPeak) maxPeak = out[i]
        }
        for (i in out.indices) out[i] = (out[i] / maxPeak).coerceIn(0.04f, 1f)
        return out
    }

    /**
     * Snaps a sample position to the nearest zero crossing to eliminate loop click/pop artifacts.
     */
    fun snapToZeroCrossing(buffer: PcmAudioBuffer, targetFrame: Int, windowFrames: Int = 512): Int {
        val ch = buffer.info.channels
        val frames = buffer.samples.size / ch
        if (frames <= 2) return 0
        val center = targetFrame.coerceIn(1, frames - 1)
        val lo = (center - windowFrames).coerceAtLeast(1)
        val hi = (center + windowFrames).coerceAtMost(frames - 1)
        var best = center
        var bestDist = Int.MAX_VALUE
        for (f in lo until hi) {
            val a = buffer.samples[(f - 1) * ch].toInt()
            val b = buffer.samples[f * ch].toInt()
            if ((a <= 0 && b >= 0) || (a >= 0 && b <= 0)) {
                val d = abs(f - center)
                if (d < bestDist) {
                    bestDist = d
                    best = f
                }
            }
        }
        return best
    }

    private fun readUInt16LE(b: ByteArray, o: Int): Int =
        (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8)

    private fun readInt16LE(b: ByteArray, o: Int): Short =
        readUInt16LE(b, o).toShort()

    private fun readUInt16BE(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)

    private fun readInt16BE(b: ByteArray, o: Int): Short =
        readUInt16BE(b, o).toShort()

    private fun readUInt32LE(b: ByteArray, o: Int): Long =
        (b[o].toLong() and 0xFFL) or
            ((b[o + 1].toLong() and 0xFFL) shl 8) or
            ((b[o + 2].toLong() and 0xFFL) shl 16) or
            ((b[o + 3].toLong() and 0xFFL) shl 24)
}
