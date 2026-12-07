@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.media3.transformer.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.PhotoLayer
import com.nexora.editing.PhotoEdit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class MediaPipelineTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test fun projectRoundTripsAndRealPhotoExportsUsePreviewPipeline() {
        val input = File.createTempFile("editor", ".png", context.cacheDir)
        val source = Bitmap.createBitmap(80, 48, Bitmap.Config.ARGB_8888)
        for (y in 0 until source.height) for (x in 0 until source.width) {
            source.setPixel(x, y, Color.rgb(x * 3, y * 5, 40))
        }
        input.outputStream().use { assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        val original = input.readBytes()
        val project = Project(title = "Photo QA", photo = Uri.fromFile(input),
            adjustments = PhotoEdit(brightness = .1f, saturation = .4f, rotation = 90, flipped = true, crop = .5f, caption = "QA"))
        val storage = Projects(context)
        try {
            storage.save(project)
            assertEquals(project, storage.list().single { it.id == project.id })
            val expected = renderPhoto(decodePhoto(context, project.photo!!, 1024), project.adjustments)
            for (png in listOf(true, false)) {
                val result = exportPhoto(context, project, png)
                try {
                    val actual = decodePhoto(context, result, 1024)
                    assertEquals(24, actual.width)
                    assertEquals(40, actual.height)
                    for ((x, y) in listOf(3 to 5, 12 to 10, 20 to 20)) {
                        val target = expected.getPixel(x, y)
                        val observed = actual.getPixel(x, y)
                        val tolerance = if (png) 0 else 14
                        assertTrue(abs(Color.red(target) - Color.red(observed)) <= tolerance)
                        assertTrue(abs(Color.green(target) - Color.green(observed)) <= tolerance)
                        assertTrue(abs(Color.blue(target) - Color.blue(observed)) <= tolerance)
                    }
                    actual.recycle()
                } finally { context.contentResolver.delete(result, null, null) }
            }
            assertArrayEquals(original, input.readBytes())
        } finally { storage.delete(project); source.recycle(); input.delete() }
    }

    @Test fun layerOrderOpacityAndOriginalPixels() {
        val source = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val red = PhotoLayer("Rectangle", scale = .8f, color = Color.RED)
        val blue = PhotoLayer("Circle", scale = .3f, color = Color.BLUE)
        val full = renderPhoto(source, PhotoEdit(layers = listOf(red, blue)))
        assertEquals(Color.BLUE, full.getPixel(50, 50))
        assertEquals(Color.RED, full.getPixel(20, 50))
        assertEquals(Color.WHITE, full.getPixel(0, 0))
        val reversed = renderPhoto(source, PhotoEdit(layers = listOf(blue, red)))
        assertEquals(Color.RED, reversed.getPixel(50, 50))
        val transparent = renderPhoto(source, PhotoEdit(layers = listOf(red, blue.copy(opacity = 0f))))
        assertEquals(Color.RED, transparent.getPixel(50, 50))
        assertEquals(Color.WHITE, source.getPixel(50, 50))
    }

    @Test fun imageAndImportedFontLayersPersistAndRender() {
        val photo = File.createTempFile("layer", ".png", context.cacheDir)
        val source = Bitmap.createBitmap(100, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.YELLOW) }
        source.outputStreamTo(photo)
        val font = requireNotNull(File("/system/fonts").listFiles()?.firstOrNull {
            it.name.startsWith("Roboto") && it.extension.equals("ttf", ignoreCase = true)
        })
        val edit = PhotoEdit(layers = listOf(
            PhotoLayer("Image", source = Uri.fromFile(photo).toString(), scale = .8f),
            PhotoLayer("Text", text = "TEST", font = Uri.fromFile(font).toString(), scale = .7f, color = Color.BLACK),
        ))
        val project = Project(title = "Layer QA", photo = Uri.fromFile(photo), adjustments = edit)
        val storage = Projects(context)
        try {
            storage.save(project)
            val restored = storage.list().single { it.id == project.id }
            assertEquals(project, restored)
            val image = renderPhoto(source, restored.adjustments, context)
            var darkPixels = 0
            for (x in 0 until image.width) for (y in 0 until image.height) {
                if (Color.red(image.getPixel(x, y)) < 80) darkPixels++
            }
            assertTrue("Custom-font text did not render", darkPixels > 15)
            val straightened = renderPhoto(source, PhotoEdit(straighten = 12f))
            assertTrue(straightened.width < source.width)
            assertTrue(straightened.height < source.height)
            assertEquals(Color.YELLOW, straightened.getPixel(1, 1))
        } finally { storage.delete(project); source.recycle(); photo.delete() }
    }

    private fun Bitmap.outputStreamTo(file: File) {
        file.outputStream().use { check(compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun trimmedClipsExportWithExpectedTimingAndMonochromeFrames() = checkTimeline(false)
    @Test fun twoMixedAudioTracksAndPictureInPictureExport() = checkTimeline(true)

    @Test fun originalAudioSurvivesSplitTrimAndExport() = checkTimeline(false, sourceMuted = false)

    private fun checkTimeline(multitrack: Boolean, sourceMuted: Boolean = true) {
        val source = File.createTempFile("timeline", ".mp4", context.cacheDir)
        val output = File(context.cacheDir, "qa-render-" + System.nanoTime() + ".mp4")
        instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
        val original = readClip(context, Uri.fromFile(source))
        val (left, right) = original.copy(startMs = 250, endMs = 1750, mute = sourceMuted, saturation = 0f).split(750)
        val audio = if (multitrack) listOf(
            AudioTrack(original.source, "Voice", original.durationMs, .5f),
            AudioTrack(original.source, "Bed", original.durationMs, .25f, 250),
        ) else emptyList()
        val overlays = if (multitrack) listOf(VideoOverlay(original.source, original.durationMs),
            VideoOverlay(original.source, original.durationMs, left = true, bottom = true, name = "Lower left")) else emptyList()
        val completed = CountDownLatch(1)
        var error: Throwable? = null
        var transformer: Transformer? = null
        try {
            if (multitrack) {
                val preview = Project(title = "Timeline mix", clips = listOf(right, left), audioTracks = audio, overlays = overlays)
                assertTrue("Mixed preview PCM was silent", measurePreview(preview) > .008f)
            }
            instrumentation.runOnMainSync {
                transformer = timelineEncoder(context, listOf(right, left))
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) { completed.countDown() }
                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            error = exportException
                            completed.countDown()
                        }
                    }).build()
                requireNotNull(transformer).start(videoComposition(listOf(right, left), audio, overlays), output.absolutePath)
            }
            assertTrue("Encoder timed out", completed.await(90, TimeUnit.SECONDS))
            error?.let { throw AssertionError("Media3 export failed", it) }
            val uri = publishVideo(context, "Video QA", output)
            try {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                    assertTrue("Export duration " + duration, duration in 1400..1600)
                    if (multitrack || !sourceMuted) {
                        assertEquals("yes", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                        val savedClip = readClip(context, uri)
                        val measured = measurePreview(Project(title = if (multitrack) "Exported mix" else "Exported source audio", clips = listOf(savedClip)))
                        assertTrue("Exported track contained silent PCM: $measured", measured > .008f)
                    }
                    else assertNull(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                    val frame = requireNotNull(retriever.getFrameAtTime(500_000, MediaMetadataRetriever.OPTION_CLOSEST))
                    val color = frame.getPixel(frame.width / 2, frame.height / 2)
                    assertTrue(abs(Color.red(color) - Color.blue(color)) < 10)
                    assertTrue(abs(Color.green(color) - Color.blue(color)) < 10)
                    if (multitrack) {
                        var colored = 0
                        for (x in frame.width * 2 / 3 until frame.width) for (y in 0 until frame.height / 2) {
                            val sample = frame.getPixel(x, y)
                            if (abs(Color.red(sample) - Color.green(sample)) > 35 || abs(Color.green(sample) - Color.blue(sample)) > 35) colored++
                        }
                        assertTrue("Upper right video layer missing", colored > 30)
                            var lower = 0
                            for (x in 0 until frame.width / 3) for (y in frame.height * 2 / 3 until frame.height) {
                                val sample = frame.getPixel(x, y)
                                if (abs(Color.red(sample) - Color.green(sample)) > 35 || abs(Color.green(sample) - Color.blue(sample)) > 35) lower++
                            }
                            assertTrue("Lower left video layer missing", lower > 30)
                    }
                } finally { retriever.release() }
            } finally { context.contentResolver.delete(uri, null, null) }
        } finally {
            if (completed.count > 0) instrumentation.runOnMainSync { transformer?.cancel() }
            output.delete()
            source.delete()
        }
    }
}
