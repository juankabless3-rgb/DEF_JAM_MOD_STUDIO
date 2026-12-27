package com.example.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Offline Android audio importer (MediaExtractor + MediaCodec -> 16-bit PCM)
 * and real-time AudioTrack player supporting loop points, pause/resume, seek, and volume.
 */
object AndroidAudioImporter {
    private const val MAX_DECODED_BYTES = 24 * 1024 * 1024 // ~2 min stereo 48kHz cap for Galaxy A51 RAM safety

    suspend fun decodeUriToPcm(context: Context, uri: Uri, displayName: String): Result<PcmAudioBuffer> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawBytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bos = ByteArrayOutputStream()
                    val buf = ByteArray(32 * 1024)
                    var total = 0
                    while (true) {
                        val n = stream.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > 28 * 1024 * 1024) {
                            throw IllegalStateException("Archivo de audio demasiado grande para edición en RAM (>28 MB).")
                        }
                        bos.write(buf, 0, n)
                    }
                    bos.toByteArray()
                } ?: throw IllegalStateException("No se pudo abrir el archivo de audio.")

                decodeBytes(context, uri, displayName, rawBytes).getOrThrow()
            }
        }

    fun decodeBytes(context: Context?, uri: Uri?, displayName: String, rawBytes: ByteArray): Result<PcmAudioBuffer> {
        val ext = displayName.substringAfterLast('.', "").lowercase()
        // Try specialized GameCube/CRI binary decoders first
        if (rawBytes.size >= 4 && rawBytes[0] == 0x80.toByte() && rawBytes[1] == 0x00.toByte()) {
            val adx = AudioPcmEngine.decodeCriAdx(rawBytes)
            if (adx.isSuccess) return adx
        }
        if (ext == "dsp" && rawBytes.size >= 0x68) {
            val dsp = AudioPcmEngine.decodeGcDsp(rawBytes)
            if (dsp.isSuccess) return dsp
        }
        if (rawBytes.size >= 12 &&
            String(rawBytes, 0, 4, Charsets.US_ASCII) == "RIFF" &&
            String(rawBytes, 8, 4, Charsets.US_ASCII) == "WAVE"
        ) {
            val wav = AudioPcmEngine.parseWav(rawBytes)
            if (wav.isSuccess) return wav
        }
        // Fallback: real Android MediaExtractor + MediaCodec for MP3 / OGG / M4A / AAC / FLAC
        if (context != null && uri != null) {
            return decodeWithMediaCodec(context, uri, displayName, rawBytes.size.toLong())
        }
        return Result.failure(UnsupportedOperationException("Formato de audio no compatible directamente: $displayName"))
    }

    private fun decodeWithMediaCodec(
        context: Context,
        uri: Uri,
        displayName: String,
        sourceSize: Long,
    ): Result<PcmAudioBuffer> = runCatching {
        val extractor = MediaExtractor()
        extractor.setDataSource(context, uri, null)
        var trackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                trackIndex = i
                format = f
                break
            }
        }
        require(trackIndex >= 0 && format != null) { "No se encontró pista de audio válida en $displayName." }
        extractor.selectTrack(trackIndex)
        val mime = format.getString(MediaFormat.KEY_MIME)!!
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val pcmOut = ByteArrayOutputStream()
        val info = MediaCodec.BufferInfo()
        var outputSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
        var outputChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
        var sawInputEos = false
        var sawOutputEos = false

        try {
            while (!sawOutputEos && pcmOut.size() < MAX_DECODED_BYTES) {
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEos = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            pcmOut.write(chunk)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val nf = codec.outputFormat
                        outputSampleRate = nf.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        outputChannels = nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            runCatching { extractor.release() }
        }

        val rawPcm = pcmOut.toByteArray()
        require(rawPcm.size >= 4) { "No se obtuvieron muestras PCM al decodificar $displayName." }
        val sampleCount = rawPcm.size / 2
        val shorts = ShortArray(sampleCount) { i ->
            ((rawPcm[i * 2].toInt() and 0xFF) or ((rawPcm[i * 2 + 1].toInt() and 0xFF) shl 8)).toShort()
        }
        val safeChannels = outputChannels.coerceIn(1, 2)
        val perCh = shorts.size / safeChannels
        PcmAudioBuffer(
            info = DecodedAudioInfo(
                formatLabel = mime.substringAfter("audio/").uppercase(),
                sampleRate = outputSampleRate,
                channels = safeChannels,
                sampleCountPerChannel = perCh,
                loopEndSample = perCh,
                sourceSizeBytes = sourceSize,
            ),
            samples = shorts,
        )
    }
}

class StudioAudioPlayer {
    private var audioTrack: AudioTrack? = null
    private var playJob: Job? = null
    @Volatile private var paused = false
    @Volatile private var currentVolume = 1f
    @Volatile private var currentFramePos = 0

    fun play(
        scope: CoroutineScope,
        buffer: PcmAudioBuffer,
        startFrame: Int = 0,
        endFrame: Int = buffer.info.sampleCountPerChannel,
        loopEnabled: Boolean = false,
        loopStartFrame: Int = 0,
        loopEndFrame: Int = endFrame,
        volume: Float = 1f,
        onProgress: (frame: Int, isPlaying: Boolean) -> Unit,
    ) {
        stop()
        paused = false
        currentVolume = volume.coerceIn(0f, 1f)
        val ch = buffer.info.channels
        val sr = buffer.info.sampleRate
        val totalFrames = buffer.info.sampleCountPerChannel
        if (totalFrames <= 0) return

        val safeStart = startFrame.coerceIn(0, totalFrames - 1)
        val safeEnd = endFrame.coerceIn(safeStart + 1, totalFrames)
        val safeLoopStart = loopStartFrame.coerceIn(safeStart, safeEnd - 1)
        val safeLoopEnd = loopEndFrame.coerceIn(safeLoopStart + 1, safeEnd)
        currentFramePos = safeStart

        val chMask = if (ch == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val minBuf = AudioTrack.getMinBufferSize(sr, chMask, AudioFormat.ENCODING_PCM_16BIT)
            .coerceAtLeast(4096)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(chMask)
                    .build()
            )
            .setBufferSizeInBytes(minBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        track.setVolume(currentVolume)
        audioTrack = track
        track.play()

        playJob = scope.launch(Dispatchers.IO) {
            val chunkFrames = 2048
            try {
                while (isActive) {
                    if (paused) {
                        kotlinx.coroutines.delay(40)
                        continue
                    }
                    val limit = if (loopEnabled) safeLoopEnd else safeEnd
                    val remaining = limit - currentFramePos
                    if (remaining <= 0) {
                        if (loopEnabled) {
                            currentFramePos = safeLoopStart
                            continue
                        } else {
                            break
                        }
                    }
                    val count = minOf(chunkFrames, remaining)
                    val offsetShorts = currentFramePos * ch
                    val lengthShorts = count * ch
                    track.setVolume(currentVolume)
                    val written = track.write(buffer.samples, offsetShorts, lengthShorts)
                    if (written <= 0) break
                    currentFramePos += written / ch
                    onProgress(currentFramePos, true)
                }
            } finally {
                runCatching { track.stop() }
                runCatching { track.release() }
                if (audioTrack === track) audioTrack = null
                onProgress(currentFramePos, false)
            }
        }
    }

    fun setPaused(pause: Boolean) {
        paused = pause
        runCatching {
            if (pause) audioTrack?.pause() else audioTrack?.play()
        }
    }

    fun setVolume(vol: Float) {
        currentVolume = vol.coerceIn(0f, 1f)
        runCatching { audioTrack?.setVolume(currentVolume) }
    }

    fun seekTo(frame: Int, totalFrames: Int) {
        currentFramePos = frame.coerceIn(0, (totalFrames - 1).coerceAtLeast(0))
    }

    fun stop() {
        playJob?.cancel()
        playJob = null
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
        paused = false
    }
}
