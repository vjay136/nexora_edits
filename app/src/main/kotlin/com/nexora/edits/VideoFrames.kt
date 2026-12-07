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
            index == selected -> clip.sourceTime(position - offset) * 1000
            forward -> clip.startMs * 1000 - 1000
            else -> clip.endMs * 1000
        }
        val candidate = if (clip.imageMime != null) {
            val frame = if (forward) kotlin.math.ceil((anchor - clip.startMs * 1000 + 1000) * 30.0 / 1_000_000).toLong()
                else kotlin.math.floor((anchor - clip.startMs * 1000 - 1) * 30.0 / 1_000_000).toLong()
            val pts = clip.startMs * 1000 + frame * 1_000_000 / 30
            pts.takeIf { it >= clip.startMs * 1000 && it < clip.endMs * 1000 }
        } else {
            val extractor = MediaExtractor()
            try {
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
                    val represented = pts / 1000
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
        }
        if (candidate != null) return (offset + clip.timelineOffset(candidate / 1000)).coerceIn(0, total - 1)
        if (forward) { offset += clip.lengthMs; index++ } else { index--; if (index >= 0) offset -= clips[index].lengthMs }
    }
    return null
}


/** Resolves presentation times on a media worker and delivers the seek on the player looper. */
internal class FrameNavigator(private val player: androidx.media3.common.Player, private val meter: PreviewMeter) {
    private val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val handler = android.os.Handler(player.applicationLooper)
    private var generation = 0
    private var pending: java.util.concurrent.Future<*>? = null

    fun step(context: Context, clips: List<Clip>, forward: Boolean, onFailure: () -> Unit) {
        player.pause()
        val current = player.currentPosition
        val frameUs = meter.displayedFrameUs
        val origin = if (frameUs >= 0 && kotlin.math.abs(frameUs / 1000 - current) <= 250) frameUs / 1000 else current
        val token = ++generation
        meter.traceStep("requested origin=$origin forward=$forward")
        pending?.cancel(false)
        pending = executor.submit {
            try {
                val target = adjacentFrame(context, clips, origin, forward)
                meter.traceStep("resolved origin=$origin target=$target")
                handler.post {
                    if (token == generation && target != null) {
                        player.seekTo(target)
                        meter.traceStep("dispatched target=$target player=${player.currentPosition}")
                    }
                }
            } catch (error: Exception) {
                meter.traceStep("failed origin=$origin error=${error.javaClass.simpleName}: ${error.message}")
                handler.post { if (token == generation) onFailure() }
            }
        }
    }

    fun release() {
        generation++
        pending?.cancel(false)
        executor.shutdownNow()
        handler.removeCallbacksAndMessages(null)
    }
}
