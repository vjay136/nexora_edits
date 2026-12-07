package com.nexora.edits

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.nexora.editing.*
import org.json.JSONArray
import org.json.JSONObject

internal fun MotionScene.encodeMotion() = JSONObject().put("duration", duration).put("background", background)
    .put("width",width).put("height",height).put("layers", JSONArray(layers.map { layer ->
        JSONObject().put("id",layer.id).put("kind",layer.kind).put("text",layer.text).put("color",layer.color)
            .put("keys",JSONArray(layer.keys.map { key ->
                val p = key.pose
                JSONArray(listOf(key.timeMs,p.x.toDouble(),p.y.toDouble(),p.scale.toDouble(),p.angle.toDouble(),p.alpha.toDouble(),key.easing.name))
            }))
    }))

internal fun JSONObject.decodeMotion(): MotionScene {
    val list = getJSONArray("layers")
    return MotionScene(getInt("duration"),getInt("background"),List(list.length()) { i ->
        val obj = list.getJSONObject(i)
        val keys = obj.getJSONArray("keys")
        MotionLayer(obj.getString("id"),obj.getString("kind"),obj.getString("text"),obj.getInt("color"),List(keys.length()) { j ->
            val row = keys.getJSONArray(j)
            fun value(n: Int) = row.getDouble(n).toFloat()
            MotionKey(row.getInt(0),Pose(value(1),value(2),value(3),value(4),value(5)),Easing.valueOf(row.getString(6)))
        })
    },getInt("width"),getInt("height"))
}

internal fun drawMotion(canvas: Canvas, scene: MotionScene, time: Int, width: Float, height: Float) {
    canvas.drawColor(scene.background)
    val unit = minOf(width,height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    scene.layers.forEach { layer ->
        val pose = layer.at(time)
        val save = canvas.save()
        canvas.translate(width*pose.x,height*pose.y)
        canvas.rotate(pose.angle)
        canvas.scale(pose.scale,pose.scale)
        paint.color = layer.color
        paint.alpha = ((layer.color ushr 24)*pose.alpha).toInt()
        val radius = unit * .13f
        when (layer.kind) {
            "Circle" -> canvas.drawCircle(0f,0f,radius,paint)
            "Rectangle" -> canvas.drawRoundRect(-radius*1.4f,-radius,radius*1.4f,radius,radius*.12f,radius*.12f,paint)
            "Text" -> {
                paint.typeface = Typeface.DEFAULT_BOLD
                paint.textSize = unit*.12f
                paint.textAlign = Paint.Align.CENTER
                val lines = layer.text.lines()
                val spacing = paint.textSize*1.18f
                lines.forEachIndexed { index,line -> canvas.drawText(line,0f,(index-(lines.size-1)/2f)*spacing-(paint.ascent()+paint.descent())/2,paint) }
            }
        }
        canvas.restoreToCount(save)
    }
}
