package com.nexora.editing

import org.junit.Assert.*
import org.junit.Test

class PortraitTest {
    private fun argb(r:Int,g:Int,b:Int)=(177 shl 24) or (r shl 16) or (g shl 8) or b
    @Test fun redEyeRemovesExcessRedAndWhiteningAvoidsSkinAndLips() {
        val pupil=argb(230,25,45)
        assertEquals(argb(35,25,45),portraitPixel(pupil,pupil,BrushMode.RedEye,1f))
        val skin=argb(191,110,75)
        assertEquals(skin,portraitPixel(skin,skin,BrushMode.RedEye,1f))
        assertEquals(skin,portraitPixel(skin,skin,BrushMode.Whiten,1f))
        assertEquals(pupil,portraitPixel(pupil,pupil,BrushMode.Whiten,1f))
        val tooth=argb(185,175,140)
        val corrected=portraitPixel(tooth,tooth,BrushMode.Whiten,1f)
        assertEquals(177,corrected ushr 24)
        assertTrue((corrected and 255)>175)
        assertEquals(corrected and 255,corrected ushr 16 and 255)
    }
    @Test fun smoothingPreservesBoundariesAndEyeDetailProtectsBrightReflections() {
        val skin=argb(144,96,70)
        val result=portraitPixel(skin,argb(130,90,65),BrushMode.SmoothSkin,1f)
        assertTrue((result ushr 16 and 255) in 131..143)
        assertEquals(skin,portraitPixel(skin,argb(10,10,10),BrushMode.SmoothSkin,1f))
        val iris=argb(65,104,94)
        assertTrue((portraitPixel(iris,argb(58,84,80),BrushMode.EyeDetail,1f) ushr 8 and 255)>104)
        val glint=argb(242,242,237)
        assertEquals(glint,portraitPixel(glint,iris,BrushMode.EyeDetail,1f))
        for(mode in BrushMode.entries.filter {it.portrait}) {
            assertEquals(0,portraitPixel(0,skin,mode,1f))
            assertEquals(skin,portraitPixel(skin,0,mode,0f))
        }
    }
}
