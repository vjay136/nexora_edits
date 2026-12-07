package com.nexora.edits

import org.json.JSONArray
import org.json.JSONObject
import com.nexora.editing.*

private fun TransitionEdge.document() = JSONObject().put("kind", kind.name).put("duration", durationMs)
private fun readEdge(json: JSONObject?) = TransitionEdge(
    CutTransition.entries.firstOrNull { it.name == json?.optString("kind") } ?: CutTransition.NONE,
    (json?.optLong("duration", 300) ?: 300L).coerceIn(1, 5000))

internal fun ClipStyle.document() = JSONObject().put("look", look).put("gain", gain.toDouble())
    .put("lut",lut).put("lutName",lutName).put("lutStrength",lutStrength.toDouble())
    .put("entrance", entrance.document()).put("exit", exit.document())
    .put("flipX", flipX).put("flipY", flipY).put("speed", speed.toDouble()).put("markers", JSONArray(markers))
    .put("effects",JSONArray(effects.map {JSONArray(listOf(it.name,it.amount.toDouble(),it.radius.toDouble(),it.enabled))}))
    .put("frame", JSONObject().put("aspect",frame.aspect.name).put("fit",frame.fit).put("zoom",frame.zoom.toDouble())
        .put("x",frame.x.toDouble()).put("y",frame.y.toDouble()))
    .put("speedPoints", JSONArray(speedPoints.map { JSONArray(listOf(it.sourceMs, it.rate.toDouble(), it.rampIn)) }))
    .put("subtitles",JSONArray(subtitles.map { JSONArray(listOf(it.start,it.end,it.text)) }))
    .put("motion", JSONArray(motion.map { point ->
        val value = point.value
        JSONObject().put("time", point.timeMs).put("x", value.x.toDouble()).put("y", value.y.toDouble())
            .put("scale", value.scale.toDouble()).put("angle", value.angle.toDouble()).put("opacity", value.opacity.toDouble())
            .put("ease", point.easing.name).put("x1", point.x1.toDouble()).put("y1", point.y1.toDouble())
            .put("x2", point.x2.toDouble()).put("y2", point.y2.toDouble())
    }))

internal fun readClipStyle(json: JSONObject?): ClipStyle {
    if (json == null) return ClipStyle()
    val points = json.optJSONArray("motion") ?: JSONArray()
    val markers = json.optJSONArray("markers") ?: JSONArray()
    return ClipStyle(
        lut=json.optString("lut"),lutName=json.optString("lutName"),lutStrength=json.optDouble("lutStrength",1.0).toFloat(),
        effects=json.optJSONArray("effects")?.let {a->require(a.length()<=8);List(a.length()){i-> val e=a.getJSONArray(i);StudioEffect(e.getString(0),e.getDouble(1).toFloat(),e.getDouble(2).toFloat(),e.getBoolean(3))}}.orEmpty(),
        subtitles=json.optJSONArray("subtitles")?.let {a-> List(a.length()){i->val c=a.getJSONArray(i);Subtitle(c.getLong(0),c.getLong(1),c.getString(2))} }.orEmpty(),
        frame = json.optJSONObject("frame")?.let { f -> ClipFrame(
            FrameAspect.entries.firstOrNull { it.name == f.optString("aspect") } ?: FrameAspect.SOURCE,
            f.optBoolean("fit"), f.optDouble("zoom",1.0).toFloat(), f.optDouble("x",0.0).toFloat(), f.optDouble("y",0.0).toFloat())
        } ?: ClipFrame(),
        speedPoints = json.optJSONArray("speedPoints")?.let { points ->
            List(points.length()) { i ->
                val point = points.getJSONArray(i)
                SpeedPoint(point.getLong(0), point.getDouble(1).toFloat(), point.optBoolean(2))
            }
        }.orEmpty(),
        entrance = readEdge(json.optJSONObject("entrance")), exit = readEdge(json.optJSONObject("exit")),
        motion = List(points.length()) { index ->
            val p = points.getJSONObject(index)
            fun number(key: String, default: Double) = p.optDouble(key, default).toFloat()
            MotionPoint(p.getLong("time"), Transform(number("x", 0.0), number("y", 0.0), number("scale", 1.0),
                number("angle", 0.0), number("opacity", 1.0)),
                VideoEasing.entries.firstOrNull { it.name == p.optString("ease") } ?: VideoEasing.LINEAR,
                number("x1", .25), number("y1", .1), number("x2", .25), number("y2", 1.0))
        },
        markers = List(markers.length()) { markers.getLong(it) },
        look = json.optString("look", "Original"), gain = json.optDouble("gain", 1.0).toFloat(),
        flipX = json.optBoolean("flipX"), flipY = json.optBoolean("flipY"),
        speed = json.optDouble("speed", 1.0).toFloat(),
    )
}

internal fun VideoOutput.document() = JSONObject().put("height", height).put("fps", fpsLimit)
    .put("mime", mime).put("bitrate", bitrate).put("audioBitrate", audioBitrate).put("audioSampleRate", audioSampleRate)

internal fun readVideoOutput(json: JSONObject?): VideoOutput {
    if (json == null) return VideoOutput()
    return VideoOutput(json.optInt("height").takeIf { it in 16..4320 }, json.optInt("fps").takeIf { it in 1..240 },
        json.optString("mime", VideoOutput().mime), json.optInt("bitrate").takeIf { it in 128000..120000000 },
        json.optInt("audioBitrate").takeIf { it in 32000..320000 },
        json.optInt("audioSampleRate").takeIf { it in setOf(32000,44100,48000) })
}

internal fun VideoOverlay.document() = JSONObject().put("source", source).put("duration", durationMs)
    .put("placement", placement.name).put("x", centerX.toDouble()).put("y", centerY.toDouble()).put("angle", angle.toDouble())
    .put("scale", scale.toDouble()).put("left", left).put("bottom", bottom).put("visible", visible)
    .put("opacity", opacity.toDouble()).put("name", name).put("locked", locked).put("imageMime", imageMime).put("in", inMs).put("out", outMs)

internal fun readVideoOverlay(json: JSONObject) = VideoOverlay(json.getString("source"), json.getLong("duration"),
    json.getDouble("scale").toFloat(), json.optBoolean("left"), json.optBoolean("bottom"),
    json.optBoolean("visible", true), json.optDouble("opacity", 1.0).toFloat(), json.optString("name", "Overlay"),
    json.optBoolean("locked"), json.optLong("in"), json.optLong("out", Long.MAX_VALUE), json.optString("imageMime").takeIf { it.isNotBlank() },
    LayerPlacement.entries.firstOrNull { it.name == json.optString("placement") } ?: LayerPlacement.CORNER,
    json.optDouble("x", .5).toFloat(), json.optDouble("y", .5).toFloat(), json.optDouble("angle", 0.0).toFloat())
