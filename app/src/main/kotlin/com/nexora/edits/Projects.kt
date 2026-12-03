package com.nexora.edits

import android.content.Context
import android.net.Uri
import android.util.AtomicFile
import com.nexora.editing.Clip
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

internal data class Project(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val photo: Uri? = null,
    val adjustments: PhotoEdit = PhotoEdit(),
    val clips: List<Clip> = emptyList(),
    val audioTracks: List<AudioTrack> = emptyList(),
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
                .put("flipped", edit.flipped).put("crop", edit.crop.toDouble()).put("caption", edit.caption))
            .put("audioTracks", JSONArray(project.audioTracks.map { track ->
                JSONObject().put("source", track.source).put("title", track.title)
                    .put("duration", track.durationMs).put("volume", track.volume.toDouble()).put("start", track.startMs)
            }))
            .put("clips", JSONArray(project.clips.map { clip ->
                JSONObject().put("source", clip.source).put("duration", clip.durationMs)
                    .put("start", clip.startMs).put("end", clip.endMs)
                    .put("mute", clip.mute).put("saturation", clip.saturation.toDouble())
                    .put("rotation", clip.rotation).put("title", clip.title)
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
            ),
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
                    clip.optInt("rotation"), clip.optString("title"))
            },
        )
    }
}

