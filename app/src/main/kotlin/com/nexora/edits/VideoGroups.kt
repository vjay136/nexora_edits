@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.effect.StaticOverlaySettings
import androidx.media3.transformer.*
import com.nexora.editing.Clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal enum class OverlapMode(val label: String, val direction: Float, val wipe: Boolean = false) {
    DISSOLVE("Dissolve", 0f), PUSH_LEFT("Push left", 1f), PUSH_RIGHT("Push right", -1f),
    WIPE_LEFT("Wipe left", 1f, true), WIPE_RIGHT("Wipe right", -1f, true)
}

internal fun transitionProgress(timeUs: Long, duration: Long, smooth: Boolean): Float {
    val t = (timeUs / (duration * 1000f)).coerceIn(0f, 1f)
    return if (smooth) t * t * (3f - 2f * t) else t
}

internal fun dissolveComposition(outgoing: Clip, incoming: Clip, duration: Long,
    mode: OverlapMode = OverlapMode.DISSOLVE, smooth: Boolean = false): Composition {
    fun sequence(clip: Clip, fadeIn: Boolean): EditedMediaItemSequence {
        val effects = clip.remappedEffects(audioRemoved = clip.mute || !clip.hasAudio)
        val fade = TrackEnvelope(duration, if (fadeIn) duration else 0, if (fadeIn) 0 else duration)
        val video = if (fadeIn && mode.wipe) effects.videoEffects + WipeTextureShift(duration, mode.direction, smooth)
            else effects.videoEffects
        val item = EditedMediaItem.Builder(clip.mediaItem()).apply {
            if (clip.imageMime != null) setFrameRate(30) else setDurationUs(clip.durationMs * 1000)
        }.setRemoveAudio(clip.mute).setEffects(Effects(effects.audioProcessors + fade, video)).build()
        return EditedMediaItemSequence(listOf(item))
    }
    val compositor = object : VideoCompositorSettings {
        override fun getOutputSize(inputSizes: List<Size>) = inputSizes.last()
        override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
            val t = transitionProgress(presentationTimeUs, duration, smooth)
            val incoming = inputId == 0
            return StaticOverlaySettings.Builder().apply {
                if (mode == OverlapMode.DISSOLVE) setAlphaScale(if (incoming) t else 1f)
                else {
                    val shift = when {
                        incoming -> mode.direction * (1f - t)
                        mode.wipe -> 0f
                        else -> -mode.direction * t
                    }
                    setBackgroundFrameAnchor(shift, 0f)
                    setOverlayFrameAnchor(-shift, 0f)
                }
            }.build()
        }
    }
    return Composition.Builder(listOf(sequence(incoming, true), sequence(outgoing, false)))
        .setVideoCompositorSettings(compositor).build()
}

internal fun Clip.canNest() = children.all { it.children.isEmpty() }

internal suspend fun encodeVideoComposition(context: Context, composition: Composition, duration: Long, file: File,
    output: VideoOutput = VideoOutput()) {
    withContext(Dispatchers.Main.immediate) {
            suspendCancellableCoroutine<Unit> { cont ->
                val bounds = listOf(Clip(file.toString(), duration))
                val engine = timelineEncoder(context, bounds, output).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                }).build()
                cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { engine.cancel() } }
                engine.start(composition, file.absolutePath)
            }
        }
}

internal suspend fun renderGroup(context: Context, children: List<Clip>, dissolveMs: Long? = null, mode: OverlapMode = OverlapMode.DISSOLVE, smooth: Boolean = false): Clip {
    require(children.size in 2..30 && children.all { it.canNest() }) { "The maximum nesting depth is two." }
    val composition = if (dissolveMs != null) dissolveComposition(children.first(), children.last(), dissolveMs, mode, smooth)
        else videoComposition(children)
    val duration = dissolveMs ?: children.sumOf { it.lengthMs }
    val directory = File(context.filesDir, "rendered-sequences").apply { mkdirs() }
    val file = File(directory, "${UUID.randomUUID()}.mp4")
    try {
        encodeVideoComposition(context, composition, duration, file)
        return withContext(Dispatchers.IO) {
            val actual = readClip(context, Uri.fromFile(file))
            actual.copy(durationMs = duration, endMs = duration, children = children,
                groupType = if (dissolveMs == null) "Sequence" else mode.label)
        }
    } catch (e: Exception) { file.delete(); throw e }
}

internal suspend fun makeDissolve(context: Context, left: Clip, right: Clip, duration: Long, mode: OverlapMode = OverlapMode.DISSOLVE, smooth: Boolean = false): List<Clip> {
    require(duration in 1 until minOf(left.lengthMs, right.lengthMs))
    val (head, tail) = left.split(left.lengthMs - duration)
    val (start, end) = right.split(duration)
    val outgoing = tail.copy(style = tail.style.copy(exit = com.nexora.editing.TransitionEdge()))
    val incoming = start.copy(style = start.style.copy(entrance = com.nexora.editing.TransitionEdge()))
    val bridge = renderGroup(context, listOf(outgoing, incoming), duration, mode, smooth)
    return listOf(head, bridge, end)
}
