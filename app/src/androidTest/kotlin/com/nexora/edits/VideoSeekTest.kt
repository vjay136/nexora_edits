@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VideoSeekTest {
    @get:Rule val ui = createComposeRule()

    @Test fun scrubPresentsIntermediateFrameThenFrameStepUsesSourceTimestamps() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("scrub", ".mp4", context.cacheDir)
        instrumentation.context.assets.open("timeline.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
        val clip = readClip(context, Uri.fromFile(file))
        val project = Project(title = "Transport QA", clips = listOf(clip))
        val meter = PreviewMeter()
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = previewPlayer(context, project, meter) as ExoPlayer
        }
        try {
            ui.setContent {
                Column(Modifier.fillMaxWidth()) {
                    AndroidView(factory = { PlayerView(it).apply { useController = false; this.player = player } },
                        modifier = Modifier.fillMaxWidth().height(160.dp))
                    VideoTransport(player, meter, listOf(clip))
                }
            }
            fun awaitFrame(label: String, timeout: Long = 8000L, condition: () -> Boolean) {
                try {
                    ui.waitUntil(timeout, condition)
                } catch (error: androidx.compose.ui.test.ComposeTimeoutException) {
                    val position = ui.runOnIdle { player.currentPosition }
                    throw AssertionError("$label: player=$position ms, displayed=${meter.displayedFrameUs} us, ${meter.lastStep}", error)
                }
            }
            ui.runOnIdle { player.prepare() }
            awaitFrame("first frame", 15_000) { meter.displayedFrameUs >= 0L }
            val initialFrame = meter.displayedFrameUs
            val scrubber = ui.onNodeWithTag("video-scrubber")
            scrubber.performTouchInput {
                down(Offset(2f, centerY))
                moveTo(Offset(width * .22f, centerY), delayMillis = 100)
                moveTo(Offset(width * .60f, centerY), delayMillis = 160)
            }
            // Finger remains down. A timestamp from the video renderer proves an actual decoded
            // frame reached the surface before the gesture finished.
            awaitFrame("drag changed player position") { ui.runOnIdle { player.currentPosition } > 500L }
            awaitFrame("intermediate drag frame") { meter.displayedFrameUs > initialFrame + 400_000 }
            scrubber.performTouchInput { moveTo(Offset(width * .72f, centerY), delayMillis = 120); up() }
            awaitFrame("released drag frame") { meter.displayedFrameUs >= initialFrame + 1_400_000 }
            val originUs = meter.displayedFrameUs
            val expected = requireNotNull(adjacentFrame(context, listOf(clip), originUs / 1000, true)) {
                "No next frame after decoded PTS $originUs us in ${clip.durationMs} ms source; first=$initialFrame us"
            }
            ui.onNodeWithContentDescription("Next frame").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            awaitFrame("next frame after $originUs, expected $expected ms") { meter.displayedFrameUs > originUs + 20_000 }
            val actualUs = meter.displayedFrameUs
            assertTrue("Next frame PTS $actualUs, expected $expected ms", kotlin.math.abs(actualUs / 1000 - expected) <= 1)
            assertTrue("24 fps frame interval", actualUs - originUs in 40_000L..43_000L)
            ui.onNodeWithContentDescription("Previous frame").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            awaitFrame("previous frame, expected $originUs us") { kotlin.math.abs(meter.displayedFrameUs - originUs) < 1000L }
        } finally {
            instrumentation.runOnMainSync { player.release() }
            file.delete()
        }
    }
}
