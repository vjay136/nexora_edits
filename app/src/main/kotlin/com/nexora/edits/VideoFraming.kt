@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.graphics.Matrix
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.media3.common.util.Size
import androidx.media3.effect.MatrixTransformation
import com.nexora.editing.ClipFrame
import com.nexora.editing.FrameAspect
import kotlin.math.roundToInt

internal class VideoFrameTransform(private val frame: ClipFrame) : MatrixTransformation {
    private val matrix = Matrix()
    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        val inputRatio = inputWidth.toFloat() / inputHeight
        val targetRatio = frame.aspect.ratio ?: inputRatio
        val scale = inputRatio / targetRatio
        val sx = (if (frame.fit) minOf(1f, scale) else maxOf(1f, scale)) * frame.zoom
        val sy = (if (frame.fit) minOf(1f, 1/scale) else maxOf(1f, 1/scale)) * frame.zoom
        matrix.setScale(sx, sy)
        matrix.postTranslate(-frame.x * (sx - 1).coerceAtLeast(0f), frame.y * (sy - 1).coerceAtLeast(0f))
        val useWidth = (inputRatio < targetRatio) == !frame.fit
        return if (useWidth) Size(inputWidth, (inputWidth / targetRatio).roundToInt().coerceAtLeast(2))
            else Size((inputHeight * targetRatio).roundToInt().coerceAtLeast(2), inputHeight)
    }
    override fun getMatrix(presentationTimeUs: Long) = matrix
}

@Composable
internal fun VideoFramingPanel(frame: ClipFrame, save: (ClipFrame) -> Unit) {
    Text("Frame aspect ratio", style = MaterialTheme.typography.titleMedium)
    VideoActions { FrameAspect.entries.forEach { aspect ->
        FilterChip(frame.aspect == aspect, { save(frame.copy(aspect = aspect)) }, { Text(aspect.label) })
    } }
    if (frame.aspect != FrameAspect.SOURCE) VideoActions {
        FilterChip(!frame.fit, { save(frame.copy(fit = false)) }, { Text("Fill frame") })
        FilterChip(frame.fit, { save(frame.copy(fit = true)) }, { Text("Fit entire source") })
    }
    VideoValueSlider("Zoom", frame.zoom, 1f..4f) { save(frame.copy(zoom = it)) }
    if (frame.zoom > 1f || frame.aspect != FrameAspect.SOURCE && !frame.fit) {
        VideoValueSlider("Pan X", frame.x, -1f..1f) { save(frame.copy(x = it)) }
        VideoValueSlider("Pan Y", frame.y, -1f..1f) { save(frame.copy(y = it)) }
    }
    if (frame != ClipFrame()) TextButton({ save(ClipFrame()) }) { Text("Reset framing") }
}
