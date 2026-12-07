package com.nexora.edits

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import com.nexora.editing.BrushPoint

internal fun drawMotionStroke(canvas:Canvas,points:List<BrushPoint>,width:Float,height:Float,paint:Paint,thickness:Float,fraction:Float) {
    if(points.isEmpty() || fraction<=0f) return
    val ink=Paint(paint).apply {
        style=Paint.Style.STROKE
        strokeWidth=minOf(width,height)*thickness
        strokeJoin=Paint.Join.ROUND
        strokeCap=Paint.Cap.ROUND
    }
    fun x(point:BrushPoint)=(point.x-.5f)*width
    fun y(point:BrushPoint)=(point.y-.5f)*height
    val first=points.first()
    val path=Path().apply {
        moveTo(x(first),y(first))
        for(i in 1 until points.size) lineTo(x(points[i]),y(points[i]))
    }
    val measure=PathMeasure(path,false)
    if(measure.length==0f) {
        ink.style=Paint.Style.FILL
        canvas.drawCircle(x(first),y(first),ink.strokeWidth/2,ink)
    } else if(fraction>=1f) canvas.drawPath(path,ink)
    else canvas.drawPath(Path().also {measure.getSegment(0f,measure.length*fraction,it,true)},ink)
}
