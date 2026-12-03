package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun ProviderSettings(cloud: Cloud, report: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("gemini-3.5-flash-lite") }
    var status by remember { mutableStateOf("Checking provider…") }
    var attached by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(true) }
    suspend fun refresh() {
        val result = cloud.providerStatus()
        attached = result.getBoolean("attached")
        model = result.getString("model")
        status = when {
            attached -> "Personal key attached · $model"
            result.getBoolean("available") -> "Studio provider available · $model"
            else -> "Attach a Gemini API key to use the photo assistant."
        }
    }
    fun update(action: suspend () -> Unit) {
        busy = true
        scope.launch {
            try { action(); refresh() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { report(e.message ?: "Provider request failed") }
            finally { busy = false }
        }
    }
    LaunchedEffect(cloud) {
        try { refresh() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { status = "Provider status unavailable" }
        finally { busy = false }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("AI provider", style = MaterialTheme.typography.titleLarge)
        Text(status)
        OutlinedTextField(model, { model = it.take(79) }, label = { Text("Gemini model ID") },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy)
        OutlinedTextField(key, { key = it.take(180) }, label = { Text("Gemini API key") },
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            visualTransformation = PasswordVisualTransformation())
        Button(enabled = !busy && key.isNotBlank() && model.isNotBlank(), onClick = {
            val provided = key.trim()
            key = ""
            update { cloud.attachProvider(provided, model.trim()) }
        }) { Text(if (busy) "Checking…" else if (attached) "Replace key" else "Attach key") }
        if (attached) TextButton(enabled = !busy, onClick = { update { cloud.detachProvider() } }) { Text("Remove key") }
        TextButton(enabled = !busy, onClick = { update {} }) { Text("Refresh provider status") }
    }
}
