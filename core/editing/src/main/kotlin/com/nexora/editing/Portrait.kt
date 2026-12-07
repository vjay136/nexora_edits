package com.nexora.editing

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** Adjusts straight-alpha sRGB samples. Spatial brushes receive the same-location low-pass sample. */
fun portraitPixel(pixel:Int,soft:Int,mode:BrushMode,strength:Float):Int {
    val alpha=pixel ushr 24
    if(alpha==0 || strength<=0f) return pixel
    val r=pixel ushr 16 and 255
    val g=pixel ushr 8 and 255
    val b=pixel and 255
    var dr=0f
    var dg=0f
    var db=0f
    val sr=soft ushr 16 and 255
    val sg=soft ushr 8 and 255
    val sb=soft and 255
    when(mode) {
        BrushMode.RedEye -> {
            val other=max(g,b)
            // Reject ordinary warm skin tones and bright neutral catchlights.
            if(r<70 || r<other*1.8f+10f || (g>55 && g>b*1.3f)) return pixel
            dr=(g+b)*.5f-r
        }
        BrushMode.Whiten -> {
            // Bright neutral-to-yellow enamel. Excludes lips, skin, deep shadows and colored surroundings.
            if(g<90 || r<g-8 || r-g>30 || b>g+8 || g-b !in -8..64 || r-b>70) return pixel
            val neutral=(r*.2126f+g*.7152f+b*.0722f)
            val target=neutral+(255-neutral)*.30f
            dr=target-r
            dg=target-g
            db=target-b
        }
        BrushMode.SmoothSkin -> {
            if(r<30 || r<=g || g<=b || r-b !in 9..140 || r-g>80) return pixel
            val contrast=max(abs(sr-r),max(abs(sg-g),abs(sb-b)))
            val edge=(1f-contrast/40f).coerceIn(0f,1f)
            dr=(sr-r)*edge
            dg=(sg-g)*edge
            db=(sb-b)*edge
        }
        BrushMode.EyeDetail -> {
            val luma=.2126f*r+.7152f*g+.0722f*b
            val chroma=maxOf(r,g,b)-minOf(r,g,b)
            // Preserve black pupils, neutral sclera, bright reflections and high-saturation makeup.
            if(luma !in 20f..175f || chroma>140 || (chroma<8 && luma>125)) return pixel
            dr=((r-sr)*.9f+(r-luma)*.10f).coerceIn(-36f,36f)
            dg=((g-sg)*.9f+(g-luma)*.10f).coerceIn(-36f,36f)
            db=((b-sb)*.9f+(b-luma)*.10f).coerceIn(-36f,36f)
        }
        else -> return pixel
    }
    val amount=strength.coerceAtMost(1f)
    fun channel(c:Int,d:Float)=(c+d*amount).roundToInt().coerceIn(0,255)
    return (alpha shl 24) or (channel(r,dr) shl 16) or (channel(g,dg) shl 8) or channel(b,db)
}
