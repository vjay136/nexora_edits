package com.nexora.edits

import android.graphics.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import com.nexora.editing.PhotoCanvas

internal fun correctPerspective(w:Int,h:Int,frame:PhotoCanvas):Matrix {
    val width=w.toFloat();val height=h.toFloat()
    val top=frame.vertical.coerceAtLeast(0f)*width
    val bottom=(-frame.vertical).coerceAtLeast(0f)*width
    val left=frame.horizontal.coerceAtLeast(0f)*height
    val right=(-frame.horizontal).coerceAtLeast(0f)*height
    val source=floatArrayOf(top,left,width-top,right,width-bottom,height-right,bottom,height-left)
    val dest=floatArrayOf(0f,0f,width,0f,width,height,0f,height)
    return Matrix().also { check(it.setPolyToPoly(source,0,dest,0,4)) }
}

internal fun applyPhotoCanvas(source:Bitmap,frame:PhotoCanvas):Bitmap {
    if(frame.ratio==0f && frame.border==0f) return source
    val edge=maxOf(source.width,source.height)
    val ratio=if(frame.ratio==0f) source.width.toFloat()/source.height else frame.ratio
    val w=if(ratio>=1f)edge else (edge*ratio).toInt().coerceAtLeast(1)
    val h=if(ratio<=1f)edge else (edge/ratio).toInt().coerceAtLeast(1)
    val inset=minOf(w,h)*frame.border
    val scale=minOf((w-2*inset)/source.width,(h-2*inset)/source.height)
    val halfW=source.width*scale/2;val halfH=source.height*scale/2
    return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also { output->
        Canvas(output).apply {
            drawColor(frame.color)
            drawBitmap(source,null,RectF(w/2f-halfW,h/2f-halfH,w/2f+halfW,h/2f+halfH),Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }
}

@Composable
internal fun PhotoCanvasPanel(value:PhotoCanvas,preview:(PhotoCanvas)->Unit,save:(PhotoCanvas)->Unit) {
    var open by remember {mutableStateOf(false)}
    OutlinedButton({open=!open}) {Text(if(open)"Close canvas settings" else "Perspective and canvas")}
    if(!open)return
    LayerSlider("Vertical perspective",value.vertical,-.35f.. .35f,{preview(value.copy(vertical=it))}){save(value.copy(vertical=it))}
    LayerSlider("Horizontal perspective",value.horizontal,-.35f.. .35f,{preview(value.copy(horizontal=it))}){save(value.copy(horizontal=it))}
    Text("Fit photo to canvas")
    WrapActions { listOf("Source" to 0f,"Square" to 1f,"Portrait" to .8f,"Story" to 9f/16,"Wide" to 16f/9).forEach { (name,ratio)->
        FilterChip(value.ratio==ratio,{save(value.copy(ratio=ratio))},{Text(name)})
    } }
    LayerSlider("Border width",value.border,0f.. .35f,{preview(value.copy(border=it))}){save(value.copy(border=it))}
    Text("Canvas color")
    ColorPickerButton(value.color){save(value.copy(color=it))}
    TextButton({save(PhotoCanvas())},enabled=value!=PhotoCanvas()){Text("Reset perspective and canvas")}
}
