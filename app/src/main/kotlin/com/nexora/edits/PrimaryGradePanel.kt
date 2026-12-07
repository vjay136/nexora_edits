package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nexora.editing.*
import kotlin.math.*

@Composable
internal fun PrimaryGradePanel(edit:PhotoEdit,wheels:Boolean,preview:(PhotoEdit)->Unit,save:(PhotoEdit)->Unit) {
    val p=edit.grade.primaries
    fun changed(next:PrimaryGrade)=edit.copy(grade=edit.grade.copy(primaries=next))
    if(!wheels) {
        var control by rememberSaveable {mutableStateOf("Lift")}
        WrapActions { for(name in listOf("Lift","Gamma","Gain","Offset"))
            FilterChip(control==name,{control=name},{Text(name)}) }
        val value=when(control) {"Lift"->p.lift;"Gamma"->p.gamma;"Gain"->p.gain;else->p.offset}
        val range=when(control) {"Gamma"->.25f..4f;"Gain"->0f..4f;else->-.5f..0.5f}
        fun withValue(n:Float)=when(control) {
            "Lift"->p.copy(lift=n)
            "Gamma"->p.copy(gamma=n)
            "Gain"->p.copy(gain=n)
            else->p.copy(offset=n)
        }
        PreciseSlider(control,value,range,.01f,if(control=="Lift" || control=="Offset") 0f else 1f,
            {preview(changed(withValue(it)))},{save(changed(withValue(it)))})
        return
    }
    var zone by rememberSaveable {mutableStateOf("Shadows")}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        listOf("Shadows" to p.low,"Midtones" to p.mid,"Highlights" to p.high).forEach { (name,value) ->
            val shape=RoundedCornerShape(10.dp)
            Column(Modifier.weight(1f).background(CreativeSurface,shape)
                .border(1.dp,if(zone==name) CreativeViolet else CreativeLine,shape)
                .selectable(zone==name,onClick={zone=name}).padding(5.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                Canvas(Modifier.size(38.dp)) {
                    val r=size.minDimension*.46f
                    drawCircle(Brush.sweepGradient(listOf(Color.Red,Color.Yellow,Color.Green,Color.Cyan,Color.Blue,Color.Magenta,Color.Red),center),r)
                    drawCircle(Brush.radialGradient(listOf(Color.White,Color.Transparent),center,r),r)
                    val a=Math.toRadians(value.hue.toDouble())
                    val pos=center+Offset(cos(a).toFloat(),sin(a).toFloat())*r*value.strength
                    drawCircle(Color.Black,3.dp.toPx(),pos)
                    drawCircle(Color.White,2.dp.toPx(),pos)
                }
                Text(name,color=Color.White,style=MaterialTheme.typography.labelSmall)
            }
        }
    }
    val tint=when(zone) {"Shadows"->p.low;"Midtones"->p.mid;else->p.high}
    fun withTint(t:WheelTint)=changed(when(zone) {
        "Shadows"->p.copy(low=t)
        "Midtones"->p.copy(mid=t)
        else->p.copy(high=t)
    })
    TintWheel(zone,tint,{preview(withTint(it))},{save(withTint(it))})
    PreciseSlider("Wheel hue (degrees)",tint.hue,0f..360f,1f,0f,
        {preview(withTint(tint.copy(hue=it)))},{save(withTint(tint.copy(hue=it)))})
    PreciseSlider("Wheel strength (%)",tint.strength*100,0f..100f,1f,0f,
        {preview(withTint(tint.copy(strength=it/100)))},{save(withTint(tint.copy(strength=it/100)))})
    if(tint.strength>0f) TextButton({save(withTint(WheelTint()))}) {Text("Reset " + zone.lowercase() + " wheel")}
}

@Composable
private fun TintWheel(zone:String,tint:WheelTint,preview:(WheelTint)->Unit,save:(WheelTint)->Unit) {
    val update by rememberUpdatedState(preview)
    val commit by rememberUpdatedState(save)
    val current by rememberUpdatedState(tint)
    val colors=listOf(Color.Red,Color.Yellow,Color.Green,Color.Cyan,Color.Blue,Color.Magenta,Color.Red)
    Canvas(Modifier.fillMaxWidth().height(164.dp).testTag("Tonal color wheel").pointerInput(zone) {
        awaitEachGesture {
            val down=awaitFirstDown()
            val center=Offset(size.width/2f,size.height/2f)
            val radius=min(size.width,size.height)*.44f
            if((down.position-center).getDistance()>radius) return@awaitEachGesture
            val initial=current
            fun colorAt(pos:Offset):WheelTint {
                val d=pos-center
                val hue=((Math.toDegrees(atan2(d.y,d.x).toDouble())+360)%360).toFloat()
                return WheelTint(hue,(d.getDistance()/radius).coerceIn(0f,1f))
            }
            down.consume()
            update(colorAt(down.position))
            while(true) {
                val change=awaitPointerEvent().changes.firstOrNull {it.id==down.id}
                if(change==null || change.isConsumed) {update(initial);break}
                val result=colorAt(change.position)
                change.consume()
                if(!change.pressed) {commit(result);break}
                update(result)
            }
        }
    }) {
        val radius=size.minDimension*.44f
        drawCircle(Brush.sweepGradient(colors,center),radius)
        drawCircle(Brush.radialGradient(listOf(Color.White,Color.Transparent),center,radius),radius)
        val radians=Math.toRadians(tint.hue.toDouble())
        val point=center+Offset(cos(radians).toFloat(),sin(radians).toFloat())*radius*tint.strength
        drawCircle(Color.Black,7.dp.toPx(),point,style=Stroke(3.dp.toPx()))
        drawCircle(Color.White,7.dp.toPx(),point,style=Stroke(1.dp.toPx()))
    }
}
