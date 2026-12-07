package com.nexora.edits

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.junit.Assert.*

@RunWith(AndroidJUnit4::class)
class ProStudioFlowTest {
    @get:Rule val studio=createAndroidComposeRule<MainActivity>()
    @Test fun createAnimateRecoverAndReopenAnAssetProject() {
        fun tap(label:String){
            studio.onNode(hasText(label) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        }
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val store=Projects(context)
        val before=store.list().map{it.id}.toSet()
        try {
            tap("New Animation");tap("Add Circle");tap("Tools · Layers ▾");tap("Animate")
            studio.onNodeWithContentDescription("Motion preview").assertIsDisplayed()
            tap("Smooth");tap("Undo");tap("Redo")
            tap("Back")
            val saved=store.list().first {it.id !in before}
            assertEquals(2,saved.motion?.layers?.size)
            assertEquals(com.nexora.editing.Easing.Smooth,saved.motion!!.layers.last().keys.first().easing)
            studio.onNode(hasText(saved.title) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
            tap("Tools · Layers ▾");tap("Export")
            studio.onNodeWithText("Save GIF to gallery").assertIsEnabled()
            tap("Back")
            tap("Workspace");tap("Assets")
            studio.onNode(hasText("Search assets") and hasSetTextAction()).performTextInput("Celebration")
            tap("Use")
            studio.onNodeWithContentDescription("Motion preview").assertIsDisplayed()
            assertTrue(store.list().any{it.title=="Celebration" && it.motion?.layers?.first()?.text=="🎉"})
        } finally {store.list().filter {it.id !in before}.forEach(store::delete)}
    }
}
