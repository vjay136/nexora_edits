package com.nexora.editing

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

data class WheelTint(val hue:Float=0f,val strength:Float=0f) {
    init {require(hue in 0f..360f && strength in 0f..1f)}
}

data class PrimaryGrade(val lift:Float=0f,val gamma:Float=1f,val gain:Float=1f,val offset:Float=0f,
    val low:WheelTint=WheelTint(),val mid:WheelTint=WheelTint(),val high:WheelTint=WheelTint()) {
    init {require(lift in -.5f..0.5f && gamma in .25f..4f && gain in 0f..4f && offset in -.5f..0.5f)}
}

/** Display-referred sRGB controls. Lift anchors white, gamma is a power, gain multiplies and offset adds. */
internal class PrimaryTransform(p:PrimaryGrade) {
    private val levels=IntArray(256) { i ->
        val value=i/255.0
        val lifted=(p.lift+(1-p.lift)*value).coerceIn(0.0,1.0)
        ((lifted.pow(1.0/p.gamma)*p.gain+p.offset)*255).roundToInt().coerceIn(0,255)
    }
    private val tones=Array(3){FloatArray(256)}
    init {
        for((zone,tint) in listOf(p.low,p.mid,p.high).withIndex()) {
            if(tint.strength==0f) continue
            val h=(tint.hue%360f)/60f
            val x=1f-abs(h%2f-1f)
            val rgb=when(h.toInt()) {
                0->floatArrayOf(1f,x,0f)
                1->floatArrayOf(x,1f,0f)
                2->floatArrayOf(0f,1f,x)
                3->floatArrayOf(0f,x,1f)
                4->floatArrayOf(x,0f,1f)
                else->floatArrayOf(1f,0f,x)
            }
            val luma=.2126f*rgb[0]+.7152f*rgb[1]+.0722f*rgb[2]
            for(i in 0..255) {
                val t=i/255f
                val weight=when(zone) {
                    0->(1f-2*t).coerceAtLeast(0f)
                    1->1f-abs(2*t-1)
                    else->(2*t-1f).coerceAtLeast(0f)
                }
                for(c in 0..2) tones[c][i]+=(rgb[c]-luma)*tint.strength*80f*weight
            }
        }
    }
    fun apply(rgb:Int):Int {
        val r=levels[rgb ushr 16 and 255]
        val g=levels[rgb ushr 8 and 255]
        val b=levels[rgb and 255]
        val y=(54*r+183*g+19*b+128) ushr 8
        return ((r+tones[0][y]).roundToInt().coerceIn(0,255) shl 16) or
            ((g+tones[1][y]).roundToInt().coerceIn(0,255) shl 8) or
            (b+tones[2][y]).roundToInt().coerceIn(0,255)
    }
}
