package com.nexora.editing

import java.io.Reader
import kotlin.math.floor
import kotlin.math.roundToInt

/** A red-fastest 3D .cube table. DOMAIN_MIN/MAX designate each input channel's working range. */
class CubeLut private constructor(
    private val size: Int,
    private val samples: FloatArray,
    minimum: FloatArray,
    maximum: FloatArray,
) {
    private val coordinates = Array(3) { c -> FloatArray(256) { input ->
        ((input / 255f - minimum[c]) / (maximum[c] - minimum[c])).coerceIn(0f,1f) * (size - 1)
    } }

    fun apply(pixels: IntArray, strength: Float, count: Int = pixels.size) {
        require(strength in 0f..1f && count in 0..pixels.size)
        if (strength == 0f) return
        val greenStride = size * 3
        val blueStride = size * greenStride
        for (i in 0 until count) {
            val argb = pixels[i]
            if (argb ushr 24 == 0) continue
            val r = argb ushr 16 and 255
            val g = argb ushr 8 and 255
            val b = argb and 255
            val x = coordinates[0][r]
            val y = coordinates[1][g]
            val z = coordinates[2][b]
            val ix = minOf(size-2, floor(x).toInt())
            val iy = minOf(size-2, floor(y).toInt())
            val iz = minOf(size-2, floor(z).toInt())
            val fx = x - ix
            val fy = y - iy
            val fz = z - iz
            val base = ix * 3 + iy * greenStride + iz * blueStride
            fun mapped(channel: Int, original: Int): Int {
                val a = base + channel
                val low = lerp(lerp(samples[a], samples[a+3], fx),
                    lerp(samples[a+greenStride], samples[a+greenStride+3], fx), fy)
                val hi = a + blueStride
                val high = lerp(lerp(samples[hi], samples[hi+3], fx),
                    lerp(samples[hi+greenStride], samples[hi+greenStride+3], fx), fy)
                val result = lerp(low, high, fz).coerceIn(0f,1f) * 255f
                return lerp(original.toFloat(), result, strength).roundToInt().coerceIn(0,255)
            }
            pixels[i] = (argb and -0x1000000) or (mapped(0,r) shl 16) or (mapped(1,g) shl 8) or mapped(2,b)
        }
    }

    companion object {
        private val whitespace = Regex("\\s+")
        private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

        fun parse(reader: Reader): CubeLut {
            var size = 0
            var samples = FloatArray(0)
            var cursor = 0
            var minimum = floatArrayOf(0f,0f,0f)
            var maximum = floatArrayOf(1f,1f,1f)
            var length = 0
            fun triplet(parts: List<String>): FloatArray {
                require(parts.size == 3) { "Expected three channel values in the LUT" }
                return FloatArray(3) { i ->
                    parts[i].toFloatOrNull()?.takeIf { it.isFinite() && it in -65504f..65504f }
                        ?: throw IllegalArgumentException("Invalid LUT channel value")
                }
            }
            reader.buffered().lineSequence().forEach { raw ->
                length += raw.length + 1
                require(length <= 8 * 1024 * 1024 && raw.length <= 4096) { "LUT exceeds the supported file size" }
                val line = raw.trimStart('\uFEFF').substringBefore('#').trim()
                if (line.isEmpty()) return@forEach
                val parts = line.split(whitespace)
                when(parts[0]) {
                    "TITLE" -> require(cursor==0) { "Invalid LUT header" }
                    "LUT_3D_SIZE" -> {
                        require(size==0 && parts.size==2) { "Invalid 3D LUT header" }
                        size = parts[1].toIntOrNull() ?: 0
                        require(size in 2..65) { "Choose a 3D LUT with 2–65 samples per channel" }
                        samples = FloatArray(size * size * size * 3)
                    }
                    "DOMAIN_MIN", "DOMAIN_MAX" -> {
                        require(cursor==0) { "LUT domain must precede samples" }
                        val domain = triplet(parts.drop(1))
                        if (parts[0]=="DOMAIN_MIN") minimum=domain else maximum=domain
                    }
                    "LUT_1D_SIZE" -> throw IllegalArgumentException("Choose a 3D .cube LUT")
                    else -> {
                        require(size>0 && cursor+3<=samples.size) { "Unexpected number of LUT samples" }
                        val values = triplet(parts)
                        for(value in values) samples[cursor++]=value
                    }
                }
            }
            require(size>0 && cursor==samples.size) { "The LUT is incomplete" }
            require((0..2).all { maximum[it]>minimum[it] }) { "Invalid LUT input domain" }
            return CubeLut(size,samples,minimum,maximum)
        }
    }
}
