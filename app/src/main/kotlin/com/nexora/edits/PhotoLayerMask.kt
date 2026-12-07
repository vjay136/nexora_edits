package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import com.nexora.editing.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

internal fun encodeLayerMask(items:List<LayerMaskStroke>)=JSONArray().apply {
    for(item in items) put(JSONObject().put("brush",encodeRetouch(listOf(item.stroke)))
        .put("x",item.x.toDouble()).put("y",item.y.toDouble()).put("scale",item.scale.toDouble())
        .put("rotation",item.rotationDegrees.toDouble()).put("aspect",item.aspect.toDouble()))
}

internal fun decodeLayerMask(json:JSONArray?)=buildList {
    if(json==null) return@buildList
    for(i in 0 until minOf(json.length(),MAX_RETOUCH_STROKES)) {
        val obj=json.optJSONObject(i) ?: continue
        val stroke=decodeRetouch(obj.optJSONArray("brush")).singleOrNull() ?: continue
        if(stroke.mode!=BrushMode.Erase && stroke.mode!=BrushMode.Restore) continue
        val x=obj.optDouble("x")
        val y=obj.optDouble("y")
        val scale=obj.optDouble("scale")
        val angle=obj.optDouble("rotation")
        val aspect=obj.optDouble("aspect")
        if(x !in 0.0..1.0 || y !in 0.0..1.0 || scale !in .001..2.0 || angle !in -180.0..180.0
            || !aspect.isFinite() || aspect<=0.0) continue
        add(LayerMaskStroke(stroke,x.toFloat(),y.toFloat(),scale.toFloat(),angle.toFloat(),aspect.toFloat()))
    }
}

/** Positions and radii follow their layer through moves, rotation, rescaling and canvas aspect changes. */
internal fun applyLayerMask(bitmap:Bitmap,layer:PhotoLayer) {
    val mask=Bitmap.createBitmap(bitmap.width,bitmap.height,Bitmap.Config.ARGB_8888)
    try {
        mask.eraseColor(Color.WHITE)
        val maskCanvas=Canvas(mask)
        val w=bitmap.width.toFloat()
        val h=bitmap.height.toFloat()
        for(item in layer.mask) {
            val stroke=item.stroke
            val ratio=layer.scale/item.scale
            val angle=Math.toRadians((layer.rotationDegrees-item.rotationDegrees).toDouble())
            val c=cos(angle).toFloat()
            val s=sin(angle).toFloat()
            val radius=max(.5f,stroke.radius*min(1f,1f/item.aspect)*ratio*w)
            val ink=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style=Paint.Style.STROKE
                strokeCap=Paint.Cap.ROUND
                strokeJoin=Paint.Join.ROUND
                strokeWidth=2*radius
                maskFilter=BlurMaskFilter(max(.2f,radius*.16f),BlurMaskFilter.Blur.NORMAL)
                alpha=(stroke.strength*255).roundToInt().coerceIn(0,255)
                blendMode=if(stroke.mode==BrushMode.Erase) BlendMode.DST_OUT else BlendMode.SRC_OVER
            }
            val path=Path()
            for((index,p) in stroke.points.withIndex()) {
                val dx=(p.x-item.x)*ratio*w
                val dy=(p.y-item.y)*ratio*w/item.aspect
                val x=layer.x*w+dx*c-dy*s
                val y=layer.y*h+dx*s+dy*c
                if(stroke.points.size==1) {
                    ink.style=Paint.Style.FILL
                    maskCanvas.drawCircle(x,y,radius,ink)
                } else if(index==0) path.moveTo(x,y) else path.lineTo(x,y)
            }
            if(stroke.points.size>1) maskCanvas.drawPath(path,ink)
        }
        val bounds=Rect(0,0,bitmap.width,bitmap.height)
        Canvas(bitmap).drawBitmap(mask,bounds,bounds,Paint().apply {blendMode=BlendMode.DST_IN})
    } finally {mask.recycle()}
}
