package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.LinearGradient
import android.graphics.Shader
import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Surface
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
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val canvas = Canvas(bitmap)
        paint.shader = LinearGradient(0f,0f,0f,80f,Color.rgb(31,50,82),Color.rgb(247,170,126),Shader.TileMode.CLAMP)
        canvas.drawRect(0f,0f,120f,80f,paint)
        paint.shader = null
        paint.color = Color.rgb(255,220,166)
        canvas.drawCircle(82f,34f,15f,paint)
        paint.color = Color.rgb(47,66,81)
        canvas.drawOval(-34f,50f,125f,119f,paint)
        paint.color = Color.rgb(28,44,54)
        canvas.drawOval(29f,56f,167f,110f,paint)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val history = History(Project(title = "Control QA", photo = Uri.fromFile(file)))
        val project = mutableStateOf(history.current)
        var galleryUri: Uri? = null
        var error: String? = null
        try {
            ui.setContent {
                MaterialTheme(colorScheme = StudioColors) {
                    Surface(Modifier.fillMaxSize().systemBarsPadding()) {
                        PhotoStudio(project.value, history.canUndo, history.canRedo, remember { Cloud(context) },
                            Modifier.fillMaxWidth(), { project.value = history.commit(it) },
                            { project.value = history.undo() }, { project.value = history.redo() },
                            { galleryUri = it }, { error = it })
                    }
                }
            }
            fun click(text: String) {
                ui.onNode((hasText(text) or hasContentDescription(text)) and hasClickAction()).assertIsEnabled()
                    .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            }
            val monitor = ui.onNodeWithTag("photo-monitor")
            val initialBounds = monitor.fetchSemanticsNode().boundsInRoot
            ui.waitUntil(8_000) { ui.onAllNodesWithContentDescription("Photo preview").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription("Photo preview").performTouchInput { doubleClick() }
            click("Fit")
            click("Histogram")
            click("Compare original")
            ui.onNodeWithText("Original").assertIsDisplayed()
            click("Compare original")
            captureStudioScreen("photo-workspace")
            click("Pro grade")
            click("Enter Exposure EV value")
            ui.onNode(hasText("Value") and hasSetTextAction()).performTextReplacement("0.75")
            click("Apply value")
            ui.runOnIdle { assertEquals(.75f,project.value.adjustments.grade.exposure,0.0001f) }
            click("Reset Exposure EV")
            ui.runOnIdle {assertEquals(0f,project.value.adjustments.grade.exposure,.0001f)}
            click("Undo")
            click("Undo")
            ui.runOnIdle { assertEquals(0f,project.value.adjustments.grade.exposure,0.0001f) }
            click("Primaries")
            click("Gamma")
            click("Enter Gamma value")
            ui.onNode(hasText("Value") and hasSetTextAction()).performTextReplacement("1.25")
            click("Apply value")
            ui.runOnIdle {assertEquals(1.25f,project.value.adjustments.grade.primaries.gamma,.001f)}
            click("Color wheels")
            click("Midtones")
            ui.onNodeWithTag("Tonal color wheel").performScrollTo().performTouchInput {
                click(center+androidx.compose.ui.geometry.Offset(height*.18f,0f))
            }
            ui.runOnIdle {assertTrue(project.value.adjustments.grade.primaries.mid.strength>.2f)}
            ui.onNodeWithText("Midtones").performScrollTo()
            ui.onRoot().captureToImage()
            captureStudioScreen("photo-color-wheels")
            click("Retouch")
            val brushCanvas=ui.onNodeWithTag("Retouch source canvas")
            brushCanvas.performTouchInput { swipe(center,center+androidx.compose.ui.geometry.Offset(15f,0f)) }
            ui.runOnIdle {
                val stroke=project.value.adjustments.retouch.single()
                assertEquals(.5f,stroke.points.first().x,.02f)
                assertEquals(.5f,stroke.points.first().y,.02f)
                assertTrue(stroke.points.last().x > stroke.points.first().x)
            }
            click("Undo")
            ui.runOnIdle { assertTrue(project.value.adjustments.retouch.isEmpty()) }
            click("Redo")
            click("Clone")
            brushCanvas.performTouchInput { click(center) }
            ui.runOnIdle { assertEquals(1,project.value.adjustments.retouch.size) }
            brushCanvas.performTouchInput { click(center+androidx.compose.ui.geometry.Offset(10f,0f)) }
            ui.runOnIdle { assertEquals(.5f,project.value.adjustments.retouch.last().anchor!!.x,.02f) }
            click("Erase")
            brushCanvas.performTouchInput {swipe(center,center+androidx.compose.ui.geometry.Offset(12f,0f))}
            ui.runOnIdle { assertEquals(com.nexora.editing.BrushMode.Erase, project.value.adjustments.retouch.last().mode) }
            click("Restore")
            brushCanvas.performTouchInput {click(center)}
            ui.runOnIdle { assertEquals(com.nexora.editing.BrushMode.Restore,project.value.adjustments.retouch.last().mode) }
            click("Undo")
            ui.runOnIdle { assertEquals(com.nexora.editing.BrushMode.Erase,project.value.adjustments.retouch.last().mode) }
            click("Red-eye")
            brushCanvas.performTouchInput {click(center)}
            ui.runOnIdle {assertEquals(com.nexora.editing.BrushMode.RedEye,project.value.adjustments.retouch.last().mode)}
            click("Transform")
            click("Rotate 90°")
            ui.runOnIdle { assertEquals(90, project.value.adjustments.rotation) }
            click("Undo")
            ui.runOnIdle { assertEquals(0, project.value.adjustments.rotation) }
            click("Redo")
            click("Layers")
            click("Effects")
            click("Color effects")
            click("Sepia")
            ui.runOnIdle {assertEquals(.85f,project.value.adjustments.raster.sepia,.001f)}
            ui.onNodeWithText("Sepia").performScrollTo()
            ui.onRoot().captureToImage()
            captureStudioScreen("photo-effect-looks")
            click("Chroma key")
            click("Green")
            click("White")
            ui.runOnIdle {
                assertEquals("Green",project.value.adjustments.raster.key)
                assertEquals("White",project.value.adjustments.raster.background)
            }
            click("Reset photo effects")
            ui.runOnIdle {assertEquals(com.nexora.editing.PhotoRaster(),project.value.adjustments.raster)}
            click("Layers")
            click("Add Circle")
            click("Violet")
            click("Sample layer color")
            ui.onNodeWithTag("Eyedropper image").performTouchInput {click(center)}
            ui.onNodeWithText("ARGB ",substring=true).assertIsDisplayed()
            click("Use color and alpha")
            click("Paint layer mask")
            ui.onNodeWithTag("Layer mask canvas").performTouchInput {click(center)}
            ui.runOnIdle {
                val stroke=project.value.adjustments.layers.single().mask.single()
                assertEquals(com.nexora.editing.BrushMode.Erase,stroke.stroke.mode)
                assertEquals(.5f,stroke.stroke.points.first().x,.02f)
            }
            click("Done masking")
            click("Clear layer mask")
            ui.runOnIdle {assertTrue(project.value.adjustments.layers.single().mask.isEmpty())}
            click("Add Rectangle")
            click("Clip to layer below")
            ui.runOnIdle {assertTrue(project.value.adjustments.layers.last().clipToBelow)}
            click("Clip to layer below")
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
            ui.onNode(hasText("Layer text") and hasSetTextAction()).performScrollTo().performTextReplacement("Nexora\nEdits")
            click("Save text")
            click("Neon")
            ui.runOnIdle {
                val preset=project.value.adjustments.layers.last()
                assertEquals("Nexora\nEdits",preset.text)
                assertTrue(preset.gradient && preset.shadow && preset.outline>0)
            }
            ui.onNodeWithText("Neon").performScrollTo()
            ui.onRoot().captureToImage()
            captureStudioScreen("photo-typography-presets")
            click("Minimal")
            click("Align right")
            click("Italic")
            click("Text shadow")
            click("Gradient fill")
            click("Curved text")
            click("Underline")
            click("Strikethrough")
            click("Text highlight")
            ui.runOnIdle {
                val text=project.value.adjustments.layers.last()
                assertEquals("Nexora\nEdits", text.text)
                assertEquals("Right",text.textAlign)
                assertEquals("Italic",text.textStyle)
                assertTrue(text.shadow && text.gradient)
                assertEquals("Curved",text.textPath)
                assertTrue(text.highlight && text.strike && text.underline)
            }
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
