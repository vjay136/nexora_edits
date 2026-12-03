@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.content.Context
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

internal fun Clip.videoEffects() = if (saturation == 1f) emptyList() else
    listOf(HslAdjustment.Builder().adjustSaturation((saturation - 1f) * 100f).build())

internal fun videoComposition(clips: List<Clip>): Composition {
    require(clips.isNotEmpty()) { "Add a video clip first" }
    val edits = clips.map { clip ->
        val effects = Effects(emptyList(), clip.videoEffects())
        EditedMediaItem.Builder(clip.mediaItem()).setRemoveAudio(clip.mute).setEffects(effects).build()
    }
    return Composition.Builder(EditedMediaItemSequence(edits)).build()
}
