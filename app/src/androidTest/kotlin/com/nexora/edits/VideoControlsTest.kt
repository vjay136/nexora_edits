package com.nexora.edits

import android.net.Uri
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.History
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class VideoControlsTest {
    @get:Rule val ui = createComposeRule()

    @Test fun freezingASelectedFrameSupportsTypedDurationAndUndo() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val file = File.createTempFile("freeze-ui", ".mp4", context.cacheDir)
        var cached: File? = null
        try {
            instrumentation.context.assets.open("timeline.mp4").use { input -> file.outputStream().use { input.copyTo(it) } }
            val history = History(Project(title = "Freeze UI", clips = listOf(readClip(context, Uri.fromFile(file)))))
            val state = mutableStateOf(history.current)
            ui.setContent {
                MaterialTheme { Surface(Modifier.fillMaxSize().systemBarsPadding()) {
                    VideoStudio(state.value, history.canUndo, history.canRedo, Modifier.fillMaxWidth(),
                        { state.value = history.commit(it) }, { state.value = history.undo() },
                        { state.value = history.redo() }, {}, {}, {})
                } }
            }
            fun action(label: String) = ui.onNode((hasText(label) or hasContentDescription(label)) and hasClickAction())
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            val tile = ui.onNodeWithTag("video-clip-0")
            val before = tile.fetchSemanticsNode().boundsInRoot.width
            tile.performTouchInput {
                swipe(Offset(width * .1f, center.y), Offset(width * .55f, center.y), 350)
            }
            ui.runOnIdle { assertTrue("Left trim handle did not edit the source", state.value.clips.first().startMs > 0) }
            action("Undo")
            ui.onNodeWithTag("video-timeline").performTouchInput {
                pinch(Offset(width * .4f, center.y), Offset(width * .2f, center.y),
                    Offset(width * .6f, center.y), Offset(width * .8f, center.y))
            }
            assertTrue("Pinch did not zoom the timeline", tile.fetchSemanticsNode().boundsInRoot.width > before * 1.4f)
            action("Freeze source frame")
            ui.waitUntil(15000) { state.value.clips.any { it.imageMime == "image/png" } }
            ui.runOnIdle { cached = File(requireNotNull(Uri.parse(state.value.clips.first { it.imageMime != null }.source).path)) }
            ui.onNode(hasText("Still duration · seconds") and hasSetTextAction()).performScrollTo().performTextReplacement("1.25")
            action("Set still duration")
            ui.runOnIdle { assertEquals(1250L, state.value.clips.first { it.imageMime != null }.lengthMs) }
            action("Undo")
            ui.runOnIdle { assertEquals(2000L, state.value.clips.first { it.imageMime != null }.lengthMs) }
            action("Undo")
            ui.runOnIdle { assertEquals(1, state.value.clips.size); assertNull(state.value.clips.first().imageMime) }
        } finally { cached?.delete(); file.delete() }
    }

    @Test fun speedPointsCanBeAddedUpdatedSoughtAndRemoved() {
        val state = mutableStateOf(com.nexora.editing.Clip("test", 2000))
        var seek = -1L
        val position = 500L
        ui.setContent { MaterialTheme { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            VideoSpeedPanel(state.value, { position }, { seek = it }, { state.value = it })
        } } }
        fun click(label: String) = ui.onNode((hasText(label) or hasContentDescription(label)) and hasClickAction())
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        click("Set speed at playhead")
        ui.runOnIdle { assertEquals(1250L, state.value.lengthMs) }
        click("500 ms · 2.0×")
        ui.runOnIdle { assertEquals(500L, seek) }
        click("Ramp from previous")
        ui.onNode(hasText("Target speed · 0.1–10×") and hasSetTextAction()).performTextReplacement("1.5")
        click("Update speed point")
        ui.runOnIdle { assertEquals(1.5f, state.value.style.speedPoints.single().rate); assertTrue(state.value.style.speedPoints.single().rampIn) }
        click("Remove speed point")
        ui.runOnIdle { assertEquals(2000L, state.value.lengthMs); assertTrue(state.value.style.speedPoints.isEmpty()) }
    }

    @Test fun overlayOrderingVisibilityAndLockAreEditable() {
        val upper = VideoOverlay("upper", 500, name = "Upper")
        val lower = VideoOverlay("lower", 900, name = "Lower")
        val state = mutableStateOf(listOf(upper, lower))
        ui.setContent { MaterialTheme { androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            VideoLayersPanel(state.value, 1000, { _, _ -> }, { state.value = it })
        } } }
        fun click(label: String) { ui.onNode((hasText(label) or hasContentDescription(label)) and hasClickAction())
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) }
        click("Visible")
        ui.runOnIdle { assertFalse(state.value[0].visible) }
        click("Locked")
        ui.onNodeWithText("Send backward").assertDoesNotExist()
        click("Locked")
        click("Send backward")
        ui.runOnIdle { assertEquals(listOf("Lower", "Upper"), state.value.map { it.name }) }
        click("Free position")
        ui.onNodeWithTag("overlay-position").performScrollTo().performTouchInput { click(Offset(width * .25f, height * .75f)) }
        ui.runOnIdle { assertEquals(.25f, state.value[1].centerX, .02f); assertEquals(.75f, state.value[1].centerY, .02f) }
        click("Stacked")
        ui.runOnIdle { assertEquals(LayerPlacement.STACK, state.value[1].placement) }
        click("Move down")
        ui.runOnIdle { assertTrue(state.value[1].bottom) }
        click("Remove overlay")
        ui.runOnIdle { assertEquals(listOf(lower), state.value) }
    }

    @Test fun timelineControlsAndTitleAnimationPersistToProject() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val source = File.createTempFile("video-controls", ".mp4", context.cacheDir)
        instrumentation.context.assets.open("timeline.mp4").use { stream ->
            source.outputStream().use { stream.copyTo(it) }
        }
        val clip = readClip(context, Uri.fromFile(source))
        val history = History(Project(title = "Timeline QA", clips = listOf(clip)))
        val state = mutableStateOf(history.current)
        var mediaPickerOpened = false
        try {
            ui.setContent {
                MaterialTheme(colorScheme = StudioColors) {
                    Surface(Modifier.fillMaxSize().systemBarsPadding()) {
                        VideoStudio(state.value, history.canUndo, history.canRedo, Modifier.fillMaxWidth(),
                            { state.value = history.commit(it) }, { state.value = history.undo() },
                            { state.value = history.redo() }, { mediaPickerOpened = true }, {}, {})
                    }
                }
            }
            fun click(label: String) {
                if (label in setOf("Cut","Color","Motion","Titles","Audio","Overlay","AI","Timing","Transitions","Markers","Sequence","Frame")) {
                    ui.onNodeWithTag("video-tools-menu").performClick()
                    ui.onNodeWithTag("video-tool-$label").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
                    return
                }
                ui.onNode((hasText(label) or hasContentDescription(label)) and hasClickAction()).assertIsEnabled()
                    .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            }
            click("Play")
            captureStudioScreen("video-workspace") { bitmap ->
                var colored = 0
                for (x in bitmap.width / 5 until bitmap.width * 4 / 5 step 15) {
                    for (y in bitmap.height / 10 until bitmap.height / 4 step 15) {
                        val pixel = bitmap.getPixel(x, y)
                        val r = android.graphics.Color.red(pixel)
                        val g = android.graphics.Color.green(pixel)
                        val b = android.graphics.Color.blue(pixel)
                        if (maxOf(r, g, b) - minOf(r, g, b) > 75) colored++
                    }
                }
                colored > 18
            }
            click("Add clips")
            ui.runOnIdle { assertTrue(mediaPickerOpened) }
            click("Duplicate")
            ui.runOnIdle { assertEquals(2, state.value.clips.size) }
            click("Clip 2")
            click("Audio")
            click("Mute audio")
            click("Color")
            click("Monochrome")
            click("Cut")
            click("Move earlier")
            ui.runOnIdle { assertTrue(state.value.clips[0].mute); assertEquals(0f, state.value.clips[0].saturation) }
            click("Transitions")
            click("Dip to black")
            ui.runOnIdle { assertEquals(state.value.clips[0].style.exit, state.value.clips[1].style.entrance) }
            click("Hard cut")
            click("Markers")
            click("Add marker")
            click("Cut")
            click("Copy clip")
            click("Paste clip")
            ui.runOnIdle { assertEquals(3, state.value.clips.size); assertEquals(1, state.value.clips[1].style.markers.size) }
            click("Undo")
            click("Clip 1")
            click("Motion")
            click("Add keyframe")
            ui.runOnIdle { assertEquals(1, state.value.clips.first().style.motion.size) }
            click("Delete keyframe")
            click("Export MP4")
            click("Cancel")
            click("Cut")
            click("Rotate clip 90°")
            click("Titles")
            ui.onNode(hasText("Clip title overlay") and hasSetTextAction()).performScrollTo().performTextInput("Intro")
            click("Save title")
            click("Fade")
            ui.runOnIdle {
                assertEquals("Fade", state.value.clips[0].titleAnimation)
                assertEquals("Intro", state.value.clips[0].title)
                assertEquals(90, state.value.clips[0].rotation)
            }
            ui.waitUntil(5000) {
                runCatching { ui.onNodeWithTag("video-preview").assertIsDisplayed() }.isSuccess
            }
            ui.onNodeWithTag("video-preview").assertIsDisplayed()
            ui.onNodeWithTag("video-timeline").assertIsDisplayed()
            click("Cut")
            click("Remove clip")
            ui.runOnIdle { assertEquals(1, state.value.clips.size) }
            click("Undo")
            ui.runOnIdle { assertEquals(2, state.value.clips.size) }
        } finally { source.delete() }
    }
}
