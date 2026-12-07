package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun VideoOutputPanel(value: VideoOutput, duration: Long, cancel: () -> Unit, start: (VideoOutput) -> Unit) {
    var draft by remember { mutableStateOf(value) }
    val encoders = remember { availableEncoders() }
    var custom by remember { mutableStateOf(draft.bitrate?.div(1000)?.toString().orEmpty()) }
    val rate = custom.toIntOrNull()
    val valid = custom.isBlank() || rate != null && rate in 128..120000
    AlertDialog(onDismissRequest = cancel, title = { Text("Video export") }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("MP4 · AAC audio · ${"%.2f".format(duration / 1000.0)} s")
            Text("Video codec")
            EditorActions { encoders.forEach { (name, mime) ->
                FilterChip(draft.mime == mime, { draft = draft.copy(mime = mime) }, { Text(name) })
            } }
            Text("Output height")
            EditorActions { listOf(null, 480, 720, 1080, 1440, 2160).forEach { size ->
                FilterChip(draft.height == size, { draft = draft.copy(height = size) }, { Text(size?.let { "${it}p" } ?: "Source") })
            } }
            Text("Maximum frame rate")
            EditorActions { listOf(null, 24, 25, 30, 50, 60).forEach { fps ->
                FilterChip(draft.fpsLimit == fps, { draft = draft.copy(fpsLimit = fps) }, { Text(fps?.toString() ?: "Source") })
            } }
            OutlinedTextField(custom, { custom = it.filter(Char::isDigit).take(6) }, label = { Text("Video bitrate · kbps") },
                placeholder = { Text("Automatic") }, isError = !valid, singleLine = true)
            if (!valid) Text("Enter 128–120000 kbps.")
        }
    }, confirmButton = { Button({ start(draft.copy(bitrate = rate?.times(1000))) }, enabled = valid && draft.mime in encoders.values) {
        Text("Render MP4")
    } }, dismissButton = { TextButton(cancel) { Text("Cancel") } })
}
