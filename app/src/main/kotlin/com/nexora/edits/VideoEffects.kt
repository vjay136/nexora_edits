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
import com.nexora.editing.Clip

internal data class VideoOutput(
    val height: Int? = null,
    val fpsLimit: Int? = null,
    val mime: String = MimeTypes.VIDEO_H264,
    val bitrate: Int? = null,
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
    when (style.look) {
        "Negative" -> add(RgbFilter.createInvertedFilter())
        "Soft focus" -> add(GaussianBlur(2.5f))
        "Warm" -> add(RgbAdjustment.Builder().setRedScale(1.15f).setBlueScale(.85f).build())
        "Cool" -> add(RgbAdjustment.Builder().setBlueScale(1.15f).setRedScale(.85f).build())
    }
    if (style.motion.isNotEmpty() || style.flipX || style.flipY) {
        var firstUs: Long? = null
        fun state(timeUs: Long) = style.at(startMs + (timeUs - (firstUs ?: timeUs.also { firstUs = it })) / 1000)
        val matrix = Matrix()
        add(MatrixTransformation { time ->
            val transform = state(time)
            matrix.reset()
            matrix.setScale(transform.scale * if (style.flipX) -1 else 1, transform.scale * if (style.flipY) -1 else 1)
            matrix.postRotate(transform.angle)
            matrix.postTranslate(transform.x * 2, -transform.y * 2)
            matrix
        })
        if (style.motion.any { it.value.opacity != 1f }) {
            val rgb = FloatArray(16).apply { this[15] = 1f }
            add(RgbMatrix { time, _ ->
                val opacity = state(time).opacity
                rgb[0] = opacity; rgb[5] = opacity; rgb[10] = opacity
                rgb
            })
        }
    }
}

internal fun Clip.audioEffects(): List<AudioProcessor> = buildList {
    if (style.speed != 1f) add(SonicAudioProcessor().apply { setSpeed(style.speed) })
    if (style.gain != 1f) add(ChannelMixingAudioProcessor().apply {
        for (channels in 1..8) {
            val matrix = FloatArray(channels * channels)
            for (index in 0 until channels) matrix[index * channels + index] = style.gain
            putChannelMixingMatrix(ChannelMixingMatrix(channels, channels, matrix))
        }
    })
}
