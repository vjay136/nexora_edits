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

    @Test fun homeNavigationAndAccountValidation() {
        studio.onNodeWithText("New Photo").assertHasClickAction()
        studio.onNodeWithText("New Video").assertHasClickAction()
        captureStudioScreen("studio-home")
        studio.onNodeWithText("Projects").performClick()
        studio.onNodeWithText("AI").performClick()
        studio.onNodeWithText("Edit photo").performClick()
        studio.onNodeWithText("Photo edit assistant").assertIsDisplayed()
        studio.onNodeWithText("Account").performClick()
        studio.onNodeWithText("Create account").performClick()
        studio.onNode(hasText("Create account") and hasClickAction()).assertIsNotEnabled()
        studio.onNodeWithText("Back to sign in").performClick()
        studio.onNodeWithText("Forgot password?").performClick()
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

