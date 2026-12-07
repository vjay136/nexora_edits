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
import java.util.concurrent.atomic.AtomicLong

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
        val frames = AtomicLong(-1)
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player = previewPlayer(context, project, meter) as ExoPlayer
            player.setVideoFrameMetadataListener { pts, _, _, _ -> frames.set(pts) }
        }
        try {
            ui.setContent {
                Column(Modifier.fillMaxWidth()) {
                    AndroidView(factory = { PlayerView(it).apply { useController = false; this.player = player } },
                        modifier = Modifier.fillMaxWidth().height(160.dp))
                    VideoTransport(player, meter, listOf(clip))
                }
            }
            ui.runOnIdle { player.prepare() }
            ui.waitUntil(15_000) { frames.get() >= 0L }
            val initialFrame = frames.get()
            val scrubber = ui.onNodeWithTag("video-scrubber")
            scrubber.performTouchInput {
                down(Offset(2f, centerY))
                moveTo(Offset(width * .22f, centerY), delayMillis = 100)
                moveTo(Offset(width * .60f, centerY), delayMillis = 160)
            }
            // Finger remains down. A timestamp from the video renderer proves an actual decoded
            // frame reached the surface before the gesture finished.
            ui.waitUntil(8_000) { ui.runOnIdle { player.currentPosition } > 500L }
            ui.waitUntil(8_000) { frames.get() > initialFrame + 400_000 }
            scrubber.performTouchInput { moveTo(Offset(width * .72f, centerY), delayMillis = 120); up() }
            ui.waitUntil(8_000) { frames.get() > initialFrame + 1_100_000 }
            val origin = ui.runOnIdle { player.currentPosition }
            val expected = requireNotNull(adjacentFrame(context, listOf(clip), origin, true))
            ui.onNodeWithContentDescription("Next frame").performClick()
            ui.waitUntil(8_000) { ui.runOnIdle { player.currentPosition == expected } }
            val previous = requireNotNull(adjacentFrame(context, listOf(clip), expected, false))
            ui.onNodeWithContentDescription("Previous frame").performClick()
            ui.waitUntil(8_000) { ui.runOnIdle { player.currentPosition == previous } }
            assertTrue("24 fps step duration", expected - previous in 40L..43L)
        } finally {
            instrumentation.runOnMainSync { player.release() }
            file.delete()
        }
    }
}
