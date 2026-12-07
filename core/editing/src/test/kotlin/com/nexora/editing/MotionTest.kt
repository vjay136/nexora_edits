package com.nexora.editing

import kotlin.test.*

class MotionTest {
    @Test fun easingAndEditsRemainStableBetweenKeys() {
        val layer=MotionLayer("1","Circle").key(0,Pose(x=0f),Easing.EaseIn).key(1000,Pose(x=1f))
        assertEquals(.25f,layer.at(500).x)
        assertEquals(1f,layer.at(3000).x)
        val inserted=layer.key(500,layer.at(500)).key(500,Pose(x=.6f))
        assertEquals(listOf(0,500,1000),inserted.keys.map {it.timeMs})
        assertEquals(.6f,inserted.at(500).x)
        assertFailsWith<IllegalArgumentException>{MotionScene(500,layers=listOf(layer))}
    }
}
