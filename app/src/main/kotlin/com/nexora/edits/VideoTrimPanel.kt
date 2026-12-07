package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nexora.editing.Clip

@Composable
internal fun VideoTrimActions(clip: Clip, cursor: () -> Long, save: (Clip) -> Unit, report: (String) -> Unit) {
    var precise by remember { mutableStateOf(false) }
    var slip by remember { mutableStateOf(false) }
    fun atPlayhead(): Long? {
        val offset = cursor()
        if (offset !in 0..clip.lengthMs) { report("Move the playhead inside the selected clip."); return null }
        return clip.sourceTime(offset)
    }
    VideoActions {
        TextButton({ atPlayhead()?.let { time ->
            if (time < clip.endMs) save(clip.copy(startMs = time)) else report("The in point must precede the out point.")
        } }) { Text("In at playhead") }
        TextButton({ atPlayhead()?.let { time ->
            if (time > clip.startMs) save(clip.copy(endMs = time)) else report("The out point must follow the in point.")
        } }) { Text("Out at playhead") }
        TextButton({ precise = true }) { Text("Exact trim") }
        TextButton({ slip = true }, enabled = clip.style.speedPoints.isEmpty() && (clip.startMs > 0 || clip.endMs < clip.durationMs)) { Text("Slip source") }
    }
    if (precise || slip) {
        var start by remember { mutableStateOf(clip.startMs.toString()) }
        var end by remember { mutableStateOf(clip.endMs.toString()) }
        var offset by remember { mutableStateOf("0") }
        val from = start.toLongOrNull()
        val to = end.toLongOrNull()
        val shift = offset.toLongOrNull()
        val valid = if (slip) shift != null && shift in -clip.startMs..(clip.durationMs - clip.endMs)
            else from != null && to != null && from in 0 until to && to <= clip.durationMs
        fun close() { precise = false; slip = false }
        AlertDialog(onDismissRequest = ::close, title = { Text(if (slip) "Slip source" else "Exact trim") }, text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (slip) {
                    Text("Move the source window while keeping the clip length. Available offset: ${-clip.startMs}–${clip.durationMs - clip.endMs} ms.")
                    OutlinedTextField(offset, { if (it.matches(Regex("-?\\d{0,12}"))) offset = it }, Modifier.fillMaxWidth(),
                        label = { Text("Source offset · ms") }, singleLine = true)
                } else {
                    OutlinedTextField(start, { start = it.filter(Char::isDigit).take(12) }, Modifier.fillMaxWidth(),
                        label = { Text("Source in · ms") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    OutlinedTextField(end, { end = it.filter(Char::isDigit).take(12) }, Modifier.fillMaxWidth(),
                        label = { Text("Source out · ms") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    if (!valid) Text("Enter an in point before the out point, within ${clip.durationMs} ms.")
                }
            }
        }, confirmButton = { Button({
            if (slip && shift != null) save(clip.copy(startMs = clip.startMs + shift, endMs = clip.endMs + shift))
            else if (from != null && to != null) save(clip.copy(startMs = from, endMs = to))
            close()
        }, enabled = valid) { Text("Apply") } }, dismissButton = { TextButton(::close) { Text("Cancel") } })
    }
}
