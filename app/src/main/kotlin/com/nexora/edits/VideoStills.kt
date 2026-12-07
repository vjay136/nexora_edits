package com.nexora.edits

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import com.nexora.editing.*
import java.io.File

internal val timelineMediaTypes = arrayOf("video/*", "image/jpeg", "image/png", "image/webp")

internal fun timelineImageMime(context: Context, uri: Uri): String? {
    val type = context.contentResolver.getType(uri) ?: MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(uri.lastPathSegment?.substringAfterLast('.')?.lowercase())
    if (type?.startsWith("image/") != true) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    val mime = bounds.outMimeType
    require(bounds.outWidth > 0 && bounds.outHeight > 0 && mime in timelineMediaTypes) { "Choose a readable JPEG, PNG or WebP image." }
    return mime
}

internal fun freezeFrame(context: Context, clip: Clip, localMs: Long): Pair<File, Clip> {
    val time = clip.sourceTime(localMs).coerceIn(clip.startMs, clip.endMs - 1)
    val reader = MediaMetadataRetriever()
    val frame = try {
        reader.setDataSource(context, Uri.parse(clip.source))
        requireNotNull(reader.getFrameAtTime(time * 1000, MediaMetadataRetriever.OPTION_CLOSEST)) { "Cannot decode this frame." }
    } finally { reader.release() }
    val dir = File(context.filesDir, "timeline-stills").apply { mkdirs() }
    val target = File.createTempFile("freeze-", ".png", dir)
    try {
        target.outputStream().use { check(frame.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        val heldStyle = clip.style.copy(speed = 1f, speedPoints = emptyList(), motion = if (clip.style.motion.isEmpty()) emptyList()
            else listOf(MotionPoint(0, clip.style.at(time))), markers = emptyList(), entrance = TransitionEdge(), exit = TransitionEdge())
        return target to clip.copy(source = Uri.fromFile(target).toString(), durationMs = 2000, startMs = 0, endMs = 2000,
            hasAudio = false, mute = false, imageMime = "image/png", titleAnimation = "Still", style = heldStyle)
    } catch (e: Exception) { target.delete(); throw e } finally { frame.recycle() }
}

internal fun insertFreeze(clip: Clip, time: Long, still: Clip): List<Clip> {
    val source = clip.sourceTime(time)
    if (source <= clip.startMs) return listOf(still, clip)
    if (source >= clip.endMs) return listOf(clip, still)
    val (left, right) = clip.split(time)
    return listOf(left, still, right)
}
