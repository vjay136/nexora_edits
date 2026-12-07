@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.transformer.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class VideoRenderTest {
    @Test fun legacyOverlayAndOrderedTimedLayersRoundTrip() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = Projects(context)
        val legacy = VideoOverlay("content://media/legacy", 2700)
        val base = Project(title = "Old video", overlays = listOf(legacy))
        val json = store.document(base)
        json.remove("overlays")
        json.put("overlay", org.json.JSONObject().put("source", legacy.source).put("duration", 2700)
            .put("scale", .35).put("left", false))
        assertEquals(base, store.decodeLocal(json))
        val transformed = base.copy(overlays = listOf(legacy.copy(imageMime = "image/png", locked = true,
            opacity = .6f, visible = false, inMs = 130, outMs = 900), legacy.copy(left = true, bottom = true)))
        assertEquals(transformed, store.decodeLocal(store.document(transformed)))
    }

    @Test fun encodedFramesFollowSourceKeyframesAndSpeedAndRetainAudio() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File.createTempFile("motion-qa", ".mp4", context.cacheDir)
        val image = File.createTempFile("overlay-test", ".png", context.cacheDir)
        val output = File(context.cacheDir, "motion-qa-${System.nanoTime()}.mp4")
        val done = CountDownLatch(1)
        var error: ExportException? = null
        var engine: Transformer? = null
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val raw = readClip(context, Uri.fromFile(source))
            val clip = raw.copy(style = ClipStyle(speed = 2f, gain = .8f, exit = TransitionEdge(CutTransition.DIP_BLACK, 250), motion = listOf(
                MotionPoint(0, Transform(opacity = 0f)), MotionPoint(650, Transform(opacity = 0f)),
                MotionPoint(900, Transform()), MotionPoint(1500, Transform()))))
            val profile = VideoOutput(height = 240, fpsLimit = 24, bitrate = 1000000)
            val logo = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            logo.eraseColor(Color.rgb(255, 0, 255))
            try { image.outputStream().use { assertTrue(logo.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { logo.recycle() }
            val layers = listOf(VideoOverlay(Uri.fromFile(image).toString(), clip.lengthMs, left = true, bottom = true,
                inMs = 500, outMs = 800, imageMime = "image/png"))
            val project = Project(title = "Animation plane", clips = listOf(clip), videoOutput = profile, overlays = layers)
            val storage = Projects(context)
            try { storage.save(project); assertEquals(project, storage.list().single { it.id == project.id }) } finally { storage.delete(project) }
            instrumentation.runOnMainSync {
                engine = timelineEncoder(context, listOf(clip), profile).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.countDown() }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        error = exportException
                        done.countDown()
                    }
                }).build()
                requireNotNull(engine).start(videoComposition(listOf(clip), overlays = layers, output = profile), output.absolutePath)
            }
            assertTrue("Timed out encoding motion", done.await(90, TimeUnit.SECONDS))
            error?.let { throw AssertionError("Motion encode failed", it) }
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(output.absolutePath)
                assertEquals("240", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT))
                val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                assertEquals(clip.lengthMs.toDouble(), duration.toDouble(), 150.0)
                fun average(frame: Bitmap): Int {
                    var total = 0L
                    var count = 0
                    for (x in 0 until frame.width step 4) for (y in 0 until frame.height step 4) {
                        val rgb = frame.getPixel(x, y)
                        total += Color.red(rgb) + Color.green(rgb) + Color.blue(rgb)
                        count++
                    }
                    frame.recycle()
                    return (total / (count * 3)).toInt()
                }
                val black = average(requireNotNull(reader.getFrameAtTime(100000, MediaMetadataRetriever.OPTION_CLOSEST)))
                val imageFrame = requireNotNull(reader.getFrameAtTime(700000, MediaMetadataRetriever.OPTION_CLOSEST))
                val logoPixel = imageFrame.getPixel(imageFrame.width / 11, imageFrame.height * 9 / 10)
                assertTrue("Expected magenta image overlay, RGB=${Integer.toHexString(logoPixel)}",
                    Color.red(logoPixel) > 180 && Color.green(logoPixel) < 65 && Color.blue(logoPixel) > 180)
                val visible = average(imageFrame)
                assertTrue("Expected black and visible frames, measured $black and $visible", black < 12 && visible > black + 20)
                val lastFade = average(requireNotNull(reader.getFrameAtTime((clip.lengthMs - 55) * 1000, MediaMetadataRetriever.OPTION_CLOSEST)))
                assertTrue("Dip to black failed: last=$lastFade, before=$visible", lastFade < visible * .55f)
                val saved = readClip(context, Uri.fromFile(output))
                assertTrue("Speed-adjusted audio was silent", measurePreview(Project(title = "Rendered motion", clips = listOf(saved))) > .004f)
            } finally { reader.release() }
        } finally {
            if (done.count > 0) instrumentation.runOnMainSync { engine?.cancel() }
            source.delete(); image.delete(); output.delete()
        }
    }
}
