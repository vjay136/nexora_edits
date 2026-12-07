package com.nexora.editing

import kotlin.math.abs

enum class VideoEasing { LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, BEZIER }

data class Transform(
    val x: Float = 0f, val y: Float = 0f,
    val scale: Float = 1f, val angle: Float = 0f, val opacity: Float = 1f,
) {
    init {
        require(x in -1f..1f && y in -1f..1f && scale in .1f..4f && angle in -360f..360f && opacity in 0f..1f)
    }
}

data class MotionPoint(
    val timeMs: Long, val value: Transform = Transform(), val easing: VideoEasing = VideoEasing.LINEAR,
    val x1: Float = .25f, val y1: Float = .1f, val x2: Float = .25f, val y2: Float = 1f,
) {
    init { require(timeMs >= 0 && listOf(x1, y1, x2, y2).all { it in 0f..1f }) }

    fun fraction(t: Float): Float = when (easing) {
        VideoEasing.LINEAR -> t
        VideoEasing.EASE_IN -> t * t
        VideoEasing.EASE_OUT -> 1f - (1f - t) * (1f - t)
        VideoEasing.EASE_IN_OUT -> t * t * (3f - 2f * t)
        VideoEasing.BEZIER -> {
            fun curve(u: Float, a: Float, b: Float): Float {
                val v = 1f - u
                return 3f * v * v * u * a + 3f * v * u * u * b + u * u * u
            }
            var low = 0f
            var high = 1f
            repeat(16) {
                val mid = (low + high) / 2f
                if (curve(mid, x1, x2) < t) low = mid else high = mid
            }
            curve((low + high) / 2, y1, y2)
        }
    }
}

enum class CutTransition { NONE, DIP_BLACK, SLIDE_LEFT, SLIDE_RIGHT, ZOOM }
data class TransitionEdge(val kind: CutTransition = CutTransition.NONE, val durationMs: Long = 300) {
    init { require(durationMs in 1..5000) }
    fun progress(distanceMs: Long): Float {
        val t = (distanceMs.toFloat() / durationMs).coerceIn(0f, 1f)
        return 1 - t * t * (3 - 2 * t)
    }
}

enum class FrameAspect(val label: String, val ratio: Float?) {
    SOURCE("Source", null), WIDE("16:9", 16f/9), VERTICAL("9:16", 9f/16), SQUARE("1:1", 1f),
    PORTRAIT("4:5", .8f), CLASSIC("4:3", 4f/3), CINEMA("2.39:1", 2.39f)
}
data class ClipFrame(val aspect: FrameAspect = FrameAspect.SOURCE, val fit: Boolean = false,
    val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    init { require(zoom in 1f..4f && x in -1f..1f && y in -1f..1f) }
}

data class ClipStyle(
    val effects:List<StudioEffect> = emptyList(),
    val motion: List<MotionPoint> = emptyList(),
    val subtitles: List<Subtitle> = emptyList(),
    val markers: List<Long> = emptyList(),
    val look: String = "Original",
    val gain: Float = 1f,
    val flipX: Boolean = false,
    val flipY: Boolean = false,
    val speed: Float = 1f,
    val frame: ClipFrame = ClipFrame(),
    val speedPoints: List<SpeedPoint> = emptyList(),
    val entrance: TransitionEdge = TransitionEdge(),
    val exit: TransitionEdge = TransitionEdge(),
    val lut:String="",val lutName:String="",val lutStrength:Float=1f,
) {
    init {
        require(lutStrength in 0f..1f && lutName.length<=100 && (lut.isEmpty() || lut.length==19652 && lut.all {it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "+/"}))
        require(motion.size <= 128 && motion.zipWithNext().all { it.first.timeMs < it.second.timeMs })
        require(markers.size <= 128 && markers.all { it >= 0 } && markers == markers.distinct().sorted())
        require(speed in .1f..10f)
        require(speedPoints.size <= 32 && speedPoints.zipWithNext().all { (a, b) -> a.sourceMs < b.sourceMs })
        require(gain in 0f..2f && look in listOf("Original", "Negative", "Soft focus", "Warm", "Cool"))
    }

    fun at(timeMs: Long): Transform {
        if (motion.isEmpty()) return Transform()
        val found = motion.binarySearchBy(timeMs) { it.timeMs }
        if (found >= 0) return motion[found].value
        val insertion = -found - 1
        if (insertion == 0) return motion.first().value
        if (insertion == motion.size) return motion.last().value
        val a = motion[insertion - 1]
        val b = motion[insertion]
        val t = a.fraction((timeMs - a.timeMs).toFloat() / (b.timeMs - a.timeMs))
        fun mix(from: Float, to: Float) = from * (1 - t) + to * t
        return Transform(mix(a.value.x,b.value.x), mix(a.value.y,b.value.y), mix(a.value.scale,b.value.scale),
            mix(a.value.angle,b.value.angle), mix(a.value.opacity,b.value.opacity))
    }

    fun withPoint(point: MotionPoint): ClipStyle =
        copy(motion = (motion.filterNot { it.timeMs == point.timeMs } + point).sortedBy { it.timeMs })

    fun closestMarker(cursor: Long, tolerance: Long): Long =
        markers.minByOrNull { abs(it - cursor) }?.takeIf { abs(it - cursor) <= tolerance } ?: cursor
}
