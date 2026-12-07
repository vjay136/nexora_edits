package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class WorkspaceLayoutTest {
    @get:Rule val ui=createComposeRule()
    @Test fun creationControlsReflowAtLargeFontAndStayClickable() {
        var clicked=""
        var scale by mutableFloatStateOf(1f)
        ui.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density,scale)){
                MaterialTheme(colorScheme=StudioColors) {
                    Box(Modifier.width(300.dp).testTag("width")) {
                        AdaptivePair({m->OutlinedButton({clicked="design"},m.heightIn(min=52.dp)){Text("New Design")}},
                            {m->OutlinedButton({clicked="motion"},m.heightIn(min=52.dp)){Text("New Animation")}})
                    }
                }
            }
        }
        fun rect(name:String)=ui.onNodeWithText(name).fetchSemanticsNode().boundsInRoot
        assertEquals(rect("New Design").top,rect("New Animation").top,1f)
        ui.runOnIdle {scale=1.65f}
        assertTrue(rect("New Animation").top>=rect("New Design").bottom)
        val container=ui.onNodeWithTag("width").fetchSemanticsNode().boundsInRoot
        for(name in listOf("New Design","New Animation")){
            assertTrue(rect(name).left>=container.left && rect(name).right<=container.right+1)
            ui.onNodeWithText(name).performClick()
        }
        ui.runOnIdle {assertEquals("motion",clicked)}
    }
}
