package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AccountManagement(cloud: Cloud, email: String, report: (String) -> Unit, deleted: () -> Unit) {
    var dialog by remember { mutableStateOf("") }
    var input by remember(dialog) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    TextButton(onClick = { dialog = "Change email" }) { Text("Change email") }
    TextButton(onClick = { dialog = "Delete cloud account" }) { Text("Delete cloud account") }
    if (dialog.isEmpty()) return
    val deleting = dialog == "Delete cloud account"
    val valid = if (deleting) input.isNotBlank() else
        android.util.Patterns.EMAIL_ADDRESS.matcher(input.trim()).matches() && !input.trim().equals(email, true)
    AlertDialog(onDismissRequest = { if (!busy) dialog = "" }, title = { Text(dialog) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (deleting) {
                    Text("Permanently delete your account and saved cloud projects. Enter your current password to confirm.")
                    OutlinedTextField(input, { input = it.take(128) }, enabled = !busy, singleLine = true,
                        label = { Text("Current password") }, visualTransformation = PasswordVisualTransformation())
                } else {
                    Text("Confirm the change using the verification links sent to your current and new email addresses.")
                    OutlinedTextField(input, { input = it.take(254) }, enabled = !busy, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), label = { Text("New email") })
                }
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { dialog = "" }) { Text("Cancel") } },
        confirmButton = {
            Button(enabled = valid && !busy, onClick = {
                busy = true
                scope.launch {
                    try {
                        if (deleting) {
                            cloud.deleteAccount(input)
                            deleted()
                            report("Cloud account deleted")
                        } else {
                            cloud.requestEmailChange(input.trim())
                            report("Check both inboxes to confirm your email change")
                        }
                        dialog = ""
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        report(e.message ?: "Account request failed")
                    } finally {
                        busy = false
                    }
                }
            }) { Text(if (deleting) "Delete permanently" else "Send verification") }
        })
}
