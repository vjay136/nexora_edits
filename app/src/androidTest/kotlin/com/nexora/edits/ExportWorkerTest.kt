package com.nexora.edits

import android.graphics.Movie
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.nexora.editing.MotionLayer
import com.nexora.editing.MotionScene
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ExportWorkerTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val resolver get() = context.contentResolver

    private suspend fun finish(id:UUID):WorkInfo = withTimeout(120_000) {
        val manager=WorkManager.getInstance(context)
        var job=manager.getWorkInfoById(id).get()
        while(job == null || !job.state.isFinished) {
            delay(150)
            job=manager.getWorkInfoById(id).get()
        }
        requireNotNull(job)
    }

    private fun published(job:WorkInfo,mime:String):Uri {
        assertEquals(job.outputData.getString("error"),WorkInfo.State.SUCCEEDED,job.state)
        val uri=Uri.parse(requireNotNull(job.outputData.getString("uri")))
        resolver.query(uri,arrayOf("is_pending","mime_type","relative_path","_size"),null,null,null)!!.use {
            assertTrue(it.moveToFirst())
            assertEquals(0,it.getInt(0))
            assertEquals(mime,it.getString(1))
            assertTrue(it.getString(2).endsWith("/Nexora Edits/"))
            assertTrue(it.getLong(3)>0)
        }
        return uri
    }

    @Test fun queuedPhotoPublishesDecodablePixels()=runBlocking {
        val file=File.createTempFile("photo-queue-qa",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(80,40,Bitmap.Config.ARGB_8888)
        var output:Uri?=null
        try {
            bitmap.eraseColor(Color.RED)
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
            val project=Project(title="Photo queue QA",photo=Uri.fromFile(file))
            val job=finish(enqueueDraft(context,project))
            val uri=published(job,"image/png")
            output=uri
            val rendered=requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) })
            try {
                assertEquals(80,rendered.width)
                assertEquals(40,rendered.height)
                assertEquals(Color.RED,rendered.getPixel(40,20))
            } finally { rendered.recycle() }
            pruneExportSnapshots(context,listOf(job))
        } finally {bitmap.recycle();output?.let {resolver.delete(it,null,null)};file.delete()}
        Unit
    }

    @Test fun realQueuePublishesAnAnimatedGalleryGifAndCleansSuccessSnapshot()=runBlocking {
        val project=Project(title="Animated queue QA",motion=MotionScene(duration=1000,layers=listOf(MotionLayer("label","Text","Test")),width=96,height=64))
        val outputId=UUID.randomUUID()
        val id=enqueueDraft(context,project,outputId)
        val job=finish(id)
        val uri=published(job,"image/gif")
        try {
            val movie=requireNotNull(resolver.openInputStream(uri)?.use { Movie.decodeStream(it) })
            assertEquals(96,movie.width())
            assertEquals(64,movie.height())
            assertEquals(1000,movie.duration())
            val repeatJob=finish(enqueueDraft(context,project,outputId))
            assertEquals(uri,published(repeatJob,"image/gif"))
            pruneExportSnapshots(context,listOf(job,repeatJob))
            assertFalse(File(context.filesDir,"export-queue/$id.json").exists())
        } finally { resolver.delete(uri,null,null) }
        Unit
    }

    @Test fun queuedVideoContainsMeasuredSilenceOffsetAndFades()=runBlocking {
        val file=File.createTempFile("waveform-qa",".mp4",context.cacheDir)
        var output:Uri?=null
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> file.outputStream().use {input.copyTo(it)} }
            val source=Uri.fromFile(file)
            val raw=readClip(context,source)
            val timeline=minOf(raw.durationMs,2000L)
            assertTrue(timeline>=1500)
            val original=readWaveform(context,source.toString(),0,timeline)
            assertTrue(original.maxOrNull()!!>.02f)
            val track=AudioTrack(source.toString(),"Tone",raw.durationMs,endMs=timeline*3/4,offsetMs=timeline/4,
                fadeInMs=timeline/4,fadeOutMs=timeline/4)
            val job=finish(enqueueDraft(context,Project(title="Audio envelope QA",clips=listOf(raw.copy(mute=true,endMs=timeline)),
                audioTracks=listOf(track),videoOutput=VideoOutput(height=240))))
            val uri=published(job,"video/mp4")
            output=uri
            val bins=readWaveform(context,uri.toString(),0,timeline)
            fun mean(from:Int,end:Int)=bins.slice(from until end).average()
            val peak=mean(54,65)
            assertTrue("Audio mix is silent: ${bins.toList()}",peak>.02)
            assertTrue("Expected initial gap: ${bins.toList()}",mean(2,17)<peak*.15)
            assertTrue("Expected fade in: ${bins.toList()}",mean(27,32)<peak*.65)
            assertTrue("Expected fade out: ${bins.toList()}",mean(88,93)<peak*.65)
            pruneExportSnapshots(context,listOf(job))
        } finally {output?.let {resolver.delete(it,null,null)};file.delete()}
        Unit
    }

    @Test fun missingInputFailsWithoutPublishingPartialFileAndRemainsRetryable()=runBlocking {
        val project=Project(title="Missing input QA",photo=Uri.fromFile(File(context.cacheDir,UUID.randomUUID().toString())))
        val outputId=UUID.randomUUID()
        val id=enqueueDraft(context,project,outputId)
        val job=finish(id)
        assertEquals(WorkInfo.State.FAILED,job.state)
        assertFalse(job.outputData.getString("error").isNullOrBlank())
        val snapshot=File(context.filesDir,"export-queue/$id.json")
        try {
            assertTrue(id in pruneExportSnapshots(context,listOf(job)))
            resolver.query(MediaStore.setIncludePending(MediaStore.Images.Media.EXTERNAL_CONTENT_URI),arrayOf("_id"),
                "_display_name LIKE ?",arrayOf("%$outputId%"),null)!!.use { assertFalse(it.moveToFirst()) }
        } finally {snapshot.delete()}
        Unit
    }

    @Test fun cancellingAnActiveRenderCleansItsPendingGalleryRow()=runBlocking {
        val outputId=UUID.randomUUID()
        val media=MediaStore.setIncludePending(MediaStore.Images.Media.EXTERNAL_CONTENT_URI)
        fun row():Uri? = resolver.query(media,arrayOf("_id"),"_display_name LIKE ?",arrayOf("%$outputId%"),null)!!.use {
            if(it.moveToFirst()) android.content.ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,it.getLong(0)) else null
        }
        val project=Project(title="Cancel render QA",motion=MotionScene(duration=18_000,layers=listOf(MotionLayer("shape","Star")),width=384,height=384))
        val id=enqueueDraft(context,project,outputId)
        val manager=WorkManager.getInstance(context)
        try {
            withTimeout(60_000) {
                while (row()==null) {
                    check(manager.getWorkInfoById(id).get()?.state?.isFinished != true) { "Worker finished before cancellation" }
                    delay(20)
                }
            }
            manager.cancelWorkById(id).result.get()
            assertEquals(WorkInfo.State.CANCELLED,finish(id).state)
            withTimeout(15_000) { while(row()!=null) delay(40) }
        } finally {
            manager.cancelWorkById(id).result.get()
            row()?.let {resolver.delete(it,null,null)}
            File(context.filesDir,"export-queue/$id.json").delete()
        }
        Unit
    }
}
