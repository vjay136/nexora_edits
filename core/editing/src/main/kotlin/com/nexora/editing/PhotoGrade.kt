package com.nexora.editing

import kotlin.math.pow
import kotlin.math.roundToInt

/** Three adjustable control points with fixed black and white endpoints. */
data class ToneCurve(val low: Int = 64, val mid: Int = 128, val high: Int = 192) {
    init { require(listOf(low, mid, high).all { it in 0..255 }) }

    fun map(input: Int): Int {
        val x = input.coerceIn(0, 255)
        return when {
            x <= 64 -> low * x / 64f
            x <= 128 -> low + (mid - low) * (x - 64) / 64f
            x <= 192 -> mid + (high - mid) * (x - 128) / 64f
            else -> high + (255 - high) * (x - 192) / 63f
        }.roundToInt()
    }
}

data class PhotoGrade(
    val exposure: Float = 0f,
    val tint: Float = 0f,
    val vibrance: Float = 0f,
    val shadows: Float = 0f,
    val highlights: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val master: ToneCurve = ToneCurve(),
    val red: ToneCurve = ToneCurve(),
    val green: ToneCurve = ToneCurve(),
    val blue: ToneCurve = ToneCurve(),
    val bands: List<ColorBand> = List(6) { ColorBand() },
    val primaries: PrimaryGrade = PrimaryGrade(),
) {
    init {
        require(exposure in -3f..3f)
        require(bands.size == 6)
        require(listOf(tint, vibrance, shadows, highlights, whites, blacks).all { it in -1f..1f })
    }
}

/** Compiled per render and reused across all strips, preview and export. Pixels are straight-alpha sRGB. */
class PhotoGradeTransform(private val settings: PhotoGrade) {
    private val exposure = IntArray(256) { channel ->
        val value = channel / 255.0
        val linear = if (value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        val exposed = (linear * 2.0.pow(settings.exposure.toDouble())).coerceIn(0.0, 1.0)
        val encoded = if (exposed <= 0.0031308) 12.92 * exposed else 1.055 * exposed.pow(1.0 / 2.4) - 0.055
        (255 * encoded).roundToInt()
    }
    private val shifts = FloatArray(256) { level ->
        val luma = level / 255f
        val dark = 1f - luma
        96f * (settings.shadows * 4f * luma * dark * dark * dark +
            settings.highlights * 4f * dark * luma * luma * luma) +
            50f * (settings.blacks * dark * dark * dark + settings.whites * luma * luma * luma)
    }
    private val red = channelTable(settings.red)
    private val green = channelTable(settings.green)
    private val blue = channelTable(settings.blue)
    private val hasColorMix = settings.bands.any { it != ColorBand() }
    private val primaries=settings.primaries.takeUnless {it==PrimaryGrade()}?.let(::PrimaryTransform)
    private fun channelTable(curve: ToneCurve) = IntArray(256) { curve.map(settings.master.map(it)) }

    fun apply(pixels: IntArray, count: Int = pixels.size) {
        require(count in 0..pixels.size)
        for (index in 0 until count) {
            val pixel = pixels[index]
            val alpha = pixel ushr 24
            if (alpha == 0) continue
            val r = exposure[pixel ushr 16 and 255]
            val g = exposure[pixel ushr 8 and 255]
            val b = exposure[pixel and 255]
            val luma = (54 * r + 183 * g + 19 * b + 128) ushr 8
            val shift = shifts[luma]
            val chroma = (maxOf(r,g,b) - minOf(r,g,b)) / 255f
            val vibrance = settings.vibrance * (1f - chroma)
            val tint = settings.tint * 30f
            val rr = red[(r + shift + (r - luma) * vibrance + tint).roundToInt().coerceIn(0,255)]
            val gg = green[(g + shift + (g - luma) * vibrance - tint).roundToInt().coerceIn(0,255)]
            val bb = blue[(b + shift + (b - luma) * vibrance + tint).roundToInt().coerceIn(0,255)]
            val rgb = if (hasColorMix) mixColor(rr,gg,bb,settings.bands) else (rr shl 16) or (gg shl 8) or bb
            pixels[index] = (alpha shl 24) or (primaries?.apply(rgb) ?: rgb)
        }
    }
}
