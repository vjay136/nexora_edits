package com.nexora.editing

import org.junit.Assert.*
import org.junit.Test

class PhotoGradeTest {
    private fun apply(settings: PhotoGrade, pixel: Long): Int {
        val data = intArrayOf(pixel.toInt())
        PhotoGradeTransform(settings).apply(data)
        return data[0]
    }
    @Test fun neutralIsExactAcrossGrayRampAndAlpha() {
        for (n in 0..255) {
            val pixel = 0x71000000L or (n * 0x010101L)
            assertEquals(pixel.toInt(),apply(PhotoGrade(),pixel))
        }
    }
    @Test fun exposureIsLinearLightAndOneStopApproximatelyDoublesRadiance() {
        val pixel = apply(PhotoGrade(exposure=1f),0x80404040L)
        assertEquals(128,pixel ushr 24)
        assertEquals(90,pixel and 255)
        assertEquals(255,apply(PhotoGrade(exposure=3f),0xffeeeeeeL) and 255)
    }
    @Test fun shadowAndHighlightControlsHaveDifferentTonalWeights() {
        val shadows = PhotoGrade(shadows=1f)
        val highlights = PhotoGrade(highlights=1f)
        assertTrue((apply(shadows,0xff404040L) and 255)-64 > (apply(shadows,0xffc0c0c0L) and 255)-192)
        assertTrue((apply(highlights,0xff404040L) and 255)-64 < (apply(highlights,0xffc0c0c0L) and 255)-192)
        assertTrue((apply(PhotoGrade(blacks=1f),0xff000000L) and 255)>0)
        assertTrue((apply(PhotoGrade(whites=-1f),0xffffffffL) and 255)<255)
    }
    @Test fun masterAndRgbCurvesUseTheSavedKnots() {
        val curve=ToneCurve(32,80,180)
        assertEquals(56,curve.map(96))
        val grade=PhotoGrade(master=ToneCurve(mid=64),red=curve)
        assertEquals(0xff204040L.toInt(),apply(grade,0xff808080L))
    }
    @Test fun hslBandRotatesOnlySelectedColorAndSmoothlyBlendsItsNeighbor() {
        val bands=List(6){if(it==0) ColorBand(hue=60f) else ColorBand()}
        val grade=PhotoGrade(bands=bands)
        assertEquals(0xffffff00L.toInt(),apply(grade,0xffff0000L))
        assertEquals(0xff0000ffL.toInt(),apply(grade,0xff0000ffL))
        assertEquals(0xff808080L.toInt(),apply(grade,0xff808080L))
        val orange=apply(grade,0xffff8000L)
        assertTrue((orange ushr 8 and 255)>200)
        val desaturated=apply(PhotoGrade(bands=List(6){ColorBand(saturation=-1f)}),0xffff0000L)
        assertEquals(desaturated ushr 16 and 255,desaturated and 255)
    }
    @Test fun tintAndVibranceChangeChromaAndLeaveTransparentPixelsIntact() {
        val tinted=apply(PhotoGrade(tint=1f),0xff808080L)
        assertTrue((tinted ushr 16 and 255)>(tinted ushr 8 and 255))
        val enhanced=apply(PhotoGrade(vibrance=.75f),0xff806040L)
        assertTrue((enhanced ushr 16 and 255)-(enhanced and 255)>64)
        assertEquals(0x123456,apply(PhotoGrade(exposure=1f),0x00123456L))
    }
}
