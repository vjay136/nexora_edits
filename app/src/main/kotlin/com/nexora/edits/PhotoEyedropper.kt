package com.nexora.edits

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.min

internal data class PhotoSample(val x:Int,val y:Int,val color:Int)

internal fun samplePhotoPreview(bitmap:Bitmap,x:Float,y:Float,viewWidth:Int,viewHeight:Int):PhotoSample? {
    val scale=min(viewWidth.toFloat()/bitmap.width,viewHeight.toFloat()/bitmap.height)
    if(scale<=0f) return null
    val px=(x-(viewWidth-bitmap.width*scale)/2)/scale
    val py=(y-(viewHeight-bitmap.height*scale)/2)/scale
    if(px<0 || py<0 || px>=bitmap.width || py>=bitmap.height) return null
    val column=px.toInt()
    val row=py.toInt()
    return PhotoSample(column,row,bitmap.getPixel(column,row))
}

@Composable
internal fun PhotoEyedropper(bitmap:Bitmap,apply:((Int)->Unit)?,dismiss:()->Unit) {
    val context=LocalContext.current
    var sample by remember(bitmap){mutableStateOf<PhotoSample?>(null)}
    val hex=sample?.let {String.format(Locale.US,"#%08X",it.color)}
    AlertDialog(onDismissRequest=dismiss,title={Text("Preview eyedropper")},text={
        Column(Modifier.fillMaxWidth().heightIn(max=350.dp).verticalScroll(rememberScrollState())) {
            Text("Tap or drag over the rendered image.")
            Box(Modifier.fillMaxWidth().height(160.dp).background(Color.DarkGray)) {
                Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
                Canvas(Modifier.fillMaxSize().testTag("Eyedropper image").pointerInput(bitmap) {
                    awaitEachGesture {
                        val down=awaitFirstDown()
                        val initial=samplePhotoPreview(bitmap,down.position.x,down.position.y,size.width,size.height)
                            ?: return@awaitEachGesture
                        sample=initial
                        down.consume()
                        while(true) {
                            val change=awaitPointerEvent().changes.firstOrNull {it.id==down.id} ?: break
                            if(change.isConsumed) break
                            samplePhotoPreview(bitmap,change.position.x,change.position.y,size.width,size.height)?.let {sample=it}
                            change.consume()
                            if(!change.pressed) break
                        }
                    }
                }) {
                    sample?.let {
                        val scale=min(size.width/bitmap.width,size.height/bitmap.height)
                        val point=Offset((size.width-bitmap.width*scale)/2+(it.x+.5f)*scale,
                            (size.height-bitmap.height*scale)/2+(it.y+.5f)*scale)
                        drawCircle(Color.Black,8.dp.toPx(),point,style=Stroke(3.dp.toPx()))
                        drawCircle(Color.White,8.dp.toPx(),point,style=Stroke(1.dp.toPx()))
                    }
                }
            }
            if(hex!=null) {
                Text("ARGB " + hex)
                TextButton({
                    val clipboard=context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Photo ARGB",hex))
                }) {Text("Copy ARGB")}
            }
        }
    },confirmButton={
        if(apply!=null) Button({sample?.let {apply(it.color)}},enabled=sample!=null){Text("Use color and alpha")}
        else TextButton(dismiss){Text("Done")}
    },dismissButton={if(apply!=null) TextButton(dismiss) {Text("Cancel")}})
}
