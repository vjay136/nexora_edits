@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import androidx.media3.common.C
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.SpeedChangeEffect
import androidx.media3.transformer.Effects
import com.nexora.editing.Clip

internal fun Clip.remappedEffects(audioRemoved: Boolean): Effects {
    val audio = audioEffects()
    val video = videoEffects()
    if (style.speedPoints.isEmpty()) return Effects(audio, video)
    val provider = object : SpeedProvider {
        override fun getSpeed(timeUs: Long): Float = clock.spans[clock.indexAt(startMs + timeUs / 1000)].rate
        override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
            val i = clock.indexAt(startMs + timeUs / 1000)
            val next = clock.spans.getOrNull(i + 1) ?: return C.TIME_UNSET
            return (next.startMs - startMs) * 1000
        }
    }
    if (audioRemoved) return Effects(audio, video + SpeedChangeEffect(provider))
    val pair = Effects.createExperimentalSpeedChangingEffect(provider)
    return Effects(audio + pair.first, video + pair.second)
}
