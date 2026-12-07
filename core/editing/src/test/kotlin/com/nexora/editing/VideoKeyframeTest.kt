package com.nexora.editing

import kotlin.test.*

class VideoKeyframeTest {
    @Test fun easingTrimSpeedAndMarkerSnapUseSourceCoordinates() {
        val style = ClipStyle(speed = 2f, markers = listOf(400, 1200))
            .withPoint(MotionPoint(200, Transform(scale = 1f), VideoEasing.EASE_IN))
            .withPoint(MotionPoint(1200, Transform(scale = 3f)))
        assertEquals(1.5f, style.at(700).scale)
        assertEquals(1f, style.at(0).scale)
        assertEquals(3f, style.at(2000).scale)
        assertEquals(400L, style.closestMarker(470, 100))
        assertEquals(700L, style.closestMarker(700, 100))
        val clip = Clip("source", 2200, startMs = 200, endMs = 1800, style = style)
        assertEquals(800L, clip.lengthMs)
        val (left, right) = clip.split(250)
        assertEquals(clip, left.joinFollowing(right))
        assertNull(left.joinFollowing(right.copy(saturation = 0f)))
        assertEquals(700L, left.endMs)
        assertEquals(700L, right.startMs)
        assertEquals(clip.lengthMs, left.lengthMs + right.lengthMs)
        assertEquals(style.at(700), right.style.at(right.sourceTime(0)))
    }

    @Test fun bezierCurveAndReplacementKeepSingleSortedKey() {
        val point = MotionPoint(500, easing = VideoEasing.BEZIER, x1 = .3f, y1 = .3f, x2 = .8f, y2 = .8f)
        assertEquals(.6f, point.fraction(.6f), .001f)
        val style = ClipStyle().withPoint(point).withPoint(point.copy(value = Transform(opacity = .5f)))
        assertEquals(1, style.motion.size)
        assertEquals(.5f, style.at(600).opacity)
    }
}
