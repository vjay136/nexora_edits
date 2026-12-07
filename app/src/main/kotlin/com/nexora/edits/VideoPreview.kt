@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.effect.PreviewingMultipleInputVideoGraph
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.transformer.CompositionPlayer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Samples PCM at the final playback sink, after decoding and timeline mixing. */
internal class PreviewMeter : TeeAudioProcessor.AudioBufferSink {
    @Volatile var rms = 0f
        private set
    @Volatile var peakRms = 0f
        private set
    private var format = C.ENCODING_INVALID

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        format = encoding
        rms = 0f
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (format != C.ENCODING_PCM_16BIT) return
        val pcm = buffer.duplicate().order(ByteOrder.nativeOrder())
        var sum = 0.0
        var count = 0
        var position = pcm.position()
        while (position + 2 <= pcm.limit()) {
            val amplitude = pcm.getShort(position) / 32768.0
            sum += amplitude * amplitude
            count++
            position += 16
        }
        if (count > 0) {
            rms = sqrt(sum / count).toFloat()
            peakRms = maxOf(peakRms, rms)
        }
    }
}

internal fun previewPlayer(context: Context, project: Project, meter: PreviewMeter): Player {
    val sink = DefaultAudioSink.Builder(context).setAudioProcessors(arrayOf(TeeAudioProcessor(meter))).build()
    // A single source can use its native track selector and audio-focus handling directly.
    val single = project.clips.singleOrNull()
    if (single != null && project.overlay == null && project.audioTracks.isEmpty()) {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink = sink
        }
        return ExoPlayer.Builder(context, renderers).build().apply {
            setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT)
            setAudioAttributes(AudioAttributes.DEFAULT, true)
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, single.mute).build()
            setVideoEffects(single.videoEffects())
            setMediaItem(single.mediaItem())
        }
    }
    return CompositionPlayer.Builder(context).setAudioSink(sink).apply {
        if (project.overlay != null) setPreviewingVideoGraphFactory(PreviewingMultipleInputVideoGraph.Factory())
    }.build().apply {
        if (project.clips.isNotEmpty()) setComposition(videoComposition(project.clips, project.audioTracks, project.overlay))
    }
}
