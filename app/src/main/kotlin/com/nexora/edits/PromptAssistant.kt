package com.nexora.edits

import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal fun PromptAssistant(cloud: Cloud, prompt: String, enabled: Boolean, use: (String) -> Unit, report: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selected = it }
    fun request(uri: Uri?) {
        busy = true
        scope.launch {
            try {
                val jpeg = uri?.let { withContext(Dispatchers.IO) {
                    val image = decodePhoto(context, it, 512)
                    try {
                        val stream = ByteArrayOutputStream()
                        check(image.compress(Bitmap.CompressFormat.JPEG, 75, stream))
                        require(stream.size() <= 260_000) { "Choose a smaller reference image" }
                        Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
                    } finally { image.recycle() }
                } }
                result = cloud.assistPrompt(prompt, jpeg)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { report(e.message ?: "The assistant could not complete the request") }
            finally { busy = false }
        }
    }
    EditorActions {
        TextButton(onClick = { request(null) }, enabled = enabled && !busy && prompt.isNotBlank()) { Text("Enhance prompt") }
        TextButton(onClick = { picker.launch("image/*") }, enabled = enabled && !busy) { Text("Describe reference") }
    }
    if (busy) LinearProgressIndicator()
    selected?.let { uri ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text("Describe this reference?") },
            text = { Text("Send a 512-pixel preview and your prompt to the studio’s Gemini provider.") },
            confirmButton = { TextButton(onClick = { selected = null; request(uri) }) { Text("Send preview") } },
            dismissButton = { TextButton(onClick = { selected = null }) { Text("Cancel") } })
    }
    if (result.isNotBlank()) AlertDialog(onDismissRequest = { result = "" }, title = { Text("Suggested prompt") },
        text = { Text(result) }, confirmButton = { TextButton(onClick = { use(result); result = "" }) { Text("Use prompt") } },
        dismissButton = { TextButton(onClick = { result = "" }) { Text("Discard") } })
}
