package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.nexora.editing.Clip
import com.nexora.editing.SpeedPoint

@Composable
internal fun VideoSpeedPanel(clip: Clip, cursor: () -> Long, seek: (Long) -> Unit, save: (Clip) -> Unit) {
    val points = clip.style.speedPoints
    var selected by remember(clip.source) { mutableStateOf<Long?>(null) }
    val point = points.find { it.sourceMs == selected }
    var rate by remember(point) { mutableStateOf(point?.rate?.toString() ?: "2.0") }
    var ramp by remember(point) { mutableStateOf(point?.rampIn ?: false) }
    val parsed = rate.toFloatOrNull()?.takeIf { it in .1f..10f }
    fun put(time: Long) {
        val speed = parsed ?: return
        val list = (points.filterNot { it.sourceMs == time } + SpeedPoint(time, speed, ramp)).sortedBy { it.sourceMs }
        save(clip.copy(style = clip.style.copy(speedPoints = list)))
        selected = time
    }
    Heading("Time remapping")
    Text("Edited duration  ${"%.3f".format(clip.lengthMs / 1000.0)} s")
    val accent = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(82.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
        val peak = maxOf(2f, clip.clock.spans.maxOf { it.rate })
        val base = size.height * (1 - 1f / peak)
        drawLine(grid, Offset(0f, base), Offset(size.width, base))
        var previous: Offset? = null
        for (span in clip.clock.spans) {
            fun xy(time: Long) = Offset((time - clip.startMs).toFloat() / (clip.endMs - clip.startMs) * size.width,
                size.height * (1 - span.rate / peak))
            val left = xy(span.startMs)
            previous?.let { drawLine(accent, it, left, 2.dp.toPx()) }
            val right = xy(span.endMs)
            drawLine(accent, left, right, 2.dp.toPx())
            previous = right
        }
    }
    var presets by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({presets=true},enabled=clip.endMs-clip.startMs>=4){Text("Speed curve presets")}
        DropdownMenu(presets,{presets=false}){
            com.nexora.editing.SpeedCurvePreset.entries.forEach { preset->
                DropdownMenuItem({Text(preset.label)},{
                    save(preset.applyTo(clip))
                    selected=null
                    presets=false
                })
            }
        }
    }
    if (points.isNotEmpty()) VideoActions {
        points.filter { it.sourceMs in clip.startMs until clip.endMs }.forEach { p ->
            FilterChip(point == p, { selected = p.sourceMs; seek(clip.timelineOffset(p.sourceMs)) },
                { Text("${clip.timelineOffset(p.sourceMs)} ms · ${p.rate}×") })
        }
    }
    OutlinedTextField(rate, { rate = it.take(5) }, singleLine = true, label = { Text("Target speed · 0.1–10×") },
        isError = rate.isNotBlank() && parsed == null)
    VideoActions {
        FilterChip(!ramp, { ramp = false }, { Text("Step") })
        FilterChip(ramp, { ramp = true }, { Text("Ramp from previous") })
    }
    VideoActions {
        TextButton({ put(clip.sourceTime(cursor()).coerceIn(clip.startMs, clip.endMs - 1)) },
            enabled = parsed != null && points.size < 32) { Text("Set speed at playhead") }
        if (point != null) {
            TextButton({ put(point.sourceMs) }, enabled = parsed != null) { Text("Update speed point") }
            TextButton({ save(clip.copy(style = clip.style.copy(speedPoints = points - point))); selected = null }) { Text("Remove speed point") }
        }
        if (points.isNotEmpty()) TextButton({ save(clip.copy(style = clip.style.copy(speedPoints = emptyList()))); selected = null }) {
            Text("Clear speed points")
        }
    }
}
