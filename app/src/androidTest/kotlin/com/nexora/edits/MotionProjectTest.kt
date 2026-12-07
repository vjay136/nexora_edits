package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Movie
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.*
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(AndroidJUnit4::class)
class MotionProjectTest {
    @Test fun optimizedGifPreservesLayerColorsAndVisualsWithSmallerChangedRegions() = runBlocking {
        val color=android.graphics.Color.rgb(61,97,152)
        val layer=MotionLayer("dot","Circle",color=color,keys=listOf(MotionKey(0,Pose(x=.3f)),MotionKey(800,Pose(x=.5f))))
        val scene=MotionScene(1000,layers=listOf(layer),width=200,height=90,preservePalette=true)
        suspend fun encode(s:MotionScene)=ByteArrayOutputStream().also {writeMotionGif(s,15,true,it)}.toByteArray()
        val full=encode(scene);val compact=encode(scene.copy(optimizeGif=true))
        assertTrue(compact.size<full.size)
        val original=requireNotNull(Movie.decodeByteArray(full,0,full.size))
        val optimized=requireNotNull(Movie.decodeByteArray(compact,0,compact.size))
        assertEquals(original.duration(),optimized.duration())
        for(ms in listOf(0,400,950)) {
            fun frame(movie:Movie):Bitmap=Bitmap.createBitmap(200,90,Bitmap.Config.ARGB_8888).also {movie.setTime(ms);movie.draw(Canvas(it),0f,0f)}
            val a=frame(original);val b=frame(optimized)
            try {assertTrue("frame $ms",a.sameAs(b));if(ms==0) assertEquals(color,b.getPixel(60,45))}finally{a.recycle();b.recycle()}
        }
    }

    @Test fun tracedInkAndFollowPathPersistAndChangeRenderedFrames() {
        val points=listOf(BrushPoint(.1f,.5f),BrushPoint(.5f,.5f),BrushPoint(.9f,.5f))
        val ink=MotionLayer("ink","Drawing",color=android.graphics.Color.GREEN,stroke=points,trace=true,titleDuration=1000,strokeWidth=.05f)
        val dot=MotionLayer("dot","Circle",color=android.graphics.Color.RED).follow(points,0,1000)
        val scene=MotionScene(duration=1000,layers=listOf(ink,dot),width=100,height=100)
        val restored=scene.encodeMotion().decodeMotion()
        assertEquals(scene,restored)
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        try {
            drawMotion(Canvas(bitmap),restored,500,100f,100f)
            assertEquals(android.graphics.Color.RED,bitmap.getPixel(50,50))
            assertEquals(android.graphics.Color.GREEN,bitmap.getPixel(15,50))
            assertEquals(scene.background,bitmap.getPixel(83,50))
            drawMotion(Canvas(bitmap),restored,1000,100f,100f)
            assertEquals(android.graphics.Color.RED,bitmap.getPixel(90,50))
            assertEquals(android.graphics.Color.GREEN,bitmap.getPixel(50,50))
        } finally {bitmap.recycle()}
    }

    @Test fun undoAndRedoReopenAtTheSameEditAndDropSupersededFuture() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val store=Projects(context)
        val a=Project(title="a",motion=MotionScene())
        try {
            store.save(a)
            val stack=store.loadUndo(a)
            val b=a.copy(title="b")
            val c=a.copy(title="c")
            for(project in listOf(b,c)){store.save(project);stack.commit(project);store.saveUndo(stack)}
            store.save(stack.undo());store.saveUndo(stack)
            val resumed=Projects(context).loadUndo(b)
            assertTrue(resumed.canUndo && resumed.canRedo)
            assertEquals(c,resumed.redo())
            resumed.undo()
            val d=b.copy(title="d")
            store.save(d);resumed.commit(d);store.saveUndo(resumed)
            val branched=Projects(context).loadUndo(d)
            assertFalse(branched.canRedo)
            assertEquals(b,branched.undo())
            assertEquals(a,branched.undo())
        } finally {store.delete(a)}
    }

    @Test fun titlePresetsPersistAndRenderDistinctFramesAfterTheirDelay() {
        fun pixels(scene:MotionScene,time:Int):List<Int> {
            val bitmap=Bitmap.createBitmap(180,100,Bitmap.Config.ARGB_8888)
            return try {
                drawMotion(Canvas(bitmap),scene,time,180f,100f)
                IntArray(18000).also {bitmap.getPixels(it,0,180,0,0,180,100)}.toList()
            } finally {bitmap.recycle()}
        }
        for(effect in titleEffects.filter {it!="Still"}) {
            val title=MotionLayer("t","Text","Next chapter",titleEffect=effect,titleDelay=150,titleDuration=1000)
            val scene=MotionScene(layers=listOf(title))
            val restored=scene.encodeMotion().decodeMotion()
            assertEquals(scene,restored)
            assertTrue(effect,pixels(restored,0).all {it==scene.background})
            val final=pixels(restored,1400)
            assertTrue(effect,final.any {it!=scene.background})
            assertTrue("$effect should change during playback",listOf(250,530,760).any { pixels(restored,it)!=final })
        }
    }

    @Test fun animatedMaskAndIndependentScaleMatchStoredScenePixels() {
        val red=android.graphics.Color.RED
        val pose=Pose(stretchX=2f,maskX=-.08f,maskSize=.04f)
        val layer=MotionLayer("shape","Rectangle",color=red,mask="Circle",
            keys=listOf(MotionKey(0,pose),MotionKey(1000,pose.copy(maskX=.08f))))
        val scene=MotionScene(1000,layers=listOf(layer),width=100,height=100)
        val decoded=scene.encodeMotion().decodeMotion()
        assertEquals(scene,decoded)
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        try {
            val canvas=Canvas(bitmap)
            drawMotion(canvas,decoded,0,100f,100f)
            assertEquals(red,bitmap.getPixel(34,50))
            assertEquals(scene.background,bitmap.getPixel(66,50))
            drawMotion(canvas,decoded,500,100f,100f)
            assertEquals(red,bitmap.getPixel(50,50))
            drawMotion(canvas,decoded,1000,100f,100f)
            assertEquals(scene.background,bitmap.getPixel(34,50))
            assertEquals(red,bitmap.getPixel(66,50))
        } finally { bitmap.recycle() }
    }

    @Test fun animatedParentMovesChildAndVisibilityCascadesThroughSavedDocument() {
        val red=android.graphics.Color.RED
        val root=MotionLayer("root","Circle",color=android.graphics.Color.BLUE,
            keys=listOf(MotionKey(0,Pose(x=.25f)),MotionKey(1000,Pose(x=.75f))))
        val child=MotionLayer("child","Circle",color=red,parentId=root.id)
        val scene=MotionScene(1000,layers=listOf(root,child),width=100,height=100)
        val decoded=scene.encodeMotion().decodeMotion()
        val bitmap=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        try {
            val canvas=Canvas(bitmap)
            drawMotion(canvas,decoded,0,100f,100f)
            assertEquals(red,bitmap.getPixel(25,50))
            drawMotion(canvas,decoded,1000,100f,100f)
            assertEquals(red,bitmap.getPixel(75,50))
            assertEquals(scene.background,bitmap.getPixel(25,50))
            drawMotion(canvas,scene.copy(layers=listOf(root.copy(visible=false),child)),1000,100f,100f)
            assertEquals(scene.background,bitmap.getPixel(75,50))
        } finally { bitmap.recycle() }
    }

    @Test fun animationRoundTripsAndGifDecodesWithChangingPixels() = runBlocking {
        val left=Pose(x=.2f)
        val layer=MotionLayer("shape","Circle",color=android.graphics.Color.RED,
            keys=listOf(MotionKey(0,left,Easing.Smooth),MotionKey(1000,left.copy(x=.8f))))
        val scene=MotionScene(1000,layers=listOf(layer),width=120,height=80)
        assertEquals(scene,scene.encodeMotion().decodeMotion())
        val bytes=ByteArrayOutputStream().also {writeMotionGif(scene,10,true,it)}.toByteArray()
        val movie=requireNotNull(Movie.decodeByteArray(bytes,0,bytes.size))
        assertEquals(120,movie.width()); assertEquals(80,movie.height()); assertEquals(1000,movie.duration())
        val bmp=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888)
        try {
            val canvas=Canvas(bmp)
            movie.setTime(0);movie.draw(canvas,0f,0f)
            assertEquals(android.graphics.Color.RED,bmp.getPixel(24,40))
            movie.setTime(950);movie.draw(canvas,0f,0f)
            assertEquals(android.graphics.Color.RED,bmp.getPixel(96,40))
            assertNotEquals(android.graphics.Color.RED,bmp.getPixel(24,40))
        } finally {bmp.recycle()}
    }

    @Test fun oldRevisionsSurviveRestartAndRecoverDamagedHead() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val store=Projects(context)
        val original=Project(title="Before",photo=Uri.parse("content://example/source"))
        try {
            store.save(original);store.save(original.copy(title="After"))
            assertEquals("Before",Projects(context).previous(original.id).single().second.title)
            File(context.filesDir,"projects/${original.id}.json").writeText("incomplete")
            assertEquals(original,Projects(context).list().first {it.id==original.id})
        } finally {store.delete(original)}
    }
}
