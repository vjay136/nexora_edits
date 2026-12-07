package com.nexora.editing

import kotlin.test.*

class TimeRemapTest {
    @Test fun speedTemplatesAnchorToTrimAndChangeTheOutputClock() {
        val clip=Clip("source",8000,startMs=1000,endMs=5000)
        for(template in SpeedCurvePreset.entries){
            val result=template.applyTo(clip)
            assertEquals(1000L,result.style.speedPoints.first().sourceMs)
            assertEquals(4999L,result.style.speedPoints.last().sourceMs)
            assertEquals(5000L,result.sourceTime(result.lengthMs))
        }
        assertTrue(SpeedCurvePreset.SlowMiddle.applyTo(clip).lengthMs>clip.lengthMs)
        assertTrue(SpeedCurvePreset.FastMiddle.applyTo(clip).lengthMs<clip.lengthMs)
    }

    @Test fun steppedTimeCanBeTrimmedAndSplitWithoutDrift() {
        val clip = Clip("file", 2000, style = ClipStyle(speed = .5f, speedPoints = listOf(SpeedPoint(500, 2f))))
        assertEquals(1750L, clip.lengthMs)
        assertEquals(500L, clip.sourceTime(1000))
        assertEquals(1500L, clip.sourceTime(1500))
        val (a,b) = clip.split(1250)
        assertEquals(1000L, a.endMs)
        assertEquals(500L, b.lengthMs)
        assertEquals(clip, a.joinFollowing(b))
        assertEquals(500L, clip.copy(startMs = 1000).lengthMs)
    }

    @Test fun rampIntegratesOverSourceAndSurvivesTrimming() {
        val clip = Clip("file", 2000, style = ClipStyle(speedPoints = listOf(SpeedPoint(1000, 2f, true))))
        assertTrue(clip.lengthMs in 1190..1200)
        for (time in 0..2000 step 50) {
            assertTrue(kotlin.math.abs(time - clip.sourceTime(clip.timelineOffset(time.toLong()))) <= 1)
        }
        val suffix = clip.copy(startMs = 550)
        assertEquals(clip.clock.spans[clip.clock.indexAt(550)].rate, suffix.clock.spans.first().rate)
        assertEquals(clip.lengthMs.toDouble(), (clip.timelineOffset(550) + suffix.lengthMs).toDouble(), 1.0)
    }
}
