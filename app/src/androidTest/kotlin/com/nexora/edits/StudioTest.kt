package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nexora.editing.PhotoEdit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudioTest {
    @get:Rule val studio = createAndroidComposeRule<MainActivity>()

    @Test fun perspectiveAndMatteChangeGeometryAndKeepEditsAcrossReopen() {
        val source=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.RED)
        val frame=com.nexora.editing.PhotoCanvas(vertical=.2f,horizontal=.1f,ratio=1f,border=.1f,color=Color.BLUE)
        val points=floatArrayOf(24f,8f,96f,0f,120f,80f,0f,72f)
        correctPerspective(120,80,frame).mapPoints(points)
        assertArrayEquals(floatArrayOf(0f,0f,120f,0f,120f,80f,0f,80f),points,.01f)
        val proj=Project(title="Matte",adjustments=PhotoEdit(canvas=frame))
        val context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val store=Projects(context)
        val restored=store.decodeLocal(store.document(proj))
        assertEquals(frame,restored.adjustments.canvas)
        val output=renderPhoto(source,restored.adjustments)
        try {assertEquals(120,output.height);assertEquals(Color.BLUE,output.getPixel(3,3));assertEquals(Color.RED,output.getPixel(60,60))}
        finally {source.recycle();output.recycle()}
    }

    @Test fun pressureReducesPreviewResolutionWithoutChangingExportSettings() {
        val baseline=previewBudget(false,false,android.os.PowerManager.THERMAL_STATUS_NONE)
        val low=previewBudget(false,true,android.os.PowerManager.THERMAL_STATUS_NONE)
        val hot=previewBudget(false,false,android.os.PowerManager.THERMAL_STATUS_SEVERE)
        assertTrue(low.photoEdge<baseline.photoEdge && low.videoHeight<baseline.videoHeight)
        assertTrue(hot.photoEdge<low.photoEdge && hot.videoHeight<low.videoHeight)
        assertEquals(low,previewBudget(true,false,android.os.PowerManager.THERMAL_STATUS_NONE))
    }

    @Test fun workspaceTemplatesCreateAnEditableProject() {
        studio.onNodeWithText("Workspace").performClick()
        studio.onNodeWithText("Templates").performClick()
        studio.onNodeWithText("Motion templates").assertIsDisplayed()
        studio.onRoot().captureToImage()
        captureStudioScreen("motion-templates") { frame ->
            val cover=motionTemplates.first().scene.background
            (0 until frame.height step 12).any { y ->
                (0 until frame.width step 12).count { x->frame.getPixel(x,y)==cover }>=4
            }
        }
        studio.onNodeWithText("Opening title").performClick()
        studio.onNodeWithContentDescription("Motion preview").assertIsDisplayed()
        studio.onNodeWithText("Tools · Layers ▾").performClick()
        studio.onNodeWithText("Animate").performClick()
        studio.onNodeWithText("Keyframes · Text").assertExists()
        studio.onNodeWithContentDescription("Vertical position over time").performScrollTo().assertIsDisplayed()
        studio.onRoot().captureToImage()
        captureStudioScreen("motion-keyframes")
        studio.onNodeWithText("Back").performClick()
    }

    @Test fun exportCopyPreservesBytesAndShareGrantsReadOnlyAccess() = kotlinx.coroutines.runBlocking {
        val context=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val src=java.io.File.createTempFile("original",".png",context.cacheDir)
        val dst=java.io.File.createTempFile("copy",".png",context.cacheDir)
        try {
            val bytes=ByteArray(200000){(it%251).toByte()}
            src.writeBytes(bytes)
            val uri=android.net.Uri.fromFile(src)
            assertEquals(bytes.size.toLong(),copyExport(context,uri,android.net.Uri.fromFile(dst)))
            assertArrayEquals(bytes,dst.readBytes())
            val intent=shareExport(context,uri,"image/png")
            assertEquals(android.content.Intent.ACTION_SEND,intent.action)
            assertEquals(uri,intent.clipData!!.getItemAt(0).uri)
            assertEquals(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,intent.flags)
        } finally {src.delete();dst.delete()}
    }

    @Test fun createSheetOpensTemplatesAndTourReturnsHome() {
        studio.onNodeWithText("Create",substring=false).performClick()
        studio.onNode(hasText("New Video") and hasAnyAncestor(hasTestTag("project-creation-menu"))).performClick()
        studio.onNodeWithText("9:16").performScrollTo().performClick()
        studio.onNodeWithText("1080p").performScrollTo().performClick()
        studio.onNodeWithText("30 fps").performScrollTo().performClick()
        studio.onNodeWithText("9:16").assertIsSelected()
        captureStudioScreen("project-settings")
        studio.onNodeWithText("Cancel").performClick()
        studio.onNodeWithText("Create",substring=false).performClick()
        studio.onNodeWithText("Templates").performClick()
        studio.onNodeWithText("Motion templates").assertIsDisplayed()
        studio.onNodeWithText("Workspace").performClick()
        studio.onNodeWithText("Studio tour").performScrollTo().performClick()
        studio.onNodeWithText("Edit photo and video").assertIsDisplayed()
        studio.onNodeWithText("Next").performClick()
        studio.onNodeWithText("Next").performClick()
        studio.onNodeWithText("Open Studio").performClick()
        studio.onNodeWithText("New Photo").assertHasClickAction()
    }

    @Test fun homeNavigationAndAccountValidation() {
        studio.onNodeWithText("New Photo").assertHasClickAction()
        studio.onNodeWithText("New Video").assertHasClickAction()
        captureStudioScreen("studio-home")
        studio.onNodeWithText("Projects").performClick()
        studio.onNodeWithText("AI").performClick()
        studio.onNodeWithText("Edit photo").performClick()
        studio.onNodeWithText("Photo edit assistant").assertIsDisplayed()
        studio.onNodeWithText("Account").performClick()
        studio.onNodeWithText("Create account").performScrollTo().performClick()
        studio.onNode(hasText("Create account") and hasClickAction()).assertIsNotEnabled()
        studio.onNodeWithText("Back to sign in").performScrollTo().performClick()
        studio.onNodeWithText("Forgot password?").performScrollTo().performClick()
        studio.onNodeWithText("Send recovery code").assertIsNotEnabled()
    }

    @Test fun importButtonsLaunchDocumentPickerAndCancellationKeepsStudioOpen() {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val filter = android.content.IntentFilter(android.content.Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(android.content.Intent.CATEGORY_OPENABLE)
            addDataType("*/*")
        }
        val cancelled = android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_CANCELED, null)
        val monitor = instrumentation.addMonitor(filter, cancelled, true)
        try {
            studio.onNodeWithText("New Photo").performClick()
            studio.waitForIdle()
            assertEquals(1, monitor.hits)
            studio.onNodeWithText("New Video").performClick()
            studio.waitForIdle()
            assertEquals(2, monitor.hits)
            studio.onNodeWithText("New Photo").assertIsDisplayed()
        } finally { instrumentation.removeMonitor(monitor) }
    }

    @Test fun photoRotationAndColorMatchExpectedPixels() {
        val source = Bitmap.createBitmap(8, 4, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.RED)
        val result = renderPhoto(source, PhotoEdit(saturation = 0f, rotation = 90))
        assertEquals(4, result.width)
        assertEquals(8, result.height)
        val pixel = result.getPixel(1, 1)
        assertEquals(Color.red(pixel), Color.blue(pixel))
        assertEquals(Color.RED, source.getPixel(0, 0))
    }
}

