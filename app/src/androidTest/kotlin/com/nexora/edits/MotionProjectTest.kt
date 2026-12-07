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
