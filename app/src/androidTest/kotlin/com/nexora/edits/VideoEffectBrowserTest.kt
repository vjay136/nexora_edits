package com.nexora.edits

import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.StudioEffect
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class VideoEffectBrowserTest {
    @get:Rule val ui = createComposeRule()

    @Test fun effectLibraryShowsRenderedSourceAndAppliesSelectedShader() {
        val test = InstrumentationRegistry.getInstrumentation()
        val source = File.createTempFile("effects-browser", ".mp4", test.targetContext.cacheDir)
        try {
            test.context.assets.open("timeline.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
            val clip = readClip(test.targetContext, Uri.fromFile(source))
            val previews = renderEffectThumbnails(test.targetContext, clip) {}
            try {
                assertEquals(StudioEffect.names.toSet(), previews.keys)
                assertFalse(previews.getValue("Golden hour").sameAs(previews.getValue("Blue hour")))
            } finally { previews.values.forEach { it.recycle() } }
            var selected = ""
            ui.setContent { MaterialTheme(colorScheme = StudioColors) { VideoEffectBrowser(clip, {}) { selected = it } } }
            ui.waitUntil(15000) { ui.onAllNodesWithTag("effect-preview-Sharpen", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            captureStudioScreen("video-effects")
            ui.onNodeWithText("Film").performScrollTo().performClick()
            ui.onNodeWithText("Old film").assertExists()
            ui.onNodeWithText("Find an effect").performTextInput("grain")
            ui.onNodeWithText("Film grain").performClick()
            ui.runOnIdle { assertEquals("Film grain", selected) }
        } finally { source.delete() }
    }
}
