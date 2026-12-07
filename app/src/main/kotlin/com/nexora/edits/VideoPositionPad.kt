package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
internal fun VideoPositionPad(x: Float, y: Float, save: (Float, Float) -> Unit) {
    var point by remember(x, y) { mutableStateOf(Offset(x, y)) }
    val apply by rememberUpdatedState(save)
    val accent = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(110.dp).background(MaterialTheme.colorScheme.surfaceVariant)
        .testTag("overlay-position").pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                fun at(pos: Offset) = Offset((pos.x / size.width).coerceIn(0f, 1f), (pos.y / size.height).coerceIn(0f, 1f))
                point = at(down.position)
                down.consume()
                do {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    point = at(change.position)
                    change.consume()
                } while (change.pressed)
                apply(point.x, point.y)
            }
        }) {
        for (i in 1..3) {
            val col = size.width * i / 4
            val row = size.height * i / 4
            drawLine(grid, Offset(col, 0f), Offset(col, size.height))
            drawLine(grid, Offset(0f, row), Offset(size.width, row))
        }
        drawCircle(accent, 6.dp.toPx(), Offset(point.x * size.width, point.y * size.height))
    }
}
