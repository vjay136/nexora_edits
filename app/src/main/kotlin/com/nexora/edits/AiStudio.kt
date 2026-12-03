package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AiStudio(model: StudioModel, modifier: Modifier, pick: () -> Unit, accountPage: () -> Unit, report: (String) -> Unit) {
    var tab by rememberSaveable { mutableStateOf("Generate") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var steps by rememberSaveable { mutableIntStateOf(4) }
    var account by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var available by remember { mutableStateOf(false) }
    var attached by remember { mutableStateOf(false) }
    var configure by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf("Checking provider…") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val cloud = model.cloud
    suspend fun refresh() {
        val reply = cloud.imageStatus()
        attached = reply.getBoolean("attached")
        available = reply.getBoolean("available")
        state = when {
            attached -> "Personal Workers AI account connected"
            available -> "Studio Workers AI account connected"
            else -> "Connect Workers AI to generate images."
        }
    }
    fun run(label: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        state = label
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state = e.message ?: "Request failed"; report(state) }
            finally { busy = false }
        }
    }
    LaunchedEffect(cloud) {
        if (cloud.session != null) {
            busy = true
            try { refresh() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state = e.message ?: "Provider status unavailable" }
            finally { busy = false }
        }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Heading("AI Studio")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Generate", "Edit photo").forEach { name ->
                FilterChip(selected = name == tab, onClick = { tab = name }, label = { Text(name) })
            }
        }
        if (tab == "Edit photo") {
            Heading("Photo edit assistant", "Preview adjustments, rotation, and captions before applying them.")
            Button(onClick = pick) { Text("Open a photo") }
            TextButton(onClick = accountPage) { Text("Gemini provider settings") }
        } else if (cloud.session == null) {
            Heading("Generate an image", "Sign in to connect a Workers AI account and create a photo project.")
            Button(onClick = accountPage) { Text("Sign in") }
        } else {
            Heading("Generate an image", "FLUX.1 Schnell")
            Text(state)
            OutlinedTextField(prompt, { prompt = it.take(2000) }, label = { Text("Describe your image") },
                modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = !busy)
            Text("Diffusion steps · $steps")
            Slider(value = steps.toFloat(), onValueChange = { steps = kotlin.math.round(it).toInt() },
                valueRange = 1f..8f, steps = 6, enabled = !busy)
            Button(enabled = !busy && available && prompt.isNotBlank(), onClick = {
                run("Generating image…") { model.generatePhoto(prompt.trim(), steps) }
            }) { Text("Generate and open project") }
            TextButton(enabled = !busy, onClick = { configure = !configure; key = "" }) {
                Text(if (configure) "Close provider settings" else "Configure image provider")
            }
            if (configure) {
                OutlinedTextField(account, { account = it.take(32) }, label = { Text("Cloudflare account ID") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy)
                OutlinedTextField(key, { key = it.take(180) }, label = { Text("Workers AI token") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth(), enabled = !busy)
                Button(enabled = !busy && account.matches(Regex("[a-f0-9]{32}")) && key.isNotBlank(), onClick = {
                    val supplied = key.trim()
                    key = ""
                    run("Checking token…") {
                        cloud.attachImageKey(account, supplied)
                        refresh()
                        configure = false
                    }
                }) { Text("Attach Workers AI token") }
                if (attached) TextButton(enabled = !busy, onClick = {
                    run("Removing token…") { cloud.removeImageKey(); refresh() }
                }) { Text("Remove Workers AI token") }
            }
            TextButton(enabled = !busy, onClick = { run("Checking provider…") { refresh() } }) { Text("Refresh status") }
        }
    }
}
