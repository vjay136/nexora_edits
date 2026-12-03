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
) {
    init { require(durationMs > 0 && startMs in 0 until durationMs && volume in 0f..1f) }
}

internal data class VideoOverlay(
    val source: String,
    val durationMs: Long,
    val scale: Float = .35f,
    val left: Boolean = false,
) {
    init { require(durationMs > 0 && scale in .15f..0.8f) }
}

internal data class Project(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val photo: Uri? = null,
    val adjustments: PhotoEdit = PhotoEdit(),
    val clips: List<Clip> = emptyList(),
    val audioTracks: List<AudioTrack> = emptyList(),
    val overlay: VideoOverlay? = null,
)

internal class Projects(context: Context) {
    private val directory = File(context.filesDir, "projects").apply { mkdirs() }

    fun list(): List<Project> = directory.listFiles().orEmpty()
        .filter { it.extension == "json" }
        .sortedByDescending { it.lastModified() }
        .mapNotNull { file -> runCatching { decode(JSONObject(AtomicFile(file).readFully().decodeToString())) }.getOrNull() }

    fun document(project: Project): JSONObject {
        val edit = project.adjustments
        val json = JSONObject().put("id", project.id).put("title", project.title)
            .put("photo", project.photo?.toString() ?: JSONObject.NULL)
            .put("adjustments", JSONObject()
                .put("brightness", edit.brightness.toDouble()).put("contrast", edit.contrast.toDouble())
                .put("saturation", edit.saturation.toDouble()).put("rotation", edit.rotation)
                .put("flipped", edit.flipped).put("crop", edit.crop.toDouble()).put("caption", edit.caption)
                .put("warmth", edit.warmth.toDouble()).put("vignette", edit.vignette.toDouble())
                .put("straighten", edit.straighten.toDouble()).put("aspectRatio", edit.aspectRatio.toDouble())
                .put("layers", JSONArray(edit.layers.map { layer ->
                    JSONObject().put("type", layer.type).put("text", layer.text).put("source", layer.source)
                        .put("x", layer.x.toDouble()).put("y", layer.y.toDouble()).put("scale", layer.scale.toDouble())
                        .put("opacity", layer.opacity.toDouble()).put("color", layer.color).put("font", layer.font).put("blend", layer.blend)
                })))
            .put("overlay", project.overlay?.let {
                JSONObject().put("source", it.source).put("duration", it.durationMs).put("scale", it.scale.toDouble()).put("left", it.left)
            } ?: JSONObject.NULL)
            .put("audioTracks", JSONArray(project.audioTracks.map { track ->
                JSONObject().put("source", track.source).put("title", track.title)
                    .put("duration", track.durationMs).put("volume", track.volume.toDouble()).put("start", track.startMs)
            }))
            .put("clips", JSONArray(project.clips.map { clip ->
                JSONObject().put("source", clip.source).put("duration", clip.durationMs)
                    .put("start", clip.startMs).put("end", clip.endMs)
                    .put("mute", clip.mute).put("saturation", clip.saturation.toDouble())
                    .put("rotation", clip.rotation).put("title", clip.title)
                    .put("titleAnimation", clip.titleAnimation).put("introMs", clip.introMs)
                    .put("hasAudio", clip.hasAudio).put("brightness", clip.brightness.toDouble()).put("contrast", clip.contrast.toDouble())
            }))
        return json
    }

    fun save(project: Project) {
        val json = document(project)
        val file = file(project)
        val stream = file.startWrite()
        try {
            stream.write(json.toString().encodeToByteArray())
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
    }

    fun delete(project: Project) = file(project).delete()
    private fun file(project: Project) = AtomicFile(File(directory, "${UUID.fromString(project.id)}.json"))

    private fun decode(json: JSONObject): Project {
        val edit = json.getJSONObject("adjustments")
        val clips = json.getJSONArray("clips")
        return Project(
            id = json.getString("id"),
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
                            layer.getDouble("opacity").toFloat(), layer.getInt("color"), layer.optString("font"), layer.optString("blend", "Normal"))
                    }
                }.orEmpty(),
                edit.optDouble("warmth", 0.0).toFloat(), edit.optDouble("vignette", 0.0).toFloat(),
                edit.optDouble("straighten", 0.0).toFloat(), edit.optDouble("aspectRatio", 0.0).toFloat(),
            ),
            overlay = json.optJSONObject("overlay")?.let {
                VideoOverlay(it.getString("source"), it.getLong("duration"), it.getDouble("scale").toFloat(), it.getBoolean("left"))
            },
            audioTracks = json.optJSONArray("audioTracks")?.let { tracks ->
                List(tracks.length()) { index ->
                    val track = tracks.getJSONObject(index)
                    AudioTrack(track.getString("source"), track.getString("title"), track.getLong("duration"),
                        track.getDouble("volume").toFloat(), track.getLong("start"))
                }
            }.orEmpty(),
            clips = List(clips.length()) { index ->
                val clip = clips.getJSONObject(index)
                Clip(clip.getString("source"), clip.getLong("duration"), clip.getLong("start"),
                    clip.getLong("end"), clip.getBoolean("mute"), clip.getDouble("saturation").toFloat(),
                    clip.optInt("rotation"), clip.optString("title"), clip.optString("titleAnimation", "Still"),
                    clip.optLong("introMs", 700), clip.optDouble("brightness", 0.0).toFloat(), clip.optDouble("contrast", 0.0).toFloat(),
                    clip.optBoolean("hasAudio", true))
            },
        )
    }
}

