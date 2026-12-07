package com.nexora.editing

import org.junit.Assert.*
import org.junit.Test

class PhotoRasterTest {
    private fun render(w:Int,h:Int,pixels:IntArray,r:PhotoRaster):IntArray {
        val result=pixels.copyOf()
        applyPhotoRaster(w,h,r,{y,row-> result.copyInto(row,0,y*w,(y+1)*w)},
            {y,row-> row.copyInto(result,y*w)})
        return result
    }
    private fun gray(v:Int)=(255 shl 24) or (v shl 16) or (v shl 8) or v

    @Test fun denoiseSmoothsLowContrastNoiseAndProtectsHardEdges() {
        val input=IntArray(25){if(it%5>2) gray(240) else gray(70)}
        input[12]=gray(90)
        val out=render(5,5,input,PhotoRaster(denoise=1f))
        assertTrue((out[12] and 255) in 70..85)
        assertEquals(gray(240),out[13])
    }
    @Test fun sharpeningIncreasesLocalContrastAndFlatRegionsStayFlat() {
        val pixels=IntArray(25){gray(80)}
        pixels[12]=gray(110)
        val out=render(5,5,pixels,PhotoRaster(sharpen=.8f))
        assertTrue((out[12] and 255)>110)
        assertEquals(gray(80),out[0])
    }
    @Test fun keySupportsTransparencyFeatheringAndBackgroundReplacement() {
        val pixels=intArrayOf(0xff00ff00.toInt(),0xff50c850.toInt(),0x80ff0000.toInt(),0xff0000ff.toInt())
        val key=PhotoRaster(key="Green",tolerance=.2f,feather=.4f)
        val transparent=render(4,1,pixels,key)
        assertEquals(0,transparent[0])
        assertTrue(transparent[1] ushr 24 in 125..130)
        assertEquals(pixels[2],transparent[2])
        assertEquals(-1,render(4,1,pixels,key.copy(background="White"))[0])
        assertEquals(0,render(4,1,pixels,key.copy(key="Blue"))[3])
    }
    @Test fun tonalEffectsActIndependentlyAndNeutralPassIsLossless() {
        val input=intArrayOf(gray(110),gray(200))
        assertArrayEquals(input,render(2,1,input,PhotoRaster()))
        val sepia=render(2,1,input,PhotoRaster(sepia=1f))[0]
        assertTrue(((sepia ushr 16) and 255)>(sepia and 255))
        assertArrayEquals(intArrayOf(gray(0),gray(255)),render(2,1,input,PhotoRaster(posterize=1f)))
    }

    @Test fun grainIsRepeatableAndFadeRaisesBlackWhileCompressingWhite() {
        val input=IntArray(64){gray(125)}
        val style=PhotoRaster(grain=.8f)
        val first=render(8,8,input,style)
        assertArrayEquals(first,render(8,8,input,style))
        assertTrue(first.toSet().size>8)
        val faded=render(2,1,intArrayOf(gray(0),gray(255)),PhotoRaster(fade=1f))
        assertEquals(gray(52),faded[0])
        assertTrue((faded[1] and 255) in 190..205)
    }
}
