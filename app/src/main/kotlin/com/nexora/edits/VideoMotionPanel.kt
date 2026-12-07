package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.nexora.editing.*
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
internal fun MotionPanel(clip: Clip, cursor: () -> Long, seek: (Long) -> Unit, update: (ClipStyle) -> Unit) {
    val style = clip.style
    val points = style.motion.filter { it.timeMs in clip.startMs until clip.endMs }
    var selection by remember(clip.source) { mutableStateOf<Long?>(null) }
    val selected = points.find { it.timeMs == selection }
    fun target() = clip.sourceTime(cursor()).coerceIn(clip.startMs, clip.endMs - 1)
    fun write(point: MotionPoint) { update(style.withPoint(point)); selection = point.timeMs }
    Text("Motion keyframes", style = MaterialTheme.typography.titleMedium)
    Text("Scale curve · drag a point to change time and scale", style = MaterialTheme.typography.labelSmall)
    MotionGraph(clip, selection, { time -> selection = time; seek(clip.timelineOffset(time)) }) { from, time, scale ->
        val point = points.firstOrNull { it.timeMs == from } ?: return@MotionGraph
        if (time != from && points.any { it.timeMs == time }) return@MotionGraph
        update(style.copy(motion = style.motion.filterNot { it.timeMs == from }).withPoint(point.copy(timeMs = time, value = point.value.copy(scale = scale))))
        selection = time
    }
    VideoActions {
        OutlinedButton({ val time = target(); write(style.motion.find { it.timeMs == time } ?: MotionPoint(time, style.at(time))) },
            enabled = style.motion.size < 128) { Text("Add keyframe") }
        if (selected != null) {
            TextButton({ val time = target(); if (time != selected.timeMs && style.motion.none { it.timeMs == time }) {
                update(style.copy(motion = style.motion - selected).withPoint(selected.copy(timeMs = time))); selection = time
            } }) { Text("Move here") }
            TextButton({ val time = target(); if (style.motion.none { it.timeMs == time }) write(selected.copy(timeMs = time)) },
                enabled = style.motion.size < 128) { Text("Duplicate here") }
            TextButton({ update(style.copy(motion = style.motion - selected)); selection = null }) { Text("Delete keyframe") }
        }
    }
    if (points.isNotEmpty()) VideoActions {
        points.forEach { point -> FilterChip(selected == point, {
            selection = point.timeMs; seek(clip.timelineOffset(point.timeMs))
        }, { Text("${clip.timelineOffset(point.timeMs)} ms") }) }
    }
    if (selected != null) {
        val v = selected.value
        VideoValueSlider("Position X", v.x, -1f..1f) { write(selected.copy(value = v.copy(x = it))) }
        VideoValueSlider("Position Y", v.y, -1f..1f) { write(selected.copy(value = v.copy(y = it))) }
        VideoValueSlider("Scale", v.scale, .1f..4f) { write(selected.copy(value = v.copy(scale = it))) }
        VideoValueSlider("Rotation", v.angle, -360f..360f) { write(selected.copy(value = v.copy(angle = it))) }
        VideoValueSlider("Opacity over black", v.opacity, 0f..1f) { write(selected.copy(value = v.copy(opacity = it))) }
        Text("Interpolation to next keyframe")
        VideoActions {
            VideoEasing.entries.forEach { ease -> FilterChip(selected.easing == ease,
                { write(selected.copy(easing = ease)) }, { Text(ease.name.lowercase().replace('_',' ')) }) }
        }
        if (selected.easing == VideoEasing.BEZIER) {
            VideoValueSlider("First handle X", selected.x1, 0f..1f) { write(selected.copy(x1 = it)) }
            VideoValueSlider("First handle Y", selected.y1, 0f..1f) { write(selected.copy(y1 = it)) }
            VideoValueSlider("Second handle X", selected.x2, 0f..1f) { write(selected.copy(x2 = it)) }
            VideoValueSlider("Second handle Y", selected.y2, 0f..1f) { write(selected.copy(y2 = it)) }
        }
    }
}

@Composable
private fun MotionGraph(clip: Clip, selected: Long?, choose: (Long) -> Unit, move: (Long, Long, Float) -> Unit) {
    val points = clip.style.motion.filter { it.timeMs in clip.startMs until clip.endMs }
    val span = (clip.endMs - clip.startMs - 1).coerceAtLeast(1)
    val accent = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val latestMove by rememberUpdatedState(move)
    var dragged by remember { mutableStateOf<MotionPoint?>(null) }
    var position by remember { mutableStateOf(Offset.Zero) }
    fun time(fraction: Float) = (clip.startMs + (span * fraction.coerceIn(0f, 1f)).roundToLong()).coerceAtMost(clip.endMs - 1)
    Canvas(Modifier.fillMaxWidth().height(116.dp).background(MaterialTheme.colorScheme.surfaceVariant)
        .pointerInput(points) { detectTapGestures { tap -> points.minByOrNull { abs(it.timeMs - time(tap.x / size.width)) }?.let { choose(it.timeMs) } } }
        .pointerInput(points) {
            detectDragGestures(onDragStart = { touch ->
                dragged = points.minByOrNull { abs(it.timeMs - time(touch.x / size.width)) }
                position = touch
            }, onDrag = { change, _ -> position = change.position; change.consume() }, onDragEnd = {
                dragged?.let { latestMove(it.timeMs, time(position.x / size.width), .1f + 3.9f * (1f - position.y / size.height).coerceIn(0f, 1f)) }
                dragged = null
            }, onDragCancel = { dragged = null })
        }) {
        repeat(5) { i -> val y = size.height * i / 4; drawLine(grid, Offset(0f,y), Offset(size.width,y)) }
        repeat(9) { i -> val x = size.width * i / 8; drawLine(grid, Offset(x,0f), Offset(x,size.height)) }
        fun y(scale: Float) = size.height * (1 - (scale - .1f) / 3.9f)
        val line = Path()
        for (i in 0..96) {
            val f = i / 96f; val x = f * size.width; val h = y(clip.style.at(time(f)).scale)
            if (i == 0) line.moveTo(x,h) else line.lineTo(x,h)
        }
        drawPath(line, accent, style = Stroke(2.dp.toPx()))
        points.forEach { key ->
            val pos = if (dragged == key) position else Offset((key.timeMs - clip.startMs).toFloat() / span * size.width, y(key.value.scale))
            drawCircle(if (key.timeMs == selected) secondary else accent, 5.dp.toPx(), pos)
        }
    }
}
