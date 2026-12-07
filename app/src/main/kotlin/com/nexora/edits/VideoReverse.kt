@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.nexora.editing.Clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.roundToInt

internal const val MAX_REVERSE_MS = 8000L
private const val MAX_EDGE = 720
private const val MAX_REVERSE_BYTES = 64L * 1024 * 1024

internal suspend fun reverseClip(context: Context, clip: Clip): Clip = withContext(Dispatchers.IO) {
    val duration = clip.lengthMs
    require(duration in 40..MAX_REVERSE_MS) { "Trim the selected clip to between 40 ms and 8 seconds to reverse it." }
    require(clip.canNest()) { "Restore a child sequence before reversing this clip." }
    val work = File(context.cacheDir, "reverse-${UUID.randomUUID()}").apply { check(mkdirs()) }
    val folder = File(context.filesDir, "rendered-sequences").apply { mkdirs() }
    val output = File(folder, "${UUID.randomUUID()}.mp4")
    try {
        check(work.usableSpace > MAX_REVERSE_BYTES + 16L * 1024 * 1024) { "Reverse needs 80 MB of temporary free space." }
        val forward = File(work, "edited.mp4")
        // Bake the selected clip's trims, motion, effects and tempo before reversing their timeline.
        val profile = VideoOutput(bitrate = 4_000_000)
        encodeVideoComposition(context, videoComposition(listOf(clip)), duration, forward, profile)
        val frames = mutableListOf<Clip>()
        var temporaryBytes = forward.length()
        val reader = MediaMetadataRetriever()
        try {
            reader.setDataSource(forward.absolutePath)
            val w = requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)).toInt()
            val h = requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)).toInt()
            val rot = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val width = if (rot % 180 == 0) w else h
            val height = if (rot % 180 == 0) h else w
            val scale = minOf(1.0, MAX_EDGE.toDouble() / maxOf(width,height))
            val rw = ((width * scale / 2).roundToInt() * 2).coerceAtLeast(2)
            val rh = ((height * scale / 2).roundToInt() * 2).coerceAtLeast(2)
            val count = ceil(duration * 24 / 1000.0).toInt()
            for (i in 0 until count) {
                currentCoroutineContext().ensureActive()
                val start = duration * i / count
                val end = duration * (i+1) / count
                val sourceUs = (duration - (start + end) / 2).coerceIn(0, duration - 1) * 1000
                val bitmap = requireNotNull(reader.getScaledFrameAtTime(sourceUs, MediaMetadataRetriever.OPTION_CLOSEST, rw, rh)) {
                    "A frame could not be decoded for reverse."
                }
                val image = File(work, "frame-$i.jpg")
                try { image.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) } } finally { bitmap.recycle() }
                temporaryBytes += image.length()
                check(temporaryBytes <= MAX_REVERSE_BYTES) { "Reverse exceeded the temporary frame budget." }
                frames += Clip(Uri.fromFile(image).toString(), end-start, hasAudio=false, imageMime="image/jpeg")
            }
        } finally { reader.release() }
        val wave = File(work, "reverse.wav")
        val tracks = if (writeReversedWave(forward, wave, duration))
            listOf(AudioTrack(Uri.fromFile(wave).toString(), "Reversed source", duration)) else emptyList()
        // Supply the sampled cadence on the still inputs. A frame-drop shader would retain
        // a previous image texture across the per-frame asset-loader transitions.
        val composition = videoComposition(frames, tracks, stillFrameRate = 24)
        encodeVideoComposition(context, composition, duration, output, profile)
        val result = readClip(context, Uri.fromFile(output))
        result.copy(durationMs = duration, endMs = duration, children = listOf(clip), groupType = "Reverse")
    } catch (e: Exception) { output.delete(); throw e } finally { work.deleteRecursively() }
}
