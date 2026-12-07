package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nexora.editing.PhotoEdit
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoResponsiveTest {
    @get:Rule val ui=createComposeRule()

    @Test fun narrowInspectorWrapsModesAndAllowsPreciseValueEntry() {
        val state=mutableStateOf(PhotoEdit())
        ui.setContent {
            MaterialTheme {
                Column(Modifier.width(240.dp).fillMaxHeight().testTag("compact inspector").verticalScroll(rememberScrollState())) {
                    PhotoEffectsPanel(state.value,{state.value=it},{state.value=it})
                }
            }
        }
        val detail=ui.onNodeWithText("Detail").fetchSemanticsNode().boundsInRoot
        val chroma=ui.onNodeWithText("Chroma key").fetchSemanticsNode().boundsInRoot
        assertTrue(chroma.top>detail.top)
        val entry=ui.onNodeWithContentDescription("Enter Edge-preserving denoise (%) value")
        entry.performScrollTo().assertIsDisplayed().performClick()
        ui.onNode(hasText("Value") and hasSetTextAction()).performTextReplacement("65")
        ui.onNodeWithText("Apply value").performClick()
        ui.runOnIdle {assertEquals(.65f,state.value.raster.denoise,.001f)}
        val control=ui.onNodeWithContentDescription("Edge-preserving denoise (%) slider")
        control.performScrollTo().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) {it(43.37f)}
        ui.runOnIdle {assertEquals(.43f,state.value.raster.denoise,.001f)}
    }
}
