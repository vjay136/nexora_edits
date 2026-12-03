@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.provider.OpenableColumns
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import androidx.media3.common.Effect
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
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
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        require(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes") {
            "Select a file with a supported video track"
        }
        val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        return Clip(uri.toString(), requireNotNull(duration) { "Unable to read clip length" })
    } finally {
        retriever.release()
    }
}

internal fun Clip.mediaItem(): MediaItem = MediaItem.Builder()
    .setUri(Uri.parse(source))
    .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder()
        .setStartPositionMs(startMs).setEndPositionMs(endMs).build())
    .build()

internal fun Clip.videoEffects(): List<Effect> = buildList {
    if (saturation != 1f) add(HslAdjustment.Builder().adjustSaturation((saturation - 1f) * 100f).build())
    if (rotation != 0) add(ScaleAndRotateTransformation.Builder().setRotationDegrees(rotation.toFloat()).build())
    if (title.isNotBlank()) {
        val caption = SpannableString(title).apply {
            setSpan(ForegroundColorSpan(Color.WHITE), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        add(OverlayEffect(listOf(TextOverlay.createStaticTextOverlay(caption))))
    }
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

internal fun videoComposition(clips: List<Clip>, audioTracks: List<AudioTrack> = emptyList()): Composition {
    require(clips.isNotEmpty()) { "Add a video clip first" }
    val edits = clips.map { clip ->
        val effects = Effects(emptyList(), clip.videoEffects())
        EditedMediaItem.Builder(clip.mediaItem()).setDurationUs(clip.durationMs * 1000)
            .setRemoveAudio(clip.mute).setEffects(effects).build()
    }
    val sequences = mutableListOf(EditedMediaItemSequence(edits))
    val timelineMs = clips.sumOf { it.lengthMs }
    for (track in audioTracks) {
        val end = minOf(track.durationMs, track.startMs + timelineMs)
        val media = MediaItem.Builder().setUri(track.source).setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder().setStartPositionMs(track.startMs).setEndPositionMs(end).build()
        ).build()
        val gain = ChannelMixingAudioProcessor().apply {
            for (channels in 1..8) {
                val matrix = FloatArray(channels * channels)
                for (i in 0 until channels) matrix[i * channels + i] = track.volume
                putChannelMixingMatrix(ChannelMixingMatrix(channels, channels, matrix))
            }
        }
        val audio = EditedMediaItem.Builder(media).setDurationUs(track.durationMs * 1000).setRemoveVideo(true)
            .setEffects(Effects(listOf(gain), emptyList())).build()
        sequences.add(EditedMediaItemSequence(listOf(audio)))
    }
    return Composition.Builder(sequences).build()
}