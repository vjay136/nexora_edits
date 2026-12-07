package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun VideoLayersPanel(layers: List<VideoOverlay>, duration: Long, pick: (Int, Boolean) -> Unit, save: (List<VideoOverlay>) -> Unit) {
    var selection by remember { mutableIntStateOf(0) }
    val index = selection.coerceIn(0, layers.lastIndex.coerceAtLeast(0))
    val layer = layers.getOrNull(index)
    Heading("Overlay layers")
    VideoActions {
        OutlinedButton({ selection = 0; pick(-1, false) }, enabled = duration > 0 && layers.size < 4) { Text("Add overlay video") }
        OutlinedButton({ selection = 0; pick(-1, true) }, enabled = duration > 0 && layers.size < 4) { Text("Add overlay image") }
    }
    if (layer == null) return
    VideoActions {
        layers.forEachIndexed { i, item ->
            FilterChip(i == index, { selection = i }, { Text("${i + 1} · ${item.name}") })
        }
    }
    fun edit(next: VideoOverlay) = save(layers.toMutableList().apply { set(index, next) })
    fun move(to: Int) {
        save(layers.toMutableList().apply { add(to, removeAt(index)) })
        selection = to
    }
    VideoActions {
        FilterChip(layer.visible, { edit(layer.copy(visible = !layer.visible)) }, { Text("Visible") })
        FilterChip(layer.locked, { edit(layer.copy(locked = !layer.locked)) }, { Text("Locked") })
    }
    if (layer.locked) return
    var name by remember(index, layer.name) { mutableStateOf(layer.name) }
    OutlinedTextField(name, { name = it.take(60) }, label = { Text("Layer name") }, singleLine = true)
    VideoActions {
        TextButton({ edit(layer.copy(name = name.trim())) }, enabled = name.isNotBlank() && name.trim() != layer.name) { Text("Rename layer") }
        TextButton({ move(index - 1) }, enabled = index > 0) { Text("Bring forward") }
        TextButton({ move(index + 1) }, enabled = index < layers.lastIndex) { Text("Send backward") }
    }
    Text("Layout", style = MaterialTheme.typography.titleSmall)
    val otherSplit = layers.withIndex().firstOrNull { (i, value) -> i != index && value.placement.split }
    VideoActions {
        LayerPlacement.entries.forEach { mode ->
            FilterChip(layer.placement == mode, { edit(layer.copy(placement = mode)) }, { Text(mode.label) },
                enabled = !mode.split || otherSplit == null)
        }
    }
    if (otherSplit != null) Text("Split view uses ${otherSplit.value.name}.")
    if (layer.placement == LayerPlacement.FREE) {
        VideoPositionPad(layer.centerX, layer.centerY) { x, y -> edit(layer.copy(centerX = x, centerY = y)) }
        VideoValueSlider("Position X", layer.centerX, 0f..1f) { edit(layer.copy(centerX = it)) }
        VideoValueSlider("Position Y", layer.centerY, 0f..1f) { edit(layer.copy(centerY = it)) }
    }
    if (!layer.placement.split) {
        VideoValueSlider("Overlay size", layer.scale, .15f..0.8f) { edit(layer.copy(scale = it)) }
        VideoValueSlider("Rotation · degrees", layer.angle, -180f..180f) { edit(layer.copy(angle = it)) }
    }
    VideoValueSlider("Overlay opacity", layer.opacity, 0f..1f) { edit(layer.copy(opacity = it)) }
    if (duration > 1) {
        val end = layer.outMs.coerceAtMost(duration)
        val start = layer.inMs.coerceAtMost(end - 1)
        VideoValueSlider("Visible from · ms", start.toFloat(), 0f..(duration - 1).toFloat()) {
            val value = it.toLong().coerceIn(0, duration - 1)
            edit(layer.copy(inMs = value, outMs = maxOf(layer.outMs, value + 1)))
        }
        VideoValueSlider("Visible until · ms", end.toFloat(), 1f..duration.toFloat()) {
            val value = it.toLong().coerceIn(1, duration)
            edit(layer.copy(inMs = minOf(start, value - 1), outMs = value))
        }
    }
    VideoActions {
        if (layer.placement in listOf(LayerPlacement.CORNER, LayerPlacement.SIDE)) TextButton({ edit(layer.copy(left = !layer.left)) }) { Text(if (layer.left) "Move right" else "Move left") }
        if (layer.placement in listOf(LayerPlacement.CORNER, LayerPlacement.STACK)) TextButton({ edit(layer.copy(bottom = !layer.bottom)) }) { Text(if (layer.bottom) "Move up" else "Move down") }
        TextButton({ pick(index, layer.imageMime != null) }) { Text("Replace overlay") }
        TextButton({ save(layers.filterIndexed { i, _ -> i != index }) }) { Text("Remove overlay") }
    }
}
