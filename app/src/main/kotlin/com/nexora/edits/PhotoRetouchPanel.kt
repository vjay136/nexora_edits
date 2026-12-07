package com.nexora.edits

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nexora.editing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

internal class BrushSettings {
    var mode by mutableStateOf(BrushMode.Dodge)
    var radius by mutableFloatStateOf(.045f)
    var strength by mutableFloatStateOf(.7f)
    var anchor by mutableStateOf<BrushPoint?>(null)
    var picking by mutableStateOf(false)
}

@Composable
internal fun RetouchPanel(brush: BrushSettings, undo: ()->Unit, redo: ()->Unit, canUndo: Boolean, canRedo: Boolean,
    maskLayer:String?=null) {
    Text(maskLayer ?: "Retouch original image",style=MaterialTheme.typography.titleMedium)
    Text(if(maskLayer!=null) "Paint over the selected layer to hide or reveal its pixels." else "Paint on the source before cropping and grading.")
    WrapActions {
        (if(maskLayer==null) BrushMode.entries else listOf(BrushMode.Erase,BrushMode.Restore)).forEach { mode -> FilterChip(brush.mode==mode, {
            brush.mode=mode
            brush.picking=mode.samplesSource && brush.anchor==null
        }, {Text(when(mode) {
            BrushMode.RedEye -> "Red-eye"
            BrushMode.Whiten -> "Teeth whitening"
            BrushMode.SmoothSkin -> "Skin smoothing"
            BrushMode.EyeDetail -> "Eye detail"
            else -> mode.name
        })}) }
    }
    if (maskLayer==null && (brush.mode == BrushMode.Erase || brush.mode == BrushMode.Restore)) {
        Text("Erase hides the source. Restore reveals it. Export PNG or WebP to keep transparency.")
    }
    if (brush.mode.samplesSource) {
        OutlinedButton({brush.picking=true}) {Text(if(brush.picking) "Tap a sample on the image" else "Choose " + brush.mode.name.lowercase() + " sample")}
    }
    PreciseSlider("Brush radius (%)",brush.radius*100, .5f..25f,.5f,4.5f,
        {brush.radius=it/100},{brush.radius=it/100})
    PreciseSlider("Brush strength (%)",brush.strength*100,1f..100f,1f,70f,
        {brush.strength=it/100},{brush.strength=it/100})
    WrapActions {
        OutlinedButton(undo,enabled=canUndo){Text("Undo")}
        OutlinedButton(redo,enabled=canRedo){Text("Redo")}
    }
}

@Composable
internal fun RetouchCanvas(source: Bitmap?, strokes: List<RetouchStroke>, brush: BrushSettings, modifier: Modifier,
    canvasTag:String="Retouch source canvas",
    commit: (RetouchStroke)->Unit) {
    val latestCommit by rememberUpdatedState(commit)
    var draft by remember(source) { mutableStateOf(emptyList<BrushPoint>()) }
    var rendered by remember(source) { mutableStateOf(source) }
    LaunchedEffect(source,strokes) {
        if(source!=null) rendered=withContext(Dispatchers.Default){renderRetouch(source,strokes)}
    }
    Box(modifier.background(Color.Black),contentAlignment=Alignment.Center) {
        val bitmap=source ?: return@Box
        if (brush.mode == BrushMode.Erase || brush.mode == BrushMode.Restore || strokes.any { it.mode == BrushMode.Erase }) {
            Canvas(Modifier.fillMaxSize()) {
                val scale=min(size.width/bitmap.width,size.height/bitmap.height)
                val w=bitmap.width*scale
                val h=bitmap.height*scale
                val left=(size.width-w)/2
                val top=(size.height-h)/2
                val cell=12.dp.toPx()
                for(y in 0 until ceil(h/cell).toInt()) for(x in 0 until ceil(w/cell).toInt()) {
                    drawRect(if((x+y)%2==0) Color.DarkGray else Color.Gray, Offset(left+x*cell,top+y*cell),
                        Size(min(cell,w-x*cell),min(cell,h-y*cell)))
                }
            }
        }
        rendered?.let {Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Fit)}
        Canvas(Modifier.fillMaxSize().testTag(canvasTag)
            .pointerInput(bitmap,brush.mode,brush.radius,brush.strength,brush.picking) {
                val scale=min(size.width.toFloat()/bitmap.width,size.height.toFloat()/bitmap.height)
                val width=bitmap.width*scale
                val height=bitmap.height*scale
                val left=(size.width-width)/2
                val top=(size.height-height)/2
                fun position(p:Offset)=BrushPoint((p.x-left)/width,(p.y-top)/height)
                try { awaitEachGesture {
                    val down=awaitFirstDown()
                    val start=position(down.position)
                    if(start.x !in 0f..1f || start.y !in 0f..1f) return@awaitEachGesture
                    down.consume()
                    if(brush.mode.samplesSource && (brush.picking || brush.anchor==null)) {
                        brush.anchor=start
                        brush.picking=false
                        return@awaitEachGesture
                    }
                    var points= mutableListOf(start)
                    draft=points.toList()
                    var threshold=1.5f
                    while(true) {
                        val event=awaitPointerEvent()
                        val change=event.changes.firstOrNull { it.id==down.id } ?: break
                        if(change.isConsumed || event.changes.count {it.pressed}>1) break
                        val raw=position(change.position)
                        val point=BrushPoint(raw.x.coerceIn(0f,1f),raw.y.coerceIn(0f,1f))
                        val previous=points.last()
                        val distance=hypot((point.x-previous.x)*width,(point.y-previous.y)*height)
                        if(distance>=threshold || (!change.pressed && distance>.1f)) {
                            if(points.size>=MAX_BRUSH_POINTS) {
                                points=points.filterIndexed { i,_->i%2==0 }.toMutableList()
                                threshold*=1.6f
                            }
                            points.add(point)
                            draft=points.toList()
                        }
                        change.consume()
                        if(!change.pressed) {
                            latestCommit(RetouchStroke(brush.mode,brush.radius,brush.strength,points.toList(),
                                brush.anchor.takeIf {brush.mode.samplesSource}))
                            break
                        }
                    }
                    draft=emptyList()
                } } finally {draft=emptyList()}
            }) {
            val scale=min(size.width/bitmap.width,size.height/bitmap.height)
            val width=bitmap.width*scale
            val height=bitmap.height*scale
            fun mapped(p:BrushPoint)=Offset((size.width-width)/2+p.x*width,(size.height-height)/2+p.y*height)
            val radius=min(width,height)*brush.radius
            if(brush.mode.samplesSource) brush.anchor?.let {
                drawCircle(Color.Cyan,6.dp.toPx(),mapped(it),style=Stroke(2.dp.toPx()))
            }
            draft.zipWithNext().forEach { (a,b)->drawLine(Color.White.copy(alpha=.6f),mapped(a),mapped(b),2.dp.toPx()) }
            draft.lastOrNull()?.let {drawCircle(Color.White,radius,mapped(it),style=Stroke(1.dp.toPx()))}
        }
    }
}
