package com.nexora.edits

import com.nexora.editing.Clip
import org.json.JSONArray
import org.json.JSONObject

internal fun Clip.documentClip(): JSONObject = JSONObject().put("source", source).put("duration", durationMs)
    .put("start", startMs).put("end", endMs).put("mute", mute).put("saturation", saturation.toDouble())
    .put("rotation", rotation).put("title", title).put("titleAnimation", titleAnimation).put("introMs", introMs)
    .put("imageMime", imageMime).put("style", style.document()).put("hasAudio", hasAudio)
    .put("brightness", brightness.toDouble()).put("contrast", contrast.toDouble())
    .apply { if (children.isNotEmpty()) { put("groupType", groupType); put("children", JSONArray(children.map { it.documentClip() })) } }

internal fun readDocumentClip(json: JSONObject, depth: Int = 0): Clip {
    val children = json.optJSONArray("children")
    if (children != null) require(depth < 2 && children.length() <= 30) { "Unsupported sequence depth or clip count" }
    return Clip(json.getString("source"), json.getLong("duration"), json.getLong("start"),
        json.getLong("end"), json.getBoolean("mute"), json.getDouble("saturation").toFloat(),
        json.optInt("rotation"), json.optString("title"), json.optString("titleAnimation", "Still"),
        json.optLong("introMs", 700), json.optDouble("brightness", 0.0).toFloat(), json.optDouble("contrast", 0.0).toFloat(),
        json.optBoolean("hasAudio", true), readClipStyle(json.optJSONObject("style")), json.optString("imageMime").takeIf { it.isNotBlank() },
        children?.let { list -> List(list.length()) { readDocumentClip(list.getJSONObject(it), depth + 1) } }.orEmpty(),
        json.optString("groupType", "Sequence"))
}
