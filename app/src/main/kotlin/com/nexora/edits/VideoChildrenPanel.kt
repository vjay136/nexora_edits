package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.nexora.editing.Clip

@Composable
internal fun VideoChildrenPanel(group: Clip, close: () -> Unit, apply: (List<Clip>) -> Unit) {
    var children by remember(group) { mutableStateOf(group.children) }
    var selected by remember { mutableIntStateOf(0) }
    val index = selected.coerceIn(children.indices)
    val child = children[index]
    fun edit(next: Clip) { children = children.toMutableList().apply { set(index, next) } }
    fun move(to: Int) {
        children = children.toMutableList().apply { add(to, removeAt(index)) }
        selected = to
    }
    AlertDialog(onDismissRequest = close, title = { Text("Edit nested sequence") }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VideoActions { children.forEachIndexed { i, item ->
                FilterChip(i == index, { selected = i }, { Text("${i + 1} · ${"%.2f".format(item.lengthMs / 1000.0)} s") })
            } }
            Text("Child ${index + 1}", style = MaterialTheme.typography.titleMedium)
            if (child.durationMs > 1) {
                VideoValueSlider("Source in · ms", child.startMs.toFloat(), 0f..(child.durationMs - 1).toFloat()) {
                    edit(child.copy(startMs = it.toLong().coerceIn(0, child.endMs - 1)))
                }
                VideoValueSlider("Source out · ms", child.endMs.toFloat(), 1f..child.durationMs.toFloat()) {
                    edit(child.copy(endMs = it.toLong().coerceIn(child.startMs + 1, child.durationMs)))
                }
            }
            VideoValueSlider("Exposure", child.brightness, -.9f..0.9f) { edit(child.copy(brightness = it)) }
            if (child.hasAudio) FilterChip(child.mute, { edit(child.copy(mute = !child.mute)) }, { Text("Mute child audio") })
            VideoActions {
                TextButton({ move(index - 1) }, enabled = index > 0) { Text("Earlier") }
                TextButton({ move(index + 1) }, enabled = index < children.lastIndex) { Text("Later") }
                TextButton({ children = children.toMutableList().apply { add(index + 1, child) } }, enabled = children.size < 30) { Text("Duplicate child") }
                TextButton({ children = children.filterIndexed { i, _ -> i != index } }, enabled = children.size > 2) { Text("Remove child") }
            }
        }
    }, confirmButton = { Button({ apply(children) }, enabled = children != group.children) { Text("Render changes") } },
        dismissButton = { TextButton(close) { Text("Cancel") } })
}
