package com.nexora.edits

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ColorPickerTest {
    @get:Rule val ui=createComposeRule()

    @Test fun hslInputPreservesAlphaAndRejectsOutOfRangeValues() {
        var saved=0x80808080.toInt()
        ui.setContent { MaterialTheme(colorScheme=StudioColors) {ColorPickerButton(saved){saved=it}} }
        ui.onNodeWithText("Custom color").performClick()
        ui.onNodeWithContentDescription("Hue and saturation wheel").assertExists()
        ui.onNodeWithText("HSL").performClick()
        fun enter(name:String,value:String) = ui.onNode(hasText(name) and hasSetTextAction()).performScrollTo().performTextReplacement(value)
        enter("Hue degrees","400")
        ui.onNodeWithText("Apply HSL").assertIsNotEnabled()
        enter("Hue degrees","240");enter("Saturation percent","100");enter("Lightness percent","50")
        ui.onNodeWithText("Apply HSL").performScrollTo().performClick()
        ui.onNodeWithText("Use color").performClick()
        ui.runOnIdle { assertEquals(0x800000ff.toInt(),saved) }
    }
}
