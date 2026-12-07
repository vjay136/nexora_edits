package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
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
class PhotoControlsTest {
    @get:Rule val ui = createComposeRule()

    @Test fun editHistoryLayersAndGalleryExport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("editor-control", ".png", context.cacheDir)
        val bitmap = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.CYAN)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val history = History(Project(title = "Control QA", photo = Uri.fromFile(file)))
        val project = mutableStateOf(history.current)
        var galleryUri: Uri? = null
        var error: String? = null
        try {
            ui.setContent {
                MaterialTheme {
                    PhotoStudio(project.value, history.canUndo, history.canRedo, remember { Cloud(context) },
                        Modifier.fillMaxWidth(), { project.value = history.commit(it) },
                        { project.value = history.undo() }, { project.value = history.redo() },
                        { galleryUri = it }, { error = it })
                }
            }
            fun click(text: String) {
                ui.onNode((hasText(text) or hasContentDescription(text)) and hasClickAction()).performScrollTo().assertIsEnabled()
                    .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            }
            val monitor = ui.onNodeWithTag("photo-monitor")
            val initialBounds = monitor.fetchSemanticsNode().boundsInRoot
            click("Transform")
            click("Rotate 90°")
            ui.runOnIdle { assertEquals(90, project.value.adjustments.rotation) }
            click("Undo")
            ui.runOnIdle { assertEquals(0, project.value.adjustments.rotation) }
            click("Redo")
            click("Layers")
            click("Add Circle")
            click("Violet")
            click("Add Rectangle")
            click("2 · Rectangle")
            ui.onNodeWithText("2 · Rectangle").assertIsSelected()
            click("Move backward")
            ui.runOnIdle {
                assertEquals(listOf("Rectangle", "Circle"), project.value.adjustments.layers.map { it.type })
            }
            assertEquals(initialBounds, monitor.fetchSemanticsNode().boundsInRoot)
            ui.onNodeWithContentDescription("Photo preview").assertIsDisplayed()
            click("Remove layer")
            ui.runOnIdle { assertEquals(1, project.value.adjustments.layers.size) }
            click("Add Text")
            ui.onNode(hasText("Layer text") and hasSetTextAction()).performScrollTo().performTextReplacement("Nexora")
            click("Save text")
            ui.runOnIdle { assertEquals("Nexora", project.value.adjustments.layers.last().text) }
            click("Export")
            click("PNG")
            click("Save to gallery")
            ui.waitUntil(15_000) { galleryUri != null || error != null }
            ui.runOnIdle {
                assertNull(error)
                val result = decodePhoto(context, requireNotNull(galleryUri), 256)
                assertEquals(80, result.width)
                assertEquals(120, result.height)
                result.recycle()
            }
        } finally {
            galleryUri?.let { context.contentResolver.delete(it, null, null) }
            file.delete()
        }
    }
}
