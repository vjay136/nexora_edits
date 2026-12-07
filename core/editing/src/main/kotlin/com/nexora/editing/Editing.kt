package com.nexora.editing

data class PhotoLayer(
    val type: String,
    val text: String = "",
    val source: String = "",
    val x: Float = .5f,
    val y: Float = .5f,
    val scale: Float = .35f,
    val opacity: Float = 1f,
    val color: Int = -1,
    val font: String = "",
    val blend: String = "Normal",
    val rotationDegrees: Float = 0f,
    val textAlign: String = "Center",
    val textStyle: String = "Original",
    val outline: Float = 0f,
    val shadow: Boolean = false,
    val gradient: Boolean = false,
    val textPath: String = "Straight",
    val underline: Boolean = false,
    val strike: Boolean = false,
    val lineSpacing: Float = 1f,
    val highlight: Boolean = false,
    val mask: List<LayerMaskStroke> = emptyList(),
    val clipToBelow: Boolean = false,
)

data class LayerMaskStroke(val stroke: RetouchStroke,val x:Float,val y:Float,val scale:Float,
    val rotationDegrees:Float,val aspect:Float)

data class PhotoCanvas(val vertical:Float=0f,val horizontal:Float=0f,val ratio:Float=0f,val border:Float=0f,val color:Int=-1) {
    init {require(vertical in -.35f.. .35f && horizontal in -.35f.. .35f && (ratio==0f || ratio in .1f..10f) && border in 0f.. .35f)}
}

data class PhotoEdit(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val rotation: Int = 0,
    val flipped: Boolean = false,
    val crop: Float = 1f,
    val caption: String = "",
    val layers: List<PhotoLayer> = emptyList(),
    val warmth: Float = 0f,
    val vignette: Float = 0f,
    val straighten: Float = 0f,
    val aspectRatio: Float = 0f,
    val grade: PhotoGrade = PhotoGrade(),
    val lutId: String = "",
    val lutName: String = "",
    val lutStrength: Float = 1f,
    val retouch: List<RetouchStroke> = emptyList(),
    val raster: PhotoRaster = PhotoRaster(),
    val canvas:PhotoCanvas=PhotoCanvas(),
)

enum class BrushMode {
    Clone, Heal, Dodge, Burn, Desaturate, Blur, Erase, Restore, RedEye, Whiten, SmoothSkin, EyeDetail;
    val samplesSource get() = this == Clone || this == Heal
    val portrait get() = this==RedEye || this==Whiten || this==SmoothSkin || this==EyeDetail
}
data class BrushPoint(val x: Float, val y: Float)
data class RetouchStroke(val mode: BrushMode, val radius: Float, val strength: Float,
    val points: List<BrushPoint>, val anchor: BrushPoint? = null)

data class Clip(
    val source: String,
    val durationMs: Long,
    val startMs: Long = 0,
    val endMs: Long = durationMs,
    val mute: Boolean = false,
    val saturation: Float = 1f,
    val rotation: Int = 0,
    val title: String = "",
    val titleAnimation: String = "Still",
    val introMs: Long = 700,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val hasAudio: Boolean = true,
    val style: ClipStyle = ClipStyle(),
    val imageMime: String? = null,
    val children: List<Clip> = emptyList(),
    val groupType: String = "Sequence",
) {
    init {
        require(children.size <= 30 && groupType in listOf("Sequence", "Dissolve", "Push left", "Push right", "Wipe left", "Wipe right", "Reverse"))
        require(source.isNotBlank() && durationMs > 0 && startMs in 0 until endMs && endMs <= durationMs)
    }

    val clock by lazy(LazyThreadSafetyMode.PUBLICATION) { ClipClock(startMs, endMs, style.speed, style.speedPoints) }
    val lengthMs get() = clock.durationMs
    fun sourceTime(offsetMs: Long) = clock.sourceAt(offsetMs)
    fun timelineOffset(sourceMs: Long) = clock.outputAt(sourceMs)

    fun joinFollowing(next: Clip): Clip? {
        if (source != next.source || durationMs != next.durationMs || endMs != next.startMs) return null
        if (style.exit.kind != CutTransition.NONE || next.style.entrance.kind != CutTransition.NONE) return null
        val first = copy(startMs = 0, endMs = durationMs, style = style.copy(entrance = TransitionEdge(), exit = TransitionEdge()))
        val second = next.copy(startMs = 0, endMs = durationMs, style = next.style.copy(entrance = TransitionEdge(), exit = TransitionEdge()))
        if (first != second) return null
        return copy(endMs = next.endMs, style = style.copy(exit = next.style.exit))
    }

    fun split(offsetMs: Long): Pair<Clip, Clip> {
        require(offsetMs in 1 until lengthMs) { "Move the playhead inside the clip" }
        val cut = sourceTime(offsetMs)
        require(cut > startMs && cut < endMs) { "Choose a split point inside the source" }
        return copy(endMs = cut, style = style.copy(exit = TransitionEdge())) to
            copy(startMs = cut, style = style.copy(entrance = TransitionEdge()))
    }
}

class History<T>(initial: T, undo:List<T> = emptyList(), redo:List<T> = emptyList()) {
    private val past = ArrayDeque(undo.takeLast(50))
    private val future = ArrayDeque(redo.takeLast(50))
    fun undoStates(limit:Int)=past.takeLast(limit)
    fun redoStates(limit:Int)=future.takeLast(limit)
    var current = initial
        private set
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun commit(value: T): T {
        if (current == value) return current
        if (past.size == 50) past.removeFirst()
        past.addLast(current)
        future.clear()
        current = value
        return current
    }

    fun undo(): T {
        if (canUndo) {
            future.addLast(current)
            current = past.removeLast()
        }
        return current
    }

    fun redo(): T {
        if (canRedo) {
            past.addLast(current)
            current = future.removeLast()
        }
        return current
    }
}

sealed interface PhotoCommand {
    fun apply(edit: PhotoEdit): PhotoEdit

    data class Brightness(val value: Float) : PhotoCommand {
        init { require(value in -0.5f..0.5f) }
        override fun apply(edit: PhotoEdit) = edit.copy(brightness = value)
    }

    data class Contrast(val value: Float) : PhotoCommand {
        init { require(value in 0.5f..2f) }
        override fun apply(edit: PhotoEdit) = edit.copy(contrast = value)
    }

    data class Saturation(val value: Float) : PhotoCommand {
        init { require(value in 0f..2f) }
        override fun apply(edit: PhotoEdit) = edit.copy(saturation = value)
    }

    data class Rotate(val degrees: Int) : PhotoCommand {
        init { require(degrees in listOf(90, -90, 180)) }
        override fun apply(edit: PhotoEdit) = edit.copy(rotation = Math.floorMod(edit.rotation + degrees, 360))
    }

    data class Caption(val value: String) : PhotoCommand {
        init { require(value.length <= 80 && value.none { it.isISOControl() }) }
        override fun apply(edit: PhotoEdit) = edit.copy(caption = value)
    }
}
