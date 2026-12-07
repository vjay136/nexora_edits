package com.nexora.edits

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import com.nexora.editing.Clip

/** Finds the closest distinct source presentation timestamp, including across edit boundaries. */
internal fun adjacentFrame(context: Context, clips: List<Clip>, positionMs: Long, forward: Boolean): Long? {
    val total = clips.sumOf { it.lengthMs }
    if (total == 0L || (positionMs <= 0L && !forward) || (positionMs >= total && forward)) return null
    val position = positionMs.coerceIn(0L, total)
    var offset = 0L
    var selected = clips.lastIndex
    for ((index, clip) in clips.withIndex()) {
        if (position < offset + clip.lengthMs || index == clips.lastIndex) { selected = index; break }
        offset += clip.lengthMs
    }
    var index = selected
    while (index in clips.indices) {
        val clip = clips[index]
        val anchor = when {
            index == selected -> (clip.startMs + position - offset) * 1000
            forward -> clip.startMs * 1000 - 1000
            else -> clip.endMs * 1000
        }
        val extractor = MediaExtractor()
        val candidate = try {
            extractor.setDataSource(context, Uri.parse(clip.source), null)
            val video = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return null
            extractor.selectTrack(video)
            // Seek before the cursor so a preceding frame is available at keyframe boundaries.
            extractor.seekTo((anchor - 1000).coerceAtLeast(0), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var best: Long? = null
            var afterTarget = 0
            var scanned = 0
            while (extractor.sampleTime >= 0 && scanned++ < 8192) {
                val pts = extractor.sampleTime
                // Android seeks at millisecond resolution. Do not choose the current frame again.
                val represented = (pts + 500) / 1000
                if (pts >= clip.startMs * 1000 && pts < clip.endMs * 1000) {
                    if (forward && represented > anchor / 1000 && (best == null || pts < best)) best = pts
                    if (!forward && represented < anchor / 1000 && (best == null || pts > best)) best = pts
                }
                // Video samples may arrive out of presentation order in streams with B-frames.
                if (pts > anchor || pts >= clip.endMs * 1000) afterTarget++ else afterTarget = 0
                if (afterTarget >= 32 || !extractor.advance()) break
            }
            best
        } finally { extractor.release() }
        if (candidate != null) return (offset + (candidate + 500) / 1000 - clip.startMs).coerceIn(0, total - 1)
        if (forward) { offset += clip.lengthMs; index++ } else { index--; if (index >= 0) offset -= clips[index].lengthMs }
    }
    return null
}
