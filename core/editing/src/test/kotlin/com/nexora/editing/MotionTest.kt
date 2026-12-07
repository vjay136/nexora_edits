package com.nexora.editing

import kotlin.test.*

class MotionTest {
    @Test fun imageStylePreservesDescriptionAndRejectsOverlongCombinedPrompts() {
        val subject="A red bicycle"
        for((name,direction) in imageStyles){val result=styledImagePrompt(subject,name);assertTrue(result.startsWith(subject));assertTrue(direction in result)}
        assertEquals(subject,styledImagePrompt("  $subject ","As described"))
        assertTrue(runCatching {styledImagePrompt("q".repeat(2000),"Poster")}.isFailure)
    }
    @Test fun easingAndEditsRemainStableBetweenKeys() {
        val layer=MotionLayer("1","Circle").key(0,Pose(x=0f),Easing.EaseIn).key(1000,Pose(x=1f))
        assertEquals(.25f,layer.at(500).x)
        assertEquals(1f,layer.at(3000).x)
        val inserted=layer.key(500,layer.at(500)).key(500,Pose(x=.6f))
        assertEquals(listOf(0,500,1000),inserted.keys.map {it.timeMs})
        assertEquals(.6f,inserted.at(500).x)
        assertFailsWith<IllegalArgumentException>{MotionScene(500,layers=listOf(layer))}
    }
    @Test fun pingPongSamplesBothHalvesAndStopsAtStart() {
        val scene=MotionScene(duration=1000,pingPong=true)
        assertEquals(2000,scene.playbackDuration)
        assertEquals(listOf(0,500,1000,500,0),listOf(0,500,1000,1500,2000).map(scene::timeAtPlayback))
    }
    @org.junit.Test fun parentingOrdersAncestorsAndRejectsCycles() {
        val root=MotionLayer("root","Circle")
        val child=MotionLayer("child","Star",parentId=root.id)
        val tip=MotionLayer("tip","Heart",parentId=child.id)
        val scene=MotionScene(layers=listOf(tip,root,child))
        org.junit.Assert.assertEquals(listOf(root,child),scene.ancestors(tip))
        org.junit.Assert.assertTrue(runCatching { scene.copy(layers=listOf(child,root.copy(parentId=child.id))) }.isFailure)
    }
}
