@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.io.File
import java.security.MessageDigest
import java.util.UUID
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
    @Volatile var status: String? = null
    @Volatile var displayedFrameUs: Long = -1
        private set

    @Volatile var lastStep = "not requested"
        private set
    fun traceStep(message: String) {
        lastStep = message
        android.util.Log.d("NexoraTransport", message)
    }

    @Volatile private var expectedStartUs = 0L

    @Volatile var droppedFrames = 0
        private set

    fun observeFrames(player: ExoPlayer, sourceStartMs: Long) {
        player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onDroppedVideoFrames(eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                this@PreviewMeter.droppedFrames += droppedFrames
            }
        })
        player.addListener(object : Player.Listener {
            override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
                expectedStartUs = newPosition.positionMs.coerceAtLeast(0) * 1000
            }
        })
        var streamOffset: Long? = null
        player.setVideoFrameMetadataListener { pts, _, _, _ ->
            // Some Media3 renderers report buffer PTS in their internal renderer clock;
            // others use source PTS. Relate the first frame to the item's playback position.
            val offset = streamOffset ?: run {
                val expected = expectedStartUs
                val candidate = listOf(0L, sourceStartMs * 1000).minBy { kotlin.math.abs(pts - it - expected) }
                if (kotlin.math.abs(pts - candidate - expected) <= 250_000L) candidate else pts - expected
            }.also { streamOffset = it }
            displayedFrameUs = (pts - offset).coerceAtLeast(0)
        }
    }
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
    val single = project.clips.singleOrNull()
    val renderPreview = project.audioTracks.any {it.rack!=com.nexora.editing.AudioRack() || it.gainKeys.isNotEmpty() || it.offsetMs>0 || it.fadeInMs>0 || it.fadeOutMs>0} || project.overlays.any { it.visible } || project.clips.any {
        it.imageMime != null || it.style.entrance.kind != com.nexora.editing.CutTransition.NONE || it.style.exit.kind != com.nexora.editing.CutTransition.NONE ||
            it.style.motion.isNotEmpty() || it.style.speedPoints.isNotEmpty() || it.style.speed != 1f || it.style.gain != 1f
    }
    if ((single != null && project.audioTracks.isEmpty()) || renderPreview) {
        val renderers = object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink = sink
        }
        val exo = ExoPlayer.Builder(context, renderers).build().apply {
            setSeekParameters(androidx.media3.exoplayer.SeekParameters.EXACT)
            setAudioAttributes(AudioAttributes.DEFAULT, true)
        }
        meter.observeFrames(exo, if (!renderPreview) single?.startMs ?: 0L else 0L)
        if (renderPreview && project.clips.isNotEmpty()) return OverlayPreview(context, project, exo, meter)
        if (single != null) {
            exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, single.mute).build()
            val effects = single.videoEffects()
            if (effects.isNotEmpty()) exo.setVideoEffects(effects)
            exo.setMediaItem(single.mediaItem())
        }
        return exo
    }
    return CompositionPlayer.Builder(context).setAudioSink(sink).build().apply {
        if (project.clips.isNotEmpty()) setComposition(videoComposition(project.clips, project.audioTracks, project.overlays))
    }
}

/** Multiple simultaneous video decoders can stall CompositionPlayer on low-end hardware.
 * Render this layout once, then use one decoder for the composite and its original mix. */
private class OverlayPreview(
    private val context: Context,
    private val project: Project,
    private val exo: ExoPlayer,
    private val meter: PreviewMeter,
) : ForwardingPlayer(exo) {
    private val previewSize=previewBudget(context).videoHeight
    private val directory = File(context.cacheDir, "overlay-previews").apply { mkdirs() }
    private val output: File
    private val working = File(directory, UUID.randomUUID().toString() + ".pending")
    private var encoder: Transformer? = null
    private var pendingSeek = 0L

    init {
        val identity = listOf("preview-v3", previewSize, project.id, project.clips, project.audioTracks, project.overlays).toString()
        val digest = MessageDigest.getInstance("SHA-256").digest(identity.encodeToByteArray())
        val name = digest.joinToString("") { "%02x".format(it) }
        output = File(directory, name + ".mp4")
    }

    override fun seekTo(positionMs: Long) {
        pendingSeek = positionMs
        if (exo.mediaItemCount != 0) exo.seekTo(positionMs)
    }

    override fun prepare() {
        if (exo.mediaItemCount > 0) { exo.prepare(); return }
        if (encoder != null) return
        if (output.isFile && output.length() > 0) { openPreview(); return }
        meter.status = "Preparing edited preview…"
        try {
            val composition = videoComposition(project.clips, project.audioTracks, project.overlays, previewHeight = previewSize)
            encoder = timelineEncoder(context, project.clips).addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    encoder = null
                    if (working.renameTo(output) || output.isFile) {
                        working.delete()
                        openPreview()
                    } else {
                        working.delete()
                        meter.status = "Could not save the overlay preview."
                    }
                }
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                    encoder = null
                    working.delete()
                    meter.status = "Edited preview failed: " + (exportException.message ?: "Unsupported media")
                }
            }).build()
            requireNotNull(encoder).start(composition, working.absolutePath)
        } catch (exception: Exception) {
            encoder?.cancel()
            encoder = null
            working.delete()
            meter.status = exception.message ?: "Edited preview failed"
        }
    }

    private fun openPreview() {
        meter.status = null
        output.setLastModified(System.currentTimeMillis())
        exo.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(output)), pendingSeek)
        exo.prepare()
        val entries = directory.listFiles().orEmpty().filter { it.extension == "mp4" }.sortedBy { it.lastModified() }
        var bytes = entries.sumOf { it.length() }
        for (entry in entries) {
            if (bytes <= 128L * 1024 * 1024) break
            val length = entry.length()
            if (entry != output && entry.delete()) bytes -= length
        }
    }

    override fun release() {
        encoder?.cancel()
        working.delete()
        exo.release()
    }
}
