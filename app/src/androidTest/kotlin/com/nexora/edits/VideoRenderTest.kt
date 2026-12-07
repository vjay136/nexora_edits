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
    private fun encode(project: Project, output: File) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val done = CountDownLatch(1)
        var error: ExportException? = null
        var engine: Transformer? = null
        try {
            instrumentation.runOnMainSync {
                engine = timelineEncoder(context, project.clips, project.videoOutput).addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.countDown() }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        error = exportException
                        done.countDown()
                    }
                }).build()
                requireNotNull(engine).start(videoComposition(project.clips, project.audioTracks, project.overlays, output = project.videoOutput), output.absolutePath)
            }
            assertTrue("Timed out encoding ${project.title}", done.await(90, TimeUnit.SECONDS))
            error?.let { throw AssertionError("Motion encode failed", it) }
        } finally { if (done.count > 0) instrumentation.runOnMainSync { engine?.cancel() } }
    }

    @Test fun importedCubeSurvivesRestoreAndAltersEncodedPixels() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=File.createTempFile("lut-source",".png",context.cacheDir)
        val output=File(context.cacheDir,"lut-${System.nanoTime()}.mp4")
        try {
            val bitmap=Bitmap.createBitmap(128,96,Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            try {source.outputStream().use {check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}}finally{bitmap.recycle()}
            val text=buildString {appendLine("LUT_3D_SIZE 2");for(b in 0..1)for(g in 0..1)for(r in 0..1)appendLine("$b $g $r")}
            val cube=bakeVideoLut(CubeLut.parse(text.reader()))
            val clip=readClip(context,Uri.fromFile(source)).copy(endMs=400,style=ClipStyle(lut=cube,lutName="Swap channels"))
            val project=Project(title="Video grade",clips=listOf(clip))
            val store=Projects(context)
            encode(store.decodeLocal(store.document(project)),output)
            val reader=MediaMetadataRetriever()
            try {
                reader.setDataSource(output.absolutePath)
                val frame=requireNotNull(reader.getFrameAtTime(150000,MediaMetadataRetriever.OPTION_CLOSEST))
                try {val pixel=frame.getPixel(frame.width/2,frame.height/2);assertTrue(Color.blue(pixel)>160 && Color.red(pixel)<65)}
                finally {frame.recycle()}
            }finally{reader.release()}
        }finally{source.delete();output.delete()}
    }

    @Test fun reversePcmPreservesLeftRightAndReversesTheirSampleEnvelopes() = kotlinx.coroutines.runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val files = mutableListOf<File>()
        fun file(suffix: String) = File.createTempFile("reverse-channels",suffix,context.cacheDir).also(files::add)
        try {
            val wav = file(".wav")
            val rate = 44100
            val channels = 2
            val bytes = rate * channels * 2
            val data = java.nio.ByteBuffer.allocate(44 + bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            data.put("RIFF".toByteArray()).putInt(36+bytes).put("WAVEfmt ".toByteArray()).putInt(16)
                .putShort(1).putShort(2).putInt(rate).putInt(rate*4).putShort(4).putShort(16)
                .put("data".toByteArray()).putInt(bytes)
            for (i in 0 until rate) {
                val tone = (kotlin.math.sin(2*Math.PI*640*i/rate)*14000).toInt().toShort()
                data.putShort(if(i < rate/3) tone else 0)
                data.putShort(if(i > 2*rate/3) tone else 0)
            }
            wav.writeBytes(data.array())
            val source = file(".mp4")
            instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val clip = readClip(context,Uri.fromFile(source)).copy(endMs=1000,mute=true)
            val forward = File(context.cacheDir,"stereo-signal-${System.nanoTime()}.mp4").also(files::add)
            encode(Project(title="Stereo signal",clips=listOf(clip),audioTracks=listOf(AudioTrack(Uri.fromFile(wav).toString(),"Stereo",1000))),forward)
            val reversed = file(".wav")
            assertTrue(writeReversedWave(forward,reversed,1000))
            val pcm = java.nio.ByteBuffer.wrap(reversed.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            assertEquals(2,pcm.getShort(22).toInt())
            val sampleRate = pcm.getInt(24)
            fun peak(ms: Int, channel: Int): Int {
                val start = sampleRate * ms / 1000
                return (start until start+sampleRate/20).maxOf { n -> kotlin.math.abs(pcm.getShort(44+(n*2+channel)*2).toInt()) }
            }
            assertTrue(peak(125,1)>4000 && peak(125,0)<800)
            assertTrue(peak(825,0)>4000 && peak(825,1)<800)
        } finally { files.forEach { it.delete() } }
    }

    @Test fun reversingEditedFramesAlsoReversesSourceAudioAndKeepsOriginal() = kotlinx.coroutines.runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        val files = mutableListOf<File>()
        try {
            val source = File.createTempFile("reverse-source",".mp4",ctx.cacheDir).also(files::add)
            instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val raw = readClip(ctx, Uri.fromFile(source))
            val forward = File(ctx.cacheDir,"reverse-asymmetric-${System.nanoTime()}.mp4").also(files::add)
            val first = raw.copy(endMs = 1200, mute = true)
            val audio = AudioTrack(raw.source,"Late source tone",raw.durationMs,endMs = 600,offsetMs = 600)
            encode(Project(title = "Late tone", clips = listOf(first), audioTracks = listOf(audio)),forward)
            val edited = readClip(ctx,Uri.fromFile(forward)).copy(style = ClipStyle(motion = listOf(
                MotionPoint(0,Transform(opacity = 0f)),MotionPoint(450,Transform(opacity = 0f)),
                MotionPoint(550,Transform()))))
            val reversed = reverseClip(ctx,edited)
            files += File(requireNotNull(Uri.parse(reversed.source).path))
            assertEquals("Reverse",reversed.groupType)
            assertEquals(listOf(edited),reversed.children)
            assertEquals(edited.lengthMs,reversed.lengthMs)
            val project = Project(title = "Reverse QA",clips = listOf(reversed))
            assertEquals(project,Projects(ctx).decodeLocal(Projects(ctx).document(project)))
            assertTrue("Reversed preview was silent",measurePreview(project) > .008f)
            val exported = File(ctx.cacheDir,"reverse-final-${System.nanoTime()}.mp4").also(files::add)
            encode(project,exported)
            val bins = readWaveform(ctx,Uri.fromFile(exported).toString(),0,edited.lengthMs)
            val early = bins.slice(12..32).average()
            val late = bins.slice(67..85).average()
            assertTrue("Reversed audio envelope: $early / $late",early > .03 && late < early * .15)
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(exported.absolutePath)
                fun peakAt(ms: Long): Int {
                    val frame = requireNotNull(reader.getFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST))
                    return try {
                        var high = 0
                        for (x in 0 until frame.width step 4) for (y in 0 until frame.height step 4) {
                            val rgb = frame.getPixel(x,y)
                            high = maxOf(high,Color.red(rgb),Color.green(rgb),Color.blue(rgb))
                        }
                        high
                    } finally { frame.recycle() }
                }
                assertTrue("Expected visible start of reversed clip",peakAt(200) > 160)
                assertTrue("Expected held black effect at reversed end",peakAt(1000) < 25)
                assertEquals(edited.lengthMs.toDouble(),reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble(),130.0)
            } finally { reader.release() }
        } finally { files.forEach { it.delete() } }
    }

    @Test fun squareFramingCropsPansOrFitsEntireSource() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = mutableListOf<File>()
        try {
            val still = File.createTempFile("frame-stripes", ".png", context.cacheDir).also(files::add)
            val bitmap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
            for (y in 0 until 90) for (x in 0 until 160) bitmap.setPixel(x,y,if (x < 80) Color.RED else Color.BLUE)
            try { still.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) } }
            finally { bitmap.recycle() }
            val source = readClip(context, Uri.fromFile(still)).copy(endMs = 400)
            for (fit in listOf(true,false)) {
                val frame = ClipFrame(FrameAspect.SQUARE, fit, if (fit) 1f else 2f, if (fit) 0f else 1f)
                val clip = source.copy(style = source.style.copy(frame = frame))
                val project = Project(title = "Square framing", clips = listOf(clip))
                assertEquals(project, Projects(context).decodeLocal(Projects(context).document(project)))
                val rendered = File(context.cacheDir,"framing-${System.nanoTime()}.mp4").also(files::add)
                encode(project, rendered)
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(rendered.absolutePath)
                    val pixels = requireNotNull(reader.getFrameAtTime(170000, MediaMetadataRetriever.OPTION_CLOSEST))
                    try {
                        assertEquals(pixels.width.toDouble(), pixels.height.toDouble(), 2.0)
                        val left = pixels.getPixel(pixels.width / 5,pixels.height / 2)
                        val right = pixels.getPixel(4 * pixels.width / 5,pixels.height / 2)
                        val upper = pixels.getPixel(pixels.width / 5,pixels.height / 10)
                        assertTrue(Color.blue(right) > 170 && Color.red(right) < 65)
                        if (fit) {
                            assertTrue(Color.red(left) > 170 && Color.blue(left) < 65)
                            assertTrue(Color.red(upper) < 40 && Color.blue(upper) < 40)
                        } else {
                            assertTrue("Fill and pan must select the source's right side", Color.blue(left) > 170 && Color.red(left) < 65)
                        }
                    } finally { pixels.recycle() }
                } finally { reader.release() }
            }
        } finally { files.forEach { it.delete() } }
    }

    @Test fun splitScreensAndFreePlacementRenderAtTheirRequestedPositions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = mutableListOf<File>()
        fun image(color: Int): File {
            val f = File.createTempFile("split-input", ".png", context.cacheDir).also(files::add)
            val bitmap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            try { f.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bitmap.recycle() }
            return f
        }
        try {
            val base = readClip(context, Uri.fromFile(image(Color.RED))).copy(endMs = 900)
            val layer = VideoOverlay(Uri.fromFile(image(Color.BLUE)).toString(), 900, inMs = 200, outMs = 700, imageMime = "image/png")
            for (mode in listOf(LayerPlacement.SIDE, LayerPlacement.STACK, LayerPlacement.FREE)) {
                val overlay = layer.copy(placement = mode, centerX = .75f, centerY = .75f, bottom = true, angle = 90f)
                val project = Project(title = "Layout ${mode.label}", clips = listOf(base), overlays = listOf(overlay))
                assertEquals(project, Projects(context).decodeLocal(Projects(context).document(project)))
                val file = File(context.cacheDir, "layout-${System.nanoTime()}.mp4").also(files::add)
                encode(project, file)
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(file.absolutePath)
                    fun sample(frame: Bitmap, x: Float, y: Float) =
                        frame.getPixel((frame.width * x).toInt(), (frame.height * y).toInt())
                    fun red(c: Int) = Color.red(c) > 170 && Color.blue(c) < 65
                    fun blue(c: Int) = Color.blue(c) > 170 && Color.red(c) < 65
                    val frame = requireNotNull(reader.getFrameAtTime(450000, MediaMetadataRetriever.OPTION_CLOSEST))
                    val (x,y) = when (mode) {
                        LayerPlacement.SIDE -> .75f to .5f
                        LayerPlacement.STACK -> .5f to .75f
                        else -> .75f to .75f
                    }
                    try {
                        assertTrue("Overlay missing at $mode $x,$y", blue(sample(frame,x,y)))
                        assertTrue("Base missing at $mode", red(sample(frame,1-x,1-y)))
                        if (mode == LayerPlacement.FREE) {
                            // Rotating this rectangular foreground creates a tall rather than a wide patch.
                            assertTrue(blue(sample(frame, x, .52f)))
                            assertTrue(red(sample(frame, .60f, y)))
                        }
                    } finally { frame.recycle() }
                    val late = requireNotNull(reader.getFrameAtTime(800000, MediaMetadataRetriever.OPTION_CLOSEST))
                    try { assertTrue("Timed layout did not restore the base", red(sample(late, x, y))) } finally { late.recycle() }
                } finally { reader.release() }
            }
        } finally { files.forEach { it.delete() } }
    }

    @Test fun directionalWipesRevealFixedPixelsWhilePushesMoveIncomingPixels() = kotlinx.coroutines.runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = mutableListOf<File>()
        fun makeImage(incoming: Boolean): Clip {
            val bitmap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
            for (y in 0 until 90) for (x in 0 until 160) bitmap.setPixel(x, y,
                if (!incoming) Color.RED else if (x < 80) Color.BLUE else Color.GREEN)
            val file = File.createTempFile("transition-panels", ".png", context.cacheDir).also(files::add)
            try { file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
            finally { bitmap.recycle() }
            return readClip(context, Uri.fromFile(file)).copy(endMs = 1000)
        }
        try {
            val first = makeImage(false)
            val second = makeImage(true)
            for (mode in OverlapMode.entries.filter { it != OverlapMode.DISSOLVE }) {
                val blend = makeDissolve(context, first, second, 600, mode, smooth = true)[1]
                files += File(requireNotNull(Uri.parse(blend.source).path))
                val reader = MediaMetadataRetriever()
                try {
                    reader.setDataSource(context, Uri.parse(blend.source))
                    val frame = requireNotNull(reader.getFrameAtTime(300000, MediaMetadataRetriever.OPTION_CLOSEST))
                    try {
                        val left = frame.getPixel(frame.width / 5, frame.height / 2)
                        val right = frame.getPixel(frame.width * 4 / 5, frame.height / 2)
                        val inPixel = if (mode.direction > 0) right else left
                        val outPixel = if (mode.direction > 0) left else right
                        assertTrue("Missing outgoing red at $mode", Color.red(outPixel) > 180 && Color.blue(outPixel) < 60)
                        val green = (mode.direction > 0) == mode.wipe
                        assertTrue("Unexpected incoming pixel at $mode: ${Integer.toHexString(inPixel)}",
                            if (green) Color.green(inPixel) > 160 && Color.blue(inPixel) < 65
                            else Color.blue(inPixel) > 160 && Color.green(inPixel) < 65)
                    } finally { frame.recycle() }
                } finally { reader.release() }
            }
        } finally { files.forEach { it.delete() } }
    }

    @Test fun overlappingDissolveFadesAudioInBothDirections() = kotlinx.coroutines.runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File.createTempFile("dissolve-audio", ".mp4", context.cacheDir)
        val generated = mutableListOf<File>()
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val clip = readClip(context, Uri.fromFile(source))
            for (fadeIn in listOf(true, false)) {
                val parts = makeDissolve(context, clip.copy(mute = fadeIn), clip.copy(mute = !fadeIn), 800)
                val transition = parts[1]
                generated += File(requireNotNull(Uri.parse(transition.source).path))
                val bins = readWaveform(context, transition.source, 0, 800)
                val early = bins.slice(12..25).average()
                val late = bins.slice(69..82).average()
                val quiet = if (fadeIn) early else late
                val loud = if (fadeIn) late else early
                assertTrue("Crossfade envelope fadeIn=$fadeIn, early=$early late=$late", loud > .025 && loud > quiet * 1.8)
            }
        } finally { generated.forEach { it.delete() }; source.delete() }
    }

    @Test fun overlappingDissolveBlendsBothSourcesAndNestedClipsRestore() = kotlinx.coroutines.runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val files = mutableListOf<File>()
        fun image(color: Int): Clip {
            val file = File.createTempFile("solid-still", ".png", context.cacheDir).also(files::add)
            val bitmap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            try { file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } }
            finally { bitmap.recycle() }
            return readClip(context, Uri.fromFile(file)).copy(endMs = 1400)
        }
        try {
            val red = image(Color.RED)
            val blue = image(Color.BLUE)
            val pieces = makeDissolve(context, red, blue, 600)
            val blend = pieces[1]
            files += File(requireNotNull(Uri.parse(blend.source).path))
            assertEquals(2200L, pieces.sumOf { it.lengthMs })
            assertEquals(listOf(red.source, blue.source), blend.children.map { it.source })
            val sequence = renderGroup(context, pieces)
            files += File(requireNotNull(Uri.parse(sequence.source).path))
            val project = Project(title = "Nested cross-dissolve", clips = listOf(sequence))
            assertEquals(project, Projects(context).decodeLocal(Projects(context).document(project)))
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, Uri.parse(sequence.source))
                fun at(ms: Long): Int {
                    val bitmap = requireNotNull(reader.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST))
                    return try { bitmap.getPixel(bitmap.width / 2, bitmap.height / 2) } finally { bitmap.recycle() }
                }
                val before = at(600)
                val during = at(1100)
                val after = at(1550)
                assertTrue("Outgoing source absent: $before", Color.red(before) > 180 && Color.blue(before) < 60)
                assertTrue("Expected a two-source blend: $during", Color.red(during) > 60 && Color.blue(during) > 60 && Color.green(during) < 45)
                assertTrue("Incoming source absent: $after", Color.blue(after) > 180 && Color.red(after) < 60)
                assertEquals(2200.0, reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble(), 120.0)
            } finally { reader.release() }
        } finally { files.forEach { it.delete() } }
    }

    @Test fun remappedAudioAndVideoFollowTheSameEditedClock() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File.createTempFile("remap-source", ".mp4", context.cacheDir)
        val output = File(context.cacheDir, "remapped-${System.nanoTime()}.mp4")
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val clip = readClip(context, Uri.fromFile(source)).copy(style = ClipStyle(speed = .5f,
                speedPoints = listOf(SpeedPoint(500, 2f), SpeedPoint(1100, .8f, true)),
                motion = listOf(MotionPoint(0, Transform(opacity = 0f)), MotionPoint(490, Transform(opacity = 0f)),
                    MotionPoint(530, Transform()))))
            val project = Project(title = "Speed curve QA", clips = listOf(clip))
            assertEquals(project, Projects(context).decodeLocal(Projects(context).document(project)))
            assertTrue("Remapped preview is silent", measurePreview(project) > .008f)
            encode(project, output)
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(output.absolutePath)
                assertEquals(clip.lengthMs.toDouble(), reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble(), 130.0)
                fun peakAt(ms: Long): Int {
                    val frame = requireNotNull(reader.getFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST))
                    try {
                        var peak = 0
                        for (x in 0 until frame.width step 4) for (y in 0 until frame.height step 4) {
                            val pixel = frame.getPixel(x, y)
                            peak = maxOf(peak, Color.red(pixel), Color.green(pixel), Color.blue(pixel))
                        }
                        return peak
                    } finally { frame.recycle() }
                }
                assertTrue("Slow section ended too early", peakAt(780) < 28)
                assertTrue("Accelerated section did not become visible", peakAt(1250) > 140)
                assertTrue("Remapped MP4 audio is silent", measurePreview(Project(title = "Speed curve export QA",
                    clips = listOf(readClip(context, Uri.fromFile(output))))) > .008f)
            } finally { reader.release() }
        } finally { source.delete(); output.delete() }
    }

    @Test fun mixedStillsAndVideoExportWithFreezeAndSourceAudio() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File.createTempFile("still-source", ".mp4", context.cacheDir)
        val red = File.createTempFile("red-still", ".png", context.cacheDir)
        val out = File(context.cacheDir, "still-test-${System.nanoTime()}.mp4")
        var freezeFile: File? = null
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val bitmap = Bitmap.createBitmap(160, 90, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.RED)
            try { red.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { bitmap.recycle() }
            val intro = readClip(context, Uri.fromFile(red)).copy(endMs = 400)
            val video = readClip(context, Uri.fromFile(source)).copy(endMs = 1000)
            val (file, initial) = freezeFrame(context, video, 400)
            freezeFile = file
            val frozen = initial.copy(endMs = 500)
            val sequence = listOf(intro) + insertFreeze(video, 400, frozen)
            val project = Project(title = "Stills and original video", clips = sequence)
            assertEquals("image/png", intro.imageMime)
            assertEquals(listOf(400L, 400L, 500L, 600L), sequence.map { it.lengthMs })
            assertEquals(33L, adjacentFrame(context, sequence, 0, true))
            assertEquals(project, Projects(context).decodeLocal(Projects(context).document(project)))
            assertTrue("Preview lost the original audio", measurePreview(project) > .008f)
            encode(project, out)
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(out.absolutePath)
                val duration = reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
                assertEquals(1900.0, duration.toDouble(), 150.0)
                assertEquals("yes", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
                val start = requireNotNull(reader.getFrameAtTime(150000, MediaMetadataRetriever.OPTION_CLOSEST))
                val c = start.getPixel(start.width / 2, start.height / 2)
                start.recycle()
                assertTrue(Color.red(c) > 180 && Color.green(c) < 65 && Color.blue(c) < 65)
                val held = requireNotNull(reader.getFrameAtTime(950000, MediaMetadataRetriever.OPTION_CLOSEST))
                val expected = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                var error = 0L
                var count = 0
                for (y in 4 until held.height step 8) for (x in 4 until held.width step 8) {
                    val a = held.getPixel(x,y)
                    val b = expected.getPixel(x * expected.width / held.width, y * expected.height / held.height)
                    error += kotlin.math.abs(Color.red(a) - Color.red(b)) + kotlin.math.abs(Color.green(a) - Color.green(b)) +
                        kotlin.math.abs(Color.blue(a) - Color.blue(b))
                    count++
                }
                held.recycle(); expected.recycle()
                assertTrue("Frozen frame exceeded mean RGB tolerance", error / (count * 3) < 30)
            } finally { reader.release() }
        } finally { freezeFile?.delete(); red.delete(); source.delete(); out.delete() }
    }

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
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val raw = readClip(context, Uri.fromFile(source))
            val clip = raw.copy(style = ClipStyle(speed = 2f, gain = .8f, exit = TransitionEdge(CutTransition.DIP_BLACK, 250), motion = listOf(
                MotionPoint(0, Transform(opacity = 0f)), MotionPoint(650, Transform(opacity = 0f)),
                MotionPoint(900, Transform()), MotionPoint(1500, Transform()))))
            val profile = VideoOutput(height = 240, fpsLimit = 24, bitrate = 1000000, audioBitrate = 96000, audioSampleRate = 32000)
            val logo = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
            logo.eraseColor(Color.rgb(255, 0, 255))
            try { image.outputStream().use { assertTrue(logo.compress(Bitmap.CompressFormat.PNG, 100, it)) } } finally { logo.recycle() }
            val layers = listOf(VideoOverlay(Uri.fromFile(image).toString(), clip.lengthMs, left = true, bottom = true,
                inMs = 500, outMs = 800, imageMime = "image/png"))
            val project = Project(title = "Animation plane", clips = listOf(clip), videoOutput = profile, overlays = layers)
            val storage = Projects(context)
            try { storage.save(project); assertEquals(project, storage.list().single { it.id == project.id }) } finally { storage.delete(project) }
            encode(project, output)
            val audioReader = android.media.MediaExtractor()
            try {
                audioReader.setDataSource(output.absolutePath)
                val aac = (0 until audioReader.trackCount).map(audioReader::getTrackFormat).single {
                    it.getString(android.media.MediaFormat.KEY_MIME) == android.media.MediaFormat.MIMETYPE_AUDIO_AAC
                }
                assertEquals(32000,aac.getInteger(android.media.MediaFormat.KEY_SAMPLE_RATE))
            } finally { audioReader.release() }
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
            source.delete(); image.delete(); output.delete()
        }
    }
}
