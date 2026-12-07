package com.nexora.edits

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.nexora.editing.*
import org.json.JSONArray
import org.json.JSONObject

internal fun MotionScene.encodeMotion() = JSONObject().put("duration", duration).put("background", background)
    .put("optimizeGif",optimizeGif).put("preservePalette",preservePalette).put("pingPong",pingPong).put("width",width).put("height",height).put("layers", JSONArray(layers.map { layer ->
        JSONObject().put("parent",layer.parentId).put("visible",layer.visible).put("mask",layer.mask).put("titleEffect",layer.titleEffect).put("titleDuration",layer.titleDuration).put("titleDelay",layer.titleDelay).put("source",layer.source).put("id",layer.id).put("kind",layer.kind).put("text",layer.text).put("color",layer.color)
            .put("stroke",JSONArray(layer.stroke.map {JSONArray(listOf(it.x.toDouble(),it.y.toDouble()))}))
            .put("strokeWidth",layer.strokeWidth.toDouble()).put("trace",layer.trace)
            .put("keys",JSONArray(layer.keys.map { key ->
                val p = key.pose
                JSONArray(listOf(key.timeMs,p.x.toDouble(),p.y.toDouble(),p.scale.toDouble(),p.angle.toDouble(),p.alpha.toDouble(),key.easing.name,p.stretchX.toDouble(),p.stretchY.toDouble(),p.anchorX.toDouble(),p.anchorY.toDouble(),p.maskX.toDouble(),p.maskY.toDouble(),p.maskSize.toDouble()))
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
            MotionKey(row.getInt(0),Pose(value(1),value(2),value(3),value(4),value(5),
                row.optDouble(7,1.0).toFloat(),row.optDouble(8,1.0).toFloat(),row.optDouble(9,0.0).toFloat(),row.optDouble(10,0.0).toFloat(),
                row.optDouble(11,0.0).toFloat(),row.optDouble(12,0.0).toFloat(),row.optDouble(13,.15).toFloat()),Easing.valueOf(row.getString(6)))
        },obj.optString("source"),obj.optString("parent"),obj.optBoolean("visible",true),obj.optString("mask","None"),obj.optString("titleEffect","Still"),obj.optInt("titleDuration",800),obj.optInt("titleDelay",0),
            obj.optJSONArray("stroke")?.let {arr->require(arr.length()<=1024);List(arr.length()){n->arr.getJSONArray(n).let {p->BrushPoint(p.getDouble(0).toFloat(),p.getDouble(1).toFloat())}}}.orEmpty(),
            obj.optDouble("strokeWidth",.025).toFloat(),obj.optBoolean("trace"))
    },getInt("width"),getInt("height"),optBoolean("pingPong",false),optBoolean("optimizeGif",false),optBoolean("preservePalette",false))
}

internal fun drawMotion(canvas: Canvas, scene: MotionScene, time: Int, width: Float, height: Float, media: Map<String,MotionMedia> = emptyMap()) {
    canvas.drawColor(scene.background)
    val unit = minOf(width,height)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    scene.layers.forEach { layer ->
        val parents = scene.ancestors(layer)
        if (!layer.visible || parents.any { !it.visible }) return@forEach
        val pose = layer.at(time)
        val save = canvas.save()
        var inheritedAlpha = 1f
        fun transform(p:Pose) {
            canvas.translate(width*p.x,height*p.y)
            canvas.rotate(p.angle)
            canvas.scale(p.scale*p.stretchX,p.scale*p.stretchY)
            canvas.translate(-p.anchorX*unit,-p.anchorY*unit)
        }
        for (parent in parents) {
            val p=parent.at(time)
            transform(p)
            canvas.translate(-width/2,-height/2)
            inheritedAlpha *= p.alpha
        }
        transform(pose)
        val maskRadius=pose.maskSize*unit
        val mx=pose.maskX*unit
        val my=pose.maskY*unit
        when(layer.mask) {
            "Circle" -> canvas.clipPath(android.graphics.Path().apply { addCircle(mx,my,maskRadius,android.graphics.Path.Direction.CW) })
            "Box" -> canvas.clipRect(mx-maskRadius,my-maskRadius,mx+maskRadius,my+maskRadius)
        }
        paint.style=Paint.Style.FILL
        paint.color = layer.color
        paint.alpha = ((layer.color ushr 24)*pose.alpha*inheritedAlpha).toInt()
        val radius = unit * .13f
        when (layer.kind) {
            "Circle" -> canvas.drawCircle(0f,0f,radius,paint)
            "Rectangle" -> canvas.drawRoundRect(-radius*1.4f,-radius,radius*1.4f,radius,radius*.12f,radius*.12f,paint)
            "Image","GIF" -> media[layer.source]?.draw(canvas,time,unit,paint.alpha)
            "Frame" -> {
                paint.style=Paint.Style.STROKE;paint.strokeWidth=unit*.018f
                canvas.drawRoundRect(-radius*2f,-radius*1.5f,radius*2f,radius*1.5f,radius*.14f,radius*.14f,paint)
            }
            "Star","Arrow","Heart" -> {
                val path=android.graphics.Path()
                when(layer.kind) {
                    "Star" -> for(i in 0 until 10){
                        val angle=i*Math.PI/5-Math.PI/2;val distance=if(i%2==0)radius else radius*.45f
                        val x=(kotlin.math.cos(angle)*distance).toFloat();val y=(kotlin.math.sin(angle)*distance).toFloat()
                        if(i==0)path.moveTo(x,y) else path.lineTo(x,y)
                    }
                    "Arrow" -> {path.moveTo(-radius,-radius*.3f);path.lineTo(0f,-radius*.3f);path.lineTo(0f,-radius);path.lineTo(radius,0f);path.lineTo(0f,radius);path.lineTo(0f,radius*.3f);path.lineTo(-radius,radius*.3f)}
                    else -> {path.moveTo(0f,radius);path.cubicTo(-2f*radius,-radius*.4f,-radius,-1.6f*radius,0f,-radius*.5f);path.cubicTo(radius,-1.6f*radius,2f*radius,-radius*.4f,0f,radius)}
                }
                path.close();canvas.drawPath(path,paint)
            }
            "Drawing" -> drawMotionStroke(canvas,layer.stroke,width,height,paint,layer.strokeWidth,if(layer.trace)((time-layer.titleDelay).toFloat()/layer.titleDuration).coerceIn(0f,1f) else 1f)
            "Text" -> drawMotionTitle(canvas,layer,time,unit,paint)
        }
        canvas.restoreToCount(save)
    }
}
