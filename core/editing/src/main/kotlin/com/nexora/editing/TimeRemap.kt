package com.nexora.editing

import kotlin.math.ceil
import kotlin.math.roundToLong

data class SpeedPoint(val sourceMs: Long, val rate: Float, val rampIn: Boolean = false) {
    init { require(sourceMs >= 0 && rate in .1f..10f) }
}

/** The timeline and the audio/video processors consume identical source-time rate changes. */
class ClipClock(start: Long, end: Long, base: Float, points: List<SpeedPoint>) {
    data class Span(val startMs: Long, val endMs: Long, val rate: Float, val outputMs: Double)
    val spans: List<Span>
    val durationMs: Long

    init {
        val spans = mutableListOf<Span>()
        var output = 0.0
        fun append(from: Long, until: Long, rate: Float) {
            val a = maxOf(start, from)
            val b = minOf(end, until)
            if (a >= b) return
            spans += Span(a, b, rate, output)
            output += (b - a) / rate.toDouble()
        }
        var previous = SpeedPoint(0, base)
        for (point in points) {
            val length = point.sourceMs - previous.sourceMs
            if (length > 0 && point.rampIn && previous.rate != point.rate) {
                // Sample the linear curve at interval midpoints. Trim/split boundaries
                // keep their rate because the grid is anchored to original source time.
                val steps = ceil(length / 100.0).toInt().coerceIn(1, 32)
                for (step in 0 until steps) {
                    val fraction = (step + .5f) / steps
                    append(previous.sourceMs + length * step / steps, previous.sourceMs + length * (step + 1) / steps,
                        previous.rate + (point.rate - previous.rate) * fraction)
                }
            } else append(previous.sourceMs, point.sourceMs, previous.rate)
            previous = point
            if (point.sourceMs >= end) break
        }
        append(previous.sourceMs, end, previous.rate)
        this.spans = spans
        durationMs = output.roundToLong().coerceAtLeast(1)
    }

    fun indexAt(sourceMs: Long): Int {
        val index = spans.binarySearchBy(sourceMs) { it.startMs }
        return if (index >= 0) index else (-index - 2).coerceAtLeast(0)
    }

    fun outputAt(sourceMs: Long): Long {
        val span = spans[indexAt(sourceMs)]
        return (span.outputMs + (sourceMs - span.startMs) / span.rate.toDouble()).roundToLong()
    }

    fun sourceAt(offsetMs: Long): Long {
        if (offsetMs >= durationMs) return spans.last().endMs
        val i = spans.binarySearchBy(offsetMs.toDouble()) { it.outputMs }
        val span = spans[if (i >= 0) i else (-i - 2).coerceAtLeast(0)]
        return (span.startMs + ((offsetMs - span.outputMs) * span.rate).roundToLong()).coerceIn(span.startMs, span.endMs)
    }
}
