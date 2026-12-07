package com.nexora.edits

import com.nexora.editing.PhotoGrade
import com.nexora.editing.ColorBand
import com.nexora.editing.ToneCurve
import org.json.JSONArray
import org.json.JSONObject

private fun ToneCurve.toDocument() = JSONArray(listOf(low, mid, high))

internal fun PhotoGrade.toDocument(): JSONObject = JSONObject()
    .put("exposure", exposure.toDouble()).put("vibrance", vibrance.toDouble())
    .put("tint", tint.toDouble()).put("shadows", shadows.toDouble()).put("highlights", highlights.toDouble())
    .put("whites", whites.toDouble()).put("blacks", blacks.toDouble())
    .put("master", master.toDocument()).put("red", red.toDocument())
    .put("green", green.toDocument()).put("blue", blue.toDocument())
    .put("bands", JSONArray(bands.map { JSONArray(listOf(it.hue.toDouble(),it.saturation.toDouble(),it.lightness.toDouble())) }))

internal fun decodeGrade(json: JSONObject?): PhotoGrade {
    if (json == null) return PhotoGrade()
    fun amount(name: String, limit: Float = 1f): Float =
        json.optDouble(name, 0.0).toFloat().takeIf { it.isFinite() }?.coerceIn(-limit, limit) ?: 0f
    fun curve(name: String): ToneCurve {
        val values = json.optJSONArray(name) ?: return ToneCurve()
        return ToneCurve(values.optInt(0,64).coerceIn(0,255), values.optInt(1,128).coerceIn(0,255), values.optInt(2,192).coerceIn(0,255))
    }
    return PhotoGrade(amount("exposure",3f), amount("tint"), amount("vibrance"), amount("shadows"),
        amount("highlights"), amount("whites"), amount("blacks"), curve("master"), curve("red"), curve("green"), curve("blue"),
        List(6) { index ->
            val band = json.optJSONArray("bands")?.optJSONArray(index)
            fun component(i: Int, limit: Float): Float =
                band?.optDouble(i,0.0)?.toFloat()?.takeIf { it.isFinite() }?.coerceIn(-limit,limit) ?: 0f
            ColorBand(component(0,60f),component(1,1f),component(2,1f))
        })
}
