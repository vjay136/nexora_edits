package com.nexora.edits

import com.nexora.editing.PhotoGrade
import com.nexora.editing.ColorBand
import com.nexora.editing.ToneCurve
import com.nexora.editing.PrimaryGrade
import com.nexora.editing.WheelTint
import org.json.JSONArray
import org.json.JSONObject

private fun ToneCurve.toDocument() = JSONArray(listOf(low, mid, high))
private fun WheelTint.document()=JSONArray(listOf(hue.toDouble(),strength.toDouble()))

internal fun PhotoGrade.toDocument(): JSONObject = JSONObject()
    .put("primaries", JSONObject().put("lift",primaries.lift.toDouble()).put("gamma",primaries.gamma.toDouble())
        .put("gain",primaries.gain.toDouble()).put("offset",primaries.offset.toDouble())
        .put("low",primaries.low.document()).put("mid",primaries.mid.document()).put("high",primaries.high.document()))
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
        }, decodePrimaries(json.optJSONObject("primaries")))
}

private fun decodePrimaries(obj:JSONObject?):PrimaryGrade {
    if(obj==null) return PrimaryGrade()
    fun value(key:String,neutral:Float,min:Float,max:Float)=obj.optDouble(key,neutral.toDouble()).toFloat()
        .takeIf {it.isFinite()}?.coerceIn(min,max) ?: neutral
    fun wheel(key:String):WheelTint {
        val a=obj.optJSONArray(key) ?: return WheelTint()
        val hue=a.optDouble(0,0.0).toFloat().takeIf {it.isFinite()}?.coerceIn(0f,360f) ?: 0f
        val strength=a.optDouble(1,0.0).toFloat().takeIf {it.isFinite()}?.coerceIn(0f,1f) ?: 0f
        return WheelTint(hue,strength)
    }
    return PrimaryGrade(value("lift",0f,-.5f,.5f),value("gamma",1f,.25f,4f),value("gain",1f,0f,4f),
        value("offset",0f,-.5f,.5f),wheel("low"),wheel("mid"),wheel("high"))
}
