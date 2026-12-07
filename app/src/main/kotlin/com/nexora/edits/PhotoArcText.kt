package com.nexora.edits

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.nexora.editing.PhotoLayer
import kotlin.math.max
import kotlin.math.roundToInt

internal fun highlightPaint(layer: PhotoLayer, fill: Paint) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color=if(Color.luminance(layer.color)>.45f) Color.BLACK else Color.WHITE
    alpha=(fill.alpha*.76f).roundToInt()
    blendMode=fill.blendMode
}

internal fun drawArcText(canvas:Canvas,layer:PhotoLayer,lines:List<String>,centerX:Float,centerY:Float,
    width:Float,spacing:Float,fill:Paint,outline:Paint?) {
    val circular=layer.textPath=="Circular"
    val sweep=if(circular) 330f else 110f
    val start=-90f-sweep/2
    val outer=width/2
    val cy=if(circular) centerY else centerY+outer*.76f
    for ((i,line) in lines.withIndex()) {
        if(line.isEmpty()) continue
        val radius=max(1f,outer-i*spacing)
        val available=radius*Math.toRadians(sweep.toDouble()).toFloat()
        val paint=Paint(fill)
        val measured=paint.measureText(line)
        if(measured<=0f) continue
        val scale=minOf(1f,available/measured)
        paint.textSize*=scale
        val length=paint.measureText(line)
        val offset=when(layer.textAlign) {
            "Left" -> 0f
            "Right" -> available-length
            else -> (available-length)/2
        }
        paint.textAlign=Paint.Align.LEFT
        val arcStart=start+Math.toDegrees((offset/radius).toDouble()).toFloat()
        val arcLength=Math.toDegrees((length/radius).toDouble()).toFloat()
        fun arc(radiusOffset:Float,thickness:Float,ink:Paint) {
            val rr=max(1f,radius+radiusOffset)
            ink.style=Paint.Style.STROKE
            ink.strokeWidth=thickness
            canvas.drawArc(RectF(centerX-rr,cy-rr,centerX+rr,cy+rr),arcStart,arcLength,false,ink)
        }
        if(layer.highlight) arc(-(paint.ascent()+paint.descent())/2,paint.descent()-paint.ascent(),highlightPaint(layer,paint))
        val path=Path().apply {
            addArc(RectF(centerX-radius,cy-radius,centerX+radius,cy+radius),start,sweep)
        }
        if(outline!=null) {
            val contour=Paint(outline).apply {
                textAlign=Paint.Align.LEFT
                textSize=paint.textSize
                strokeWidth*=scale
            }
            canvas.drawTextOnPath(line,path,offset,0f,contour)
        }
        canvas.drawTextOnPath(line,path,offset,0f,paint)
        val weight=max(1f,paint.textSize*.06f)
        if(layer.underline) arc(-paint.textSize*.1f,weight,Paint(paint))
        if(layer.strike) arc(paint.textSize*.29f,weight,Paint(paint))
    }
}
