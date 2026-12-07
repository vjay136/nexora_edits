package com.nexora.edits

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class VideoCompactTest {
    @get:Rule val ui = createComposeRule()

    @Test fun frameControlsSupportTypedValuesAndReset() {
        val frame = mutableStateOf(com.nexora.editing.ClipFrame())
        ui.setContent { MaterialTheme(colorScheme = StudioColors) { Column(Modifier.width(320.dp)) { VideoFramingPanel(frame.value) { frame.value = it } } } }
        ui.onNode(hasText("1:1") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        ui.onNodeWithContentDescription("Enter Zoom").performSemanticsAction(SemanticsActions.OnClick)
        ui.onNode(hasText("Value") and hasSetTextAction()).performTextReplacement("27")
        ui.onNode(hasText("Apply") and hasClickAction()).assertIsNotEnabled()
        ui.onNode(hasText("Value") and hasSetTextAction()).performTextReplacement("1.75")
        ui.onNode(hasText("Apply") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        ui.runOnIdle { assertEquals(1.75f, frame.value.zoom); assertEquals(com.nexora.editing.FrameAspect.SQUARE, frame.value.aspect) }
        ui.onNode(hasText("Reset framing") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        ui.runOnIdle { assertEquals(com.nexora.editing.ClipFrame(), frame.value) }
    }

    @Test fun compactTransportToolDirectoryAndPreciseTrimsRemainReachable() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val ctx = instrumentation.targetContext
        val file = File.createTempFile("compact-timeline", ".mp4", ctx.cacheDir)
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
            val clip = readClip(ctx, Uri.fromFile(file))
            val project = mutableStateOf(Project(title = "Compact QA", clips = listOf(clip)))
            ui.setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 1.25f)) {
                    MaterialTheme(colorScheme = StudioColors) { Surface(Modifier.width(320.dp).height(590.dp).systemBarsPadding()) {
                        VideoStudio(project.value, false, false, Modifier.fillMaxSize(), { project.value = it }, {}, {}, {}, {}, {})
                    } }
                }
            }
            fun action(name: String) = ui.onNode((hasText(name) or hasContentDescription(name)) and hasClickAction())
                .performSemanticsAction(SemanticsActions.OnClick)
            val monitor = ui.onNodeWithTag("video-preview")
            val originalTop = monitor.fetchSemanticsNode().boundsInRoot.top
            val density = ctx.resources.displayMetrics.density
            for (label in listOf("Previous frame", "Next frame")) {
                assertTrue("$label target is too small", ui.onNodeWithContentDescription(label).fetchSemanticsNode().boundsInRoot.width >= 48 * density - 1)
            }
            assertTrue("Scrub lane is too narrow", ui.onNodeWithTag("video-scrubber").fetchSemanticsNode().boundsInRoot.width >= 165 * density)
            ui.onNodeWithTag("video-timecode").performClick()
            ui.onNode(hasText("Timeline position · ms") and hasSetTextAction()).performTextReplacement("700")
            action("Seek")
            action("Exact trim")
            ui.onNode(hasText("Source in · ms") and hasSetTextAction()).performTextReplacement("200")
            ui.onNode(hasText("Source out · ms") and hasSetTextAction()).performTextReplacement("1200")
            action("Apply")
            ui.runOnIdle { assertEquals(200L, project.value.clips.single().startMs); assertEquals(1200L, project.value.clips.single().endMs) }
            action("Slip source")
            ui.onNode(hasText("Source offset · ms") and hasSetTextAction()).performTextReplacement("-100")
            action("Apply")
            ui.runOnIdle { assertEquals(100L, project.value.clips.single().startMs); assertEquals(1000L, project.value.clips.single().lengthMs) }
            ui.onNodeWithTag("video-tools-menu").performClick()
            ui.onNodeWithTag("video-tool-Timing").performClick()
            ui.onNodeWithText("Time remapping").assertExists()
            ui.waitUntil(5000) { kotlin.math.abs(monitor.fetchSemanticsNode().boundsInRoot.top - originalTop) <= 2f }
            monitor.assertIsDisplayed()
            ui.onNodeWithTag("video-timeline").assertIsDisplayed()
            captureStudioScreen("video-compact")
        } finally { file.delete() }
    }
}
