@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.graphics.Matrix
import android.media.MediaCodecList
import androidx.media3.common.Effect
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.effect.*
import com.nexora.editing.CutTransition
import com.nexora.editing.Clip

internal data class VideoOutput(
    val height: Int? = null,
    val fpsLimit: Int? = null,
    val mime: String = MimeTypes.VIDEO_H264,
    val bitrate: Int? = null,
    val audioBitrate: Int? = null,
    val audioSampleRate: Int? = null,
) {
    fun effects(): List<Effect> = buildList {
        height?.let { add(Presentation.createForHeight(it)) }
        fpsLimit?.let { add(FrameDropEffect.createDefaultFrameDropEffect(it.toFloat())) }
    }
}

internal fun availableEncoders(): Map<String, String> {
    val encoders = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { it.isEncoder }
    return linkedMapOf("H.264" to MimeTypes.VIDEO_H264, "HEVC" to MimeTypes.VIDEO_H265,
        "AV1" to MimeTypes.VIDEO_AV1).filterValues { mime -> encoders.any { codec -> codec.supportedTypes.any { it.equals(mime, true) } } }
}

internal fun Clip.styledEffects(): List<Effect> = buildList {
    if(style.lut.isNotEmpty() && style.lutStrength>0) add(videoLutEffect(style.lut,style.lutStrength))
    addAll(style.effects.filter {it.enabled && it.amount>0f}.map {StudioShader(it)})
    when (style.look) {
        "Negative" -> add(RgbFilter.createInvertedFilter())
        "Soft focus" -> add(GaussianBlur(2.5f))
        "Warm" -> add(RgbAdjustment.Builder().setRedScale(1.15f).setBlueScale(.85f).build())
        "Cool" -> add(RgbAdjustment.Builder().setBlueScale(1.15f).setRedScale(.85f).build())
    }
    val edges = style.entrance.kind != CutTransition.NONE || style.exit.kind != CutTransition.NONE
    if (style.motion.isNotEmpty() || style.flipX || style.flipY || edges) {
        var firstUs: Long? = null
        fun sourceMs(timeUs: Long) = startMs + (timeUs - (firstUs ?: timeUs.also { firstUs = it })) / 1000
        fun edgePosition(timeMs: Long, entrance: Boolean): Float {
            val edge = if (entrance) style.entrance else style.exit
            return edge.progress(if (entrance) timelineOffset(timeMs) else lengthMs - timelineOffset(timeMs))
        }
        val matrix = Matrix()
        add(MatrixTransformation { time ->
            val source = sourceMs(time)
            val transform = style.at(source)
            var pan = 0f
            var zoom = 1f
            for (entrance in listOf(true, false)) {
                val kind = if (entrance) style.entrance.kind else style.exit.kind
                val t = edgePosition(source, entrance)
                val direction = if (entrance) 1f else -1f
                when (kind) {
                    CutTransition.SLIDE_LEFT -> pan += direction * t * 2
                    CutTransition.SLIDE_RIGHT -> pan -= direction * t * 2
                    CutTransition.ZOOM -> zoom += t * .65f
                    else -> Unit
                }
            }
            matrix.reset()
            matrix.setScale(transform.scale * zoom * (if (style.flipX) -1f else 1f), transform.scale * zoom * (if (style.flipY) -1f else 1f))
            matrix.postRotate(transform.angle)
            matrix.postTranslate(transform.x * 2 + pan, -transform.y * 2)
            matrix
        })
        if (style.motion.any { it.value.opacity != 1f } || style.entrance.kind == CutTransition.DIP_BLACK || style.exit.kind == CutTransition.DIP_BLACK) {
            val rgb = FloatArray(16).apply { this[15] = 1f }
            add(RgbMatrix { time, _ ->
                val source = sourceMs(time)
                var opacity = style.at(source).opacity
                if (style.entrance.kind == CutTransition.DIP_BLACK) opacity *= 1f - edgePosition(source, true)
                if (style.exit.kind == CutTransition.DIP_BLACK) opacity *= 1f - edgePosition(source, false)
                rgb[0] = opacity; rgb[5] = opacity; rgb[10] = opacity
                rgb
            })
        }
    }
}

internal fun Clip.audioEffects(): List<AudioProcessor> = buildList {
    if (style.speedPoints.isEmpty() && style.speed != 1f) add(SonicAudioProcessor().apply { setSpeed(style.speed) })
    if (style.gain != 1f) add(ChannelMixingAudioProcessor().apply {
        for (channels in 1..8) {
            val matrix = FloatArray(channels * channels)
            for (index in 0 until channels) matrix[index * channels + index] = style.gain
            putChannelMixingMatrix(ChannelMixingMatrix(channels, channels, matrix))
        }
    })
}
