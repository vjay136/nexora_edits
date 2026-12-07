package com.nexora.editing

import kotlin.math.abs
import kotlin.math.roundToInt

data class ColorBand(val hue: Float = 0f, val saturation: Float = 0f, val lightness: Float = 0f) {
    init { require(hue in -60f..60f && saturation in -1f..1f && lightness in -1f..1f) }
}

/** Blend adjacent hue-band settings so neighboring colors cross control boundaries smoothly. */
internal fun mixColor(r: Int, g: Int, b: Int, bands: List<ColorBand>): Int {
    val maximum = maxOf(r,g,b)
    val minimum = minOf(r,g,b)
    val delta = (maximum - minimum).toFloat()
    if (delta == 0f) return (r shl 16) or (g shl 8) or b
    val sector = when(maximum) {
        r -> (g - b) / delta
        g -> 2f + (b - r) / delta
        else -> 4f + (r - g) / delta
    }
    val hue = (sector + 6f) % 6f
    val left = hue.toInt()
    val blend = hue - left
    val a = bands[left]
    val z = bands[(left + 1) % 6]
    val lightness = (maximum + minimum) / 510f
    val baseSaturation = delta / (255f * (1f - abs(2f * lightness - 1f)))
    val hueShift = a.hue + (z.hue - a.hue) * blend
    val saturationShift = a.saturation + (z.saturation - a.saturation) * blend
    val lightnessShift = a.lightness + (z.lightness - a.lightness) * blend
    val newHue = (hue + hueShift / 60f + 6f) % 6f
    val saturation = (baseSaturation * (1f + saturationShift)).coerceIn(0f,1f)
    val light = (lightness + lightnessShift * minOf(lightness,1f-lightness)).coerceIn(0f,1f)
    val amplitude = saturation * minOf(light, 1f-light)
    fun channel(offset: Float): Int {
        val k = (offset + 2f * newHue) % 12f
        return ((light - amplitude * maxOf(-1f,minOf(k-3f,9f-k,1f))) * 255f).roundToInt().coerceIn(0,255)
    }
    return (channel(0f) shl 16) or (channel(8f) shl 8) or channel(4f)
}
