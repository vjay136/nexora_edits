package com.nexora.editing

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class PrimaryGradeTest {
    private fun pixel(level:Int,p:PrimaryGrade):Int {
        val input=intArrayOf((170 shl 24) or (level shl 16) or (level shl 8) or level)
        PhotoGradeTransform(PhotoGrade(primaries=p)).apply(input)
        assertEquals(170,input[0] ushr 24)
        return input[0] and 0xffffff
    }
    private fun gray(c:Int)=(c shl 16) or (c shl 8) or c

    @Test fun calibratedPrimariesHaveKnownResponsesAndNeutralIdentity() {
        for(c in 0..255) assertEquals(gray(c),pixel(c,PrimaryGrade()))
        assertEquals(gray(64),pixel(0,PrimaryGrade(lift=.25f)))
        assertEquals(gray(255),pixel(255,PrimaryGrade(lift=.25f)))
        assertEquals(gray(128),pixel(64,PrimaryGrade(gamma=2f)))
        assertEquals(gray(192),pixel(128,PrimaryGrade(gain=1.5f)))
        assertEquals(gray(96),pixel(128,PrimaryGrade(offset=-.125f)))
    }

    @Test fun wheelsTintTheirOwnTonalRangesAndPreserveLumaAwayFromClipping() {
        val p=PrimaryGrade(low=WheelTint(0f,.5f),high=WheelTint(240f,.5f))
        val dark=pixel(64,p)
        val light=pixel(192,p)
        assertTrue((dark ushr 16)>(dark and 255))
        assertTrue((light and 255)>(light ushr 16))
        fun luma(c:Int)=.2126*(c ushr 16)+.7152*(c ushr 8 and 255)+.0722*(c and 255)
        assertTrue(abs(luma(dark)-64)<1)
        assertTrue(abs(luma(light)-192)<1)
        assertEquals(gray(210),pixel(210,PrimaryGrade(low=WheelTint(20f,1f))))
        assertEquals(gray(30),pixel(30,PrimaryGrade(high=WheelTint(180f,1f))))
        val middle=PrimaryGrade(mid=WheelTint(120f,.5f))
        val mid=pixel(128,middle)
        assertTrue((mid ushr 8 and 255)>(mid ushr 16))
        assertEquals(gray(0),pixel(0,middle))
        assertEquals(gray(255),pixel(255,middle))
    }
}
