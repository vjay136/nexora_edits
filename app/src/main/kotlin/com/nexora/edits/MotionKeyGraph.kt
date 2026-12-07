package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nexora.editing.MotionLayer
import kotlin.math.roundToInt

@Composable
internal fun MotionKeyGraph(layer:MotionLayer,duration:Int,cursor:Int,onSeek:(Int)->Unit) {
    val seek by rememberUpdatedState(onSeek)
    val values=remember(layer,duration){List(65){i->layer.at(duration*i/64).y}}
    val shape=RoundedCornerShape(8.dp)
    Canvas(Modifier.fillMaxWidth().height(76.dp).clip(shape).background(CreativeInk).border(1.dp,CreativeLine,shape)
        .semantics {contentDescription="Vertical position over time"}
        .pointerInput(duration){
            awaitEachGesture {
                val down=awaitFirstDown()
                fun choose(x:Float) {seek((duration*x/size.width).roundToInt().coerceIn(0,duration))}
                choose(down.position.x)
                down.consume()
                while(true) {
                    val change=awaitPointerEvent().changes.firstOrNull {it.id==down.id} ?: break
                    if(change.isConsumed) break
                    choose(change.position.x)
                    change.consume()
                    if(!change.pressed) break
                }
            }
        }) {
        val inset=5.dp.toPx()
        fun position(t:Float,y:Float)=Offset(inset+t*(size.width-2*inset),inset+y.coerceIn(0f,1f)*(size.height-2*inset))
        for(i in 1..5) drawLine(CreativeLine,Offset(size.width*i/6,0f),Offset(size.width*i/6,size.height))
        for(i in 1..3) drawLine(CreativeLine,Offset(0f,size.height*i/4),Offset(size.width,size.height*i/4))
        val curve=Path().apply {values.forEachIndexed {i,y->
            val p=position(i/64f,y)
            if(i==0) moveTo(p.x,p.y) else lineTo(p.x,p.y)
        }}
        drawPath(curve,CreativeViolet.copy(alpha=.22f),style=Stroke(6.dp.toPx()))
        drawPath(curve,CreativeViolet,style=Stroke(2.dp.toPx()))
        for(key in layer.keys) drawCircle(Color.White,3.dp.toPx(),position(key.timeMs.toFloat()/duration,key.pose.y))
        val x=position(cursor.toFloat()/duration,0f).x
        drawLine(CreativeCyan,Offset(x,0f),Offset(x,size.height),1.dp.toPx())
    }
}
