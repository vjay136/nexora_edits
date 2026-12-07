@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.effect.StaticOverlaySettings

internal enum class LayerPlacement(val label: String, val split: Boolean = false) {
    CORNER("Corner"), FREE("Free position"), SIDE("Side by side", true), STACK("Stacked", true)
}

internal class LayerCompositor(private val layers: List<VideoOverlay>) : VideoCompositorSettings {
    private var inputs = emptyList<Size>()
    override fun getOutputSize(inputSizes: List<Size>): Size {
        inputs = inputSizes.toList()
        return inputSizes.getOrElse(layers.size) { inputSizes.first() }
    }

    override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
        val t = presentationTimeUs / 1000
        val layer = layers.getOrNull(inputId)
        val splitId = layers.indexOfFirst { it.placement.split && t in it.inMs until it.outMs }
        val builder = StaticOverlaySettings.Builder()
        if (splitId >= 0 && (inputId == splitId || inputId == layers.size)) {
            val split = layers[splitId]
            val horizontal = split.placement == LayerPlacement.SIDE
            val first = if (horizontal) split.left else !split.bottom
            val atStart = if (inputId == splitId) first else !first
            val position = if (atStart) -.5f else .5f
            builder.setBackgroundFrameAnchor(if (horizontal) position else 0f, if (horizontal) 0f else -position)
            val output = inputs.getOrNull(layers.size)
            val source = inputs.getOrNull(inputId)
            if (output != null && source != null) {
                val fit = minOf(output.width * (if (horizontal) .5f else 1f) / source.width,
                    output.height * (if (horizontal) 1f else .5f) / source.height)
                builder.setScale(fit, fit)
            }
        } else if (layer != null) {
            if (layer.placement == LayerPlacement.FREE) {
                builder.setBackgroundFrameAnchor(layer.centerX * 2 - 1, 1 - layer.centerY * 2)
            } else {
                val x = if (layer.left) -1f else 1f
                val y = if (layer.bottom) -1f else 1f
                builder.setOverlayFrameAnchor(x, y).setBackgroundFrameAnchor(x * .95f, y * .95f)
            }
            builder.setScale(layer.scale, layer.scale).setRotationDegrees(layer.angle)
        }
        if (layer != null) builder.setAlphaScale(if (t in layer.inMs until layer.outMs) layer.opacity else 0f)
        return builder.build()
    }
}
