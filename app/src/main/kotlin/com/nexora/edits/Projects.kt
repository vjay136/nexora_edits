package com.nexora.edits

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.nexora.editing.Clip
import com.nexora.editing.PhotoLayer
import com.nexora.editing.PhotoEdit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal data class AudioTrack(
    val source: String,
    val title: String,
    val durationMs: Long,
    val volume: Float = 1f,
    val startMs: Long = 0,
    val muted: Boolean = false, val solo: Boolean = false, val pan: Float = 0f,
    val endMs: Long = durationMs, val offsetMs: Long = 0L, val fadeInMs: Long=0L, val fadeOutMs: Long=0L,
    val rack: com.nexora.editing.AudioRack=com.nexora.editing.AudioRack(),
    val gainKeys:List<AudioGainKey> = emptyList(),
) {
    init { require(durationMs > 0 && startMs in 0 until durationMs && volume in 0f..1f && pan in -1f..1f && endMs in (startMs+1)..durationMs && offsetMs>=0 && fadeInMs>=0 && fadeOutMs>=0) }
    init {require(gainKeys.size<=64 && gainKeys.all {it.sourceMs in 0..durationMs && it.gain in 0f..2f} &&
        gainKeys.zipWithNext().all{(a,b)->a.sourceMs<b.sourceMs})}
}

internal data class VideoOverlay(
    val source: String,
    val durationMs: Long,
    val scale: Float = .35f,
    val left: Boolean = false,
    val bottom: Boolean = false,
    val visible: Boolean = true,
    val opacity: Float = 1f,
    val name: String = "Overlay",
    val locked: Boolean = false,
    val inMs: Long = 0,
    val outMs: Long = Long.MAX_VALUE,
    val imageMime: String? = null,
    val placement: LayerPlacement = LayerPlacement.CORNER,
    val centerX: Float = .5f,
    val centerY: Float = .5f,
    val angle: Float = 0f,
) {
    init { require(centerX in 0f..1f && centerY in 0f..1f && angle in -180f..180f) }
    init { require(durationMs > 0 && scale in .15f..0.8f && opacity in 0f..1f && inMs >= 0 && outMs > inMs && (imageMime == null || imageMime in listOf("image/png","image/jpeg","image/webp"))) }
}

internal data class Project(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val photo: Uri? = null,
    val adjustments: PhotoEdit = PhotoEdit(),
    val clips: List<Clip> = emptyList(),
    val audioTracks: List<AudioTrack> = emptyList(),
    val overlays: List<VideoOverlay> = emptyList(),
    val motion: com.nexora.editing.MotionScene? = null,
    val videoOutput: VideoOutput = VideoOutput(),
)

internal class Projects(context: Context) {
    private val directory = File(context.filesDir, "projects").apply { mkdirs() }

    private val versions = File(directory, "history")

    private fun historyDir(id: String) = File(versions, UUID.fromString(id).toString())
    private fun snapshots(id: String) = historyDir(id).listFiles().orEmpty().filter { it.extension == "json" }
        .sortedByDescending { it.nameWithoutExtension.toLongOrNull() ?: 0L }

    fun previous(id: String): List<Pair<Long, Project>> = snapshots(id).mapNotNull { entry ->
        runCatching { entry.nameWithoutExtension.toLong() to decode(JSONObject(AtomicFile(entry).readFully().decodeToString())) }.getOrNull()
    }

    private fun undoIndex(id:String)=AtomicFile(File(historyDir(id),"undo.state"))

    private val fingerprints=java.util.WeakHashMap<Project,String>()
    private fun fingerprint(project:Project):String = fingerprints.getOrPut(project) {
        android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256")
            .digest(document(project).toString().toByteArray()),android.util.Base64.NO_WRAP)
    }

    fun saveUndo(history:com.nexora.editing.History<Project>) {
        val head=history.current
        val dir=historyDir(head.id)
        check(dir.isDirectory || dir.mkdirs())
        val json=JSONObject().put("head",fingerprint(head))
            .put("undo",JSONArray(history.undoStates(12).map(::fingerprint)))
            .put("redo",JSONArray(history.redoStates(12).map(::fingerprint)))
        write(undoIndex(head.id),json.toString().toByteArray())
    }

    fun loadUndo(head:Project):com.nexora.editing.History<Project> {
        val index=runCatching { JSONObject(undoIndex(head.id).readFully().decodeToString()) }.getOrNull()
        val older=previous(head.id).map {it.second}
        if(index==null || index.optString("head")!=fingerprint(head)) {
            return com.nexora.editing.History(head,older.filter { it!=head }.asReversed())
        }
        val states=older.associateBy(::fingerprint)+(fingerprint(head) to head)
        fun read(name:String):List<Project> {
            val array=index.optJSONArray(name) ?: return emptyList()
            // Only restore contiguous reachable history. Older media revisions can age out.
            return (array.length()-1 downTo 0).map {states[array.optString(it)]}.takeWhile {it!=null}.filterNotNull().asReversed()
        }
        return com.nexora.editing.History(head,read("undo"),read("redo"))
    }

    fun list(): List<Project> {
        val live = directory.listFiles().orEmpty().filter { it.name.endsWith(".json") || it.name.endsWith(".json.bak") }
        val ids = (live.sortedByDescending { it.lastModified() }.map { it.name.substringBefore(".json") } +
            versions.listFiles().orEmpty().filter { it.isDirectory }.map { it.name }).distinct()
        return ids.mapNotNull { id ->
            runCatching { UUID.fromString(id) }.getOrNull() ?: return@mapNotNull null
            runCatching { decode(JSONObject(AtomicFile(File(directory,"$id.json")).readFully().decodeToString())) }.getOrNull()
                ?: previous(id).firstOrNull()?.second
        }
    }

    fun document(project: Project): JSONObject {
        val edit = project.adjustments
        val json = JSONObject().put("id", project.id).put("title", project.title)
            .put("videoOutput", project.videoOutput.document())
            .put("motion",project.motion?.encodeMotion() ?: JSONObject.NULL)
            .put("photo", project.photo?.toString() ?: JSONObject.NULL)
            .put("adjustments", JSONObject()
                .put("brightness", edit.brightness.toDouble()).put("contrast", edit.contrast.toDouble())
                .put("saturation", edit.saturation.toDouble()).put("rotation", edit.rotation)
                .put("flipped", edit.flipped).put("crop", edit.crop.toDouble()).put("caption", edit.caption)
                .put("warmth", edit.warmth.toDouble()).put("vignette", edit.vignette.toDouble())
                .put("straighten", edit.straighten.toDouble()).put("aspectRatio", edit.aspectRatio.toDouble())
                .put("grade", edit.grade.toDocument())
                .put("lutId",edit.lutId).put("lutName",edit.lutName).put("lutStrength",edit.lutStrength.toDouble())
                .put("retouch", encodeRetouch(edit.retouch))
                .put("raster", encodeRaster(edit.raster))
                .put("canvas", JSONArray(listOf(edit.canvas.vertical.toDouble(),edit.canvas.horizontal.toDouble(),edit.canvas.ratio.toDouble(),edit.canvas.border.toDouble(),edit.canvas.color)))
                .put("layers", JSONArray(edit.layers.map { layer ->
                    JSONObject().put("type", layer.type).put("text", layer.text).put("source", layer.source)
                        .put("x", layer.x.toDouble()).put("y", layer.y.toDouble()).put("scale", layer.scale.toDouble())
                        .put("opacity", layer.opacity.toDouble()).put("color", layer.color).put("font", layer.font).put("blend", layer.blend)
                        .put("rotationDegrees",layer.rotationDegrees.toDouble()).put("textAlign",layer.textAlign)
                        .put("textStyle",layer.textStyle).put("outline",layer.outline.toDouble())
                        .put("shadow",layer.shadow).put("gradient",layer.gradient)
                        .put("textPath",layer.textPath).put("underline",layer.underline).put("strike",layer.strike)
                        .put("lineSpacing",layer.lineSpacing.toDouble()).put("highlight",layer.highlight)
                        .put("mask",encodeLayerMask(layer.mask))
                        .put("clipToBelow",layer.clipToBelow)
                })))
            .put("overlays", JSONArray(project.overlays.map { it.document() }))
            .put("audioTracks", JSONArray(project.audioTracks.map { track ->
                JSONObject().put("source", track.source).put("title", track.title)
                    .put("duration", track.durationMs).put("volume", track.volume.toDouble()).put("start", track.startMs)
                    .put("rack",track.rack.encode()).put("end",track.endMs).put("offset",track.offsetMs).put("fadeIn",track.fadeInMs).put("fadeOut",track.fadeOutMs)
                    .put("gainKeys",JSONArray(track.gainKeys.map {JSONArray(listOf(it.sourceMs,it.gain.toDouble()))}))
                    .put("muted",track.muted).put("solo",track.solo).put("pan",track.pan.toDouble())
            }))
            .put("clips", JSONArray(project.clips.map { it.documentClip() }))
        return json
    }

    fun save(project: Project) {
        val json = document(project)
        val file = file(project)
        val next = json.toString().encodeToByteArray()
        val prior = runCatching { file.readFully() }.getOrNull()
        if (prior != null && prior.contentEquals(next)) return
        if (prior != null && runCatching { decode(JSONObject(prior.decodeToString())) }.isSuccess) {
            val dir = historyDir(project.id)
            check(dir.isDirectory || dir.mkdirs())
            val previousTime = snapshots(project.id).firstOrNull()?.nameWithoutExtension?.toLongOrNull() ?: 0L
            val entry = File(dir, "${maxOf(System.currentTimeMillis(), previousTime + 1)}.json")
            write(AtomicFile(entry),prior)
        }
        write(file,next)
        snapshots(project.id).drop(12).forEach { AtomicFile(it).delete() }
    }

    private fun write(file: AtomicFile, bytes: ByteArray) {
        val stream = file.startWrite()
        try {
            stream.write(bytes)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    fun delete(project: Project) {
        val dir = historyDir(project.id)
        check(!dir.exists() || dir.deleteRecursively()) { "Could not remove revision history" }
        file(project).delete()
    }
    private fun file(project: Project) = AtomicFile(File(directory, "${UUID.fromString(project.id)}.json"))

    fun fromCloud(json: JSONObject, expectedId: String, local: List<Project>): Project {
        require(json.getString("id") == UUID.fromString(expectedId).toString()) { "Cloud project identity mismatch" }
        val incoming = decode(json)
        fun Project.sources(): Set<String> = buildSet {
            photo?.toString()?.let { add(it) }
            fun addClip(clip: Clip) { add(clip.source); clip.children.forEach(::addClip) }
            clips.forEach(::addClip)
            audioTracks.forEach { add(it.source) }
            overlays.forEach { add(it.source) }
            motion?.layers?.forEach { layer -> if (layer.source.isNotBlank()) add(layer.source) }
            if (adjustments.lutId.isNotBlank()) add("lut:" + adjustments.lutId)
            adjustments.layers.forEach { layer ->
                if (layer.source.isNotBlank()) add(layer.source)
                if (layer.font.isNotBlank()) add("font:" + layer.font)
            }
        }
        val known = local.firstOrNull { it.id == expectedId }?.sources().orEmpty().toMutableSet()
        previous(expectedId).forEach { (_,old) -> known.addAll(old.sources()) }
        require(incoming.sources().all { it in known }) { "This revision uses media, fonts or LUTs unavailable in this device’s project history." }
        return incoming
    }

    internal fun decodeLocal(json:JSONObject):Project=decode(json)

    private fun decode(json: JSONObject): Project {
        val edit = json.getJSONObject("adjustments")
        val clips = json.getJSONArray("clips")
        return Project(
            id = json.getString("id"),
            videoOutput = readVideoOutput(json.optJSONObject("videoOutput")),
            motion = json.optJSONObject("motion")?.decodeMotion(),
            title = json.getString("title"),
            photo = if (json.isNull("photo")) null else Uri.parse(json.getString("photo")),
            adjustments = PhotoEdit(
                edit.getDouble("brightness").toFloat(), edit.getDouble("contrast").toFloat(),
                edit.getDouble("saturation").toFloat(), edit.getInt("rotation"), edit.getBoolean("flipped"),
                edit.getDouble("crop").toFloat(), edit.getString("caption"),
                edit.optJSONArray("layers")?.let { layers ->
                    List(layers.length()) { index ->
                        val layer = layers.getJSONObject(index)
                        PhotoLayer(layer.getString("type"), layer.optString("text"), layer.optString("source"),
                            layer.getDouble("x").toFloat(), layer.getDouble("y").toFloat(), layer.getDouble("scale").toFloat(),
                            layer.getDouble("opacity").toFloat(), layer.getInt("color"), layer.optString("font"), layer.optString("blend", "Normal"),
                            layer.optDouble("rotationDegrees",0.0).toFloat().coerceIn(-180f,180f),
                            layer.optString("textAlign","Center"), layer.optString("textStyle","Original"),
                            layer.optDouble("outline",0.0).toFloat().coerceIn(0f,.15f),layer.optBoolean("shadow"),layer.optBoolean("gradient"),
                            layer.optString("textPath","Straight"),layer.optBoolean("underline"),layer.optBoolean("strike"),
                            layer.optDouble("lineSpacing",1.0).toFloat().coerceIn(.6f,2f),layer.optBoolean("highlight"),
                            decodeLayerMask(layer.optJSONArray("mask")),layer.optBoolean("clipToBelow"))
                    }
                }.orEmpty(),
                edit.optDouble("warmth", 0.0).toFloat(), edit.optDouble("vignette", 0.0).toFloat(),
                edit.optDouble("straighten", 0.0).toFloat(), edit.optDouble("aspectRatio", 0.0).toFloat(),
                decodeGrade(edit.optJSONObject("grade")),
                edit.optString("lutId"), edit.optString("lutName"), edit.optDouble("lutStrength",1.0).toFloat().coerceIn(0f,1f),
                decodeRetouch(edit.optJSONArray("retouch")),
                decodeRaster(edit.optJSONObject("raster")),
                edit.optJSONArray("canvas")?.let {a-> com.nexora.editing.PhotoCanvas(a.getDouble(0).toFloat(),a.getDouble(1).toFloat(),a.getDouble(2).toFloat(),a.getDouble(3).toFloat(),a.getInt(4))} ?: com.nexora.editing.PhotoCanvas(),
            ),
            overlays = json.optJSONArray("overlays")?.let { layers ->
                require(layers.length() <= 4)
                List(layers.length()) { readVideoOverlay(layers.getJSONObject(it)) }
            } ?: listOfNotNull(json.optJSONObject("overlay")?.let(::readVideoOverlay)),
            audioTracks = json.optJSONArray("audioTracks")?.let { tracks ->
                List(tracks.length()) { index ->
                    val track = tracks.getJSONObject(index)
                    AudioTrack(track.getString("source"), track.getString("title"), track.getLong("duration"),
                        track.getDouble("volume").toFloat(), track.getLong("start"),track.optBoolean("muted"),track.optBoolean("solo"),track.optDouble("pan",0.0).toFloat(),track.optLong("end",track.getLong("duration")), track.optLong("offset"),track.optLong("fadeIn"),track.optLong("fadeOut"),readRack(track.optJSONObject("rack")),
                        track.optJSONArray("gainKeys")?.let {keys->require(keys.length()<=64);List(keys.length()){k->
                            val point=keys.getJSONArray(k);AudioGainKey(point.getLong(0),point.getDouble(1).toFloat())}}.orEmpty())
                }
            }.orEmpty(),
            clips = List(clips.length()) { readDocumentClip(clips.getJSONObject(it)) },
        )
    }
}

