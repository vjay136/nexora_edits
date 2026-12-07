package com.nexora.edits

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Decodes into reversed interleaved sample frames. Channel order stays unchanged. */
internal suspend fun writeReversedWave(source: File, dest: File, durationMs: Long): Boolean {
    require(durationMs in 1..MAX_REVERSE_MS)
    val extractor = MediaExtractor()
    var decoder: MediaCodec? = null
    try {
        extractor.setDataSource(source.absolutePath)
        val audio = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it)
            .getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return false
        extractor.selectTrack(audio)
        val track = extractor.getTrackFormat(audio)
        val codec = MediaCodec.createDecoderByType(requireNotNull(track.getString(MediaFormat.KEY_MIME)))
        decoder = codec
        codec.configure(track, null, null, 0); codec.start()
        val info = MediaCodec.BufferInfo()
        var ended = false
        var channels = 0
        var rate = 0
        var floating = false
        var samples = ShortArray(0)
        var written = 0
        var deadline = SystemClock.elapsedRealtime() + 10000
        while (true) {
            currentCoroutineContext().ensureActive()
            check(SystemClock.elapsedRealtime() < deadline) { "Audio decoder timed out." }
            if (!ended) {
                val slot = codec.dequeueInputBuffer(8000)
                if (slot >= 0) {
                    val size = extractor.readSampleData(requireNotNull(codec.getInputBuffer(slot)), 0)
                    if (size < 0) {
                        codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        ended = true
                    } else {
                        codec.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val slot = codec.dequeueOutputBuffer(info, 8000)
            if (slot == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                val format = codec.outputFormat
                val nextRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val nextChannels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                require(nextChannels in 1..2 && nextRate in 8000..192000) { "Reverse supports mono and stereo audio up to 192 kHz." }
                check(samples.isEmpty() || rate == nextRate && channels == nextChannels) { "Audio format changed inside this clip." }
                channels = nextChannels; rate = nextRate
                val encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    else AudioFormat.ENCODING_PCM_16BIT
                require(encoding == AudioFormat.ENCODING_PCM_FLOAT || encoding == AudioFormat.ENCODING_PCM_16BIT)
                floating = encoding == AudioFormat.ENCODING_PCM_FLOAT
                if (samples.isEmpty()) samples = ShortArray((durationMs * rate / 1000).toInt() * channels)
            } else if (slot >= 0) {
                deadline = SystemClock.elapsedRealtime() + 10000
                val pcm = codec.getOutputBuffer(slot)?.order(ByteOrder.nativeOrder())
                if (pcm != null && info.size > 0) {
                    check(channels > 0)
                    val bytes = if (floating) 4 else 2
                    val frameCount = samples.size / channels
                    val start = (info.presentationTimeUs * rate / 1000000.0).roundToLong()
                    for (n in 0 until info.size / (bytes * channels)) {
                        val frame = start + n
                        if (frame < 0 || frame >= frameCount) continue
                        val reversed = (frameCount - 1 - frame.toInt()) * channels
                        for (ch in 0 until channels) {
                            val at = info.offset + (n * channels + ch) * bytes
                            samples[reversed + ch] = if (floating) (pcm.getFloat(at).coerceIn(-1f,1f)*32767).roundToInt().toShort()
                                else pcm.getShort(at)
                        }
                        written++
                    }
                }
                codec.releaseOutputBuffer(slot, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
        }
        require(written > 0) { "No readable audio samples." }
        val dataBytes = samples.size * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(dataBytes+36).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate * channels * 2)
            .putShort((channels*2).toShort()).putShort(16).put("data".toByteArray()).putInt(dataBytes)
        dest.outputStream().buffered().use { stream ->
            stream.write(header.array())
            val chunk = ByteBuffer.allocate(16384).order(ByteOrder.LITTLE_ENDIAN)
            for (value in samples) {
                chunk.putShort(value)
                if (!chunk.hasRemaining()) { stream.write(chunk.array()); chunk.clear() }
            }
            stream.write(chunk.array(), 0, chunk.position())
        }
        return true
    } finally { decoder?.release(); extractor.release() }
}
