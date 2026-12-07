package com.nexora.edits

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class AccountLayoutTest {
    @get:Rule val ui = createComposeRule()

    @Test fun compactAccountFormKeepsCredentialsAndRecoveryActionsReachable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ui.setContent {
            MaterialTheme(colorScheme = StudioColors) {
                Surface { AccountScreen(Cloud(context), Modifier.width(320.dp).fillMaxHeight()) {} }
            }
        }
        fun action(label:String) = ui.onNode(hasText(label) and hasClickAction())
        action("Sign in").assertIsNotEnabled()
        ui.onNode(hasText("Email") and hasSetTextAction()).performTextInput("artist@example.org")
        ui.onNode(hasText("Password") and hasSetTextAction()).performTextInput("draft-password")
        action("Sign in").assertIsEnabled()
        action("Show").performScrollTo().performClick()
        action("Hide").assertIsDisplayed()
        action("Forgot password?").performScrollTo().performClick()
        action("Send recovery code").assertIsEnabled()
        action("Back to sign in").performScrollTo().performClick()
        action("Create account").performScrollTo().performClick()
        action("Create account").assertIsNotEnabled()
    }
}
