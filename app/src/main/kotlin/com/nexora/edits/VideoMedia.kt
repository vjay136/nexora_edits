@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.provider.OpenableColumns
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.common.Effect
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.OverlaySettings
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.effect.TextOverlay
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.effect.HslAdjustment
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import com.nexora.editing.Clip

internal fun readClip(context: Context, uri: Uri): Clip {
    val imageMime = timelineImageMime(context, uri)
    if (imageMime != null) return Clip(uri.toString(), 3000L, hasAudio = false, imageMime = imageMime)
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
            "Select a file with a supported video track"
        }
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        return Clip(uri.toString(), requireNotNull(duration) { "Unable to read clip length" },
            hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes")
    } finally {
        retriever.release()
    }
}

internal fun Clip.relinkSource(replacement:Clip):Clip {
    require(children.isEmpty()){"Open the nested sequence to change its source"}
    require((imageMime==null)==(replacement.imageMime==null)){"Choose the same type of media as the original clip"}
    require(imageMime!=null || replacement.durationMs>=endMs){"The replacement must cover the selected trim range"}
    return copy(source=replacement.source,durationMs=if(imageMime==null)replacement.durationMs else durationMs,
        imageMime=replacement.imageMime,hasAudio=replacement.hasAudio)
}

internal fun Clip.mediaItem(): MediaItem = MediaItem.Builder().setUri(Uri.parse(source)).apply {
    if (imageMime == null) setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(startMs).setEndPositionMs(endMs).build())
    else setMimeType(imageMime).setImageDurationMs(endMs - startMs)
}.build()

internal fun Clip.videoEffects(): List<Effect> = buildList {
    if (saturation != 1f) add(HslAdjustment.Builder().adjustSaturation((saturation - 1f) * 100f).build())
    if (brightness != 0f) add(Brightness(brightness))
    if (contrast != 0f) add(Contrast(contrast))
    if (rotation != 0) add(ScaleAndRotateTransformation.Builder().setRotationDegrees(rotation.toFloat()).build())
    if (style.frame != com.nexora.editing.ClipFrame()) add(VideoFrameTransform(style.frame))
    addAll(styledEffects())
    if (title.isNotBlank()) {
        val caption = SpannableString(title).apply {
            setSpan(ForegroundColorSpan(Color.WHITE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val animation = titleAnimation
        val intervalUs = introMs.coerceAtLeast(1) * 1000f
        val overlay = object : TextOverlay() {
            private fun progress(timeUs: Long) = (timeUs / intervalUs).coerceIn(0f, 1f)
            override fun getText(presentationTimeUs: Long): SpannableString {
                if (animation != "Typewriter") return caption
                val count = Character.codePointCount(caption, 0, caption.length)
                val visible = (progress(presentationTimeUs) * count).toInt()
                val end = Character.offsetByCodePoints(caption, 0, visible)
                return if (end == 0) SpannableString(" ") else SpannableString(caption.subSequence(0, end))
            }

            override fun getOverlaySettings(presentationTimeUs: Long): OverlaySettings {
                val fraction = progress(presentationTimeUs)
                return StaticOverlaySettings.Builder().apply {
                    if (animation == "Fade") setAlphaScale(fraction)
                    if (animation == "Slide") setBackgroundFrameAnchor(fraction - 1f, 0f)
                    if (animation == "Zoom") setScale(.5f + .5f * fraction, .5f + .5f * fraction)
                }.build()
            }
        }
        add(OverlayEffect(listOf(overlay)))
    }
    if(style.subtitles.isNotEmpty())add(captionEffect())
    if (style.speedPoints.isEmpty() && style.speed != 1f) add(androidx.media3.effect.SpeedChangeEffect(style.speed))
}

internal fun importAudio(context: Context, uri: Uri): AudioTrack {
    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") { "Select media with an audio track" }
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        val title = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: "Audio track"
        return AudioTrack(uri.toString(), title, requireNotNull(duration))
    } finally { retriever.release() }
}

internal fun videoComposition(clips: List<Clip>, audioTracks: List<AudioTrack> = emptyList(), overlays: List<VideoOverlay> = emptyList(), previewHeight: Int? = null, output: VideoOutput = VideoOutput(), stillFrameRate: Int = 30): Composition {
    require(clips.isNotEmpty()) { "Add a video clip first" }
    val solo = audioTracks.any { it.solo }
    val edits = clips.map { clip ->
        val effects = clip.remappedEffects(audioRemoved = clip.mute || solo || !clip.hasAudio)
        EditedMediaItem.Builder(clip.mediaItem()).apply {
            if (clip.imageMime != null) setFrameRate(stillFrameRate) else setDurationUs(clip.durationMs * 1000)
        }.setRemoveAudio(clip.mute || solo).setEffects(effects).build()
    }
    val sequences = mutableListOf(EditedMediaItemSequence(edits))
    val timelineMs = clips.sumOf { it.lengthMs }
    for (track in audioTracks) {
        val trackGain = if (track.muted || (solo && !track.solo)) 0f else track.volume
        if(track.offsetMs>=timelineMs)continue
        val end = minOf(track.endMs, track.startMs + timelineMs-track.offsetMs)
        val media = MediaItem.Builder().setUri(track.source).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(track.startMs).setEndPositionMs(end).build()
        ).build()
        val gain = ChannelMixingAudioProcessor().apply {
            for (channels in 1..8) {
                val outputs = if (channels==1 && track.pan!=0f) 2 else channels
                val matrix = FloatArray(channels * outputs)
                for (i in 0 until outputs) {
                    val balance = when(i) {0 -> 1f-track.pan.coerceAtLeast(0f); 1 -> 1f+track.pan.coerceAtMost(0f); else -> 1f}
                    matrix[minOf(i,channels-1)*outputs+i] = trackGain*balance
                }
                putChannelMixingMatrix(ChannelMixingMatrix(channels,outputs,matrix))
            }
        }
        val audio = EditedMediaItem.Builder(media).setDurationUs(track.durationMs * 1000).setRemoveVideo(true)
            .setEffects(Effects(buildList {
                add(gain)
                if(track.rack.pitchSemitones!=0f)add(androidx.media3.common.audio.SonicAudioProcessor().apply {
                    setPitch(Math.pow(2.0,track.rack.pitchSemitones/12.0).toFloat())
                })
                if(track.rack!=com.nexora.editing.AudioRack())add(RackProcessor(track.rack))
                if(track.fadeInMs>0 || track.fadeOutMs>0 || track.gainKeys.isNotEmpty()) add(TrackEnvelope(end-track.startMs,track.fadeInMs,track.fadeOutMs,track.startMs,track.gainKeys))
            }, emptyList())).build()
        val sequence=EditedMediaItemSequence.Builder()
        if(track.offsetMs>0)sequence.addGap(track.offsetMs*1000)
        sequences.add(sequence.addItem(audio).build())
    }
    // Only synthesize audio if this sequence starts silent and gains an audio stream later.
    val firstClip = clips.first()
    val needsLeadingSilence = (!firstClip.hasAudio || firstClip.mute) &&
        clips.drop(1).any { it.hasAudio && !it.mute }
    val resampler = output.audioSampleRate?.let { rate ->
        androidx.media3.common.audio.SonicAudioProcessor().apply { setOutputSampleRateHz(rate) }
    }
    val finalEffects = Effects(listOfNotNull(resampler), (if (previewHeight == null) output else output.copy(height = previewHeight)).effects())
    // The first input is drawn on top and supplies the composition clock.
    // The project stores the frontmost layer first, followed by its lower layers.
    val active = overlays.filter { it.visible && it.inMs < timelineMs }
    if (active.isEmpty()) return Composition.Builder(sequences).experimentalSetForceAudioTrack(needsLeadingSilence)
        .setEffects(finalEffects).build()
    val overlaySequences = active.map { overlay ->
        if (overlay.imageMime != null) {
            val image = MediaItem.Builder().setUri(overlay.source).setMimeType(overlay.imageMime)
                .setImageDurationMs(timelineMs).build()
            return@map EditedMediaItemSequence(listOf(EditedMediaItem.Builder(image).setFrameRate(30).build()))
        }
        val items = mutableListOf<EditedMediaItem>()
        var remaining = timelineMs
        require(1 + (timelineMs - 1) / overlay.durationMs <= 512) { "Use a longer overlay video for this timeline" }
        while (remaining > 0) {
            val length = minOf(remaining, overlay.durationMs)
            val clip = Clip(overlay.source, overlay.durationMs, endMs = length)
            items += EditedMediaItem.Builder(clip.mediaItem()).setDurationUs(overlay.durationMs * 1000).setRemoveAudio(true).build()
            remaining -= length
        }
        EditedMediaItemSequence(items)
    }
    sequences.addAll(0, overlaySequences)
    val settings = LayerCompositor(active)
    return Composition.Builder(sequences).setVideoCompositorSettings(settings)
        .experimentalSetForceAudioTrack(needsLeadingSilence).setEffects(finalEffects).build()
}

internal fun timelineEncoder(context: Context, clips: List<Clip>, output: VideoOutput = VideoOutput()): androidx.media3.transformer.Transformer.Builder {
    val durationUs = clips.sumOf { it.lengthMs } * 1000
    require(durationUs > 0)
    val muxer = androidx.media3.transformer.InAppMp4Muxer.Factory().setVideoDurationUs(durationUs)
    return androidx.media3.transformer.Transformer.Builder(context).setMuxerFactory(muxer)
        .apply {
            if (output.bitrate != null || output.audioBitrate != null) {
                val factory = androidx.media3.transformer.DefaultEncoderFactory.Builder(context)
                output.bitrate?.let { factory.setRequestedVideoEncoderSettings(
                    androidx.media3.transformer.VideoEncoderSettings.Builder().setBitrate(it).build()) }
                output.audioBitrate?.let { factory.setRequestedAudioEncoderSettings(
                    androidx.media3.transformer.AudioEncoderSettings.Builder().setBitrate(it).build()) }
                setEncoderFactory(factory.build())
            }
        }.setVideoMimeType(output.mime)
        .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
}
