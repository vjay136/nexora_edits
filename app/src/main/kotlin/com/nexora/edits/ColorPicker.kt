package com.nexora.edits

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.core.graphics.ColorUtils
import kotlin.math.*
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ColorPickerButton(initial:Int,apply:(Int)->Unit){
    var open by remember{mutableStateOf(false)}
    OutlinedButton({open=true}){
        Box(Modifier.size(16.dp).background(Color(initial)));Spacer(Modifier.width(8.dp));Text("Custom color")
    }
    if(!open)return
    val first=remember(initial){FloatArray(3).also {AndroidColor.colorToHSV(initial,it)}}
    var hue by remember {mutableFloatStateOf(first[0])}
    var saturation by remember {mutableFloatStateOf(first[1])}
    var brightness by remember {mutableFloatStateOf(first[2])}
    var alpha by remember {mutableIntStateOf(AndroidColor.alpha(initial))}
    val argb=AndroidColor.HSVToColor(alpha,floatArrayOf(hue,saturation,brightness))
    var hex by remember {mutableStateOf("%08X".format(Locale.ROOT,initial))}
    fun sync(){hex="%08X".format(Locale.ROOT,AndroidColor.HSVToColor(alpha,floatArrayOf(hue,saturation,brightness)))}
    fun setColor(c:Int){
        val hsv=FloatArray(3);AndroidColor.colorToHSV(c,hsv);hue=hsv[0];saturation=hsv[1];brightness=hsv[2];alpha=AndroidColor.alpha(c)
    }
    val drag by rememberUpdatedState<(Float,Float)->Unit>{s,v->saturation=s;brightness=v;sync()}
    AlertDialog(onDismissRequest={open=false},title={Text("Choose color")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(4.dp)){
            var mode by remember { mutableStateOf("Wheel") }
            WrapActions { listOf("Wheel","Pad","RGB","HSL").forEach { name ->
                FilterChip(mode==name,{mode=name},{Text(name)})
            } }
            if(mode=="Wheel"){
                val updateWheel by rememberUpdatedState<(Float,Float)->Unit>{h,s->hue=h;saturation=s;sync()}
                Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
                    Canvas(Modifier.size(152.dp).semantics {contentDescription="Hue and saturation wheel"}.pointerInput(Unit){
                        awaitEachGesture {
                            val down=awaitFirstDown()
                            fun move(p:Offset){
                                val x=p.x-size.width/2f
                                val y=p.y-size.height/2f
                                val h=((Math.toDegrees(atan2(y,x).toDouble())+360.0)%360.0).toFloat()
                                updateWheel(h,(hypot(x,y)/(minOf(size.width,size.height).toFloat()/2f)).coerceIn(0f,1f))
                            }
                            move(down.position);down.consume()
                            do {val pointer=awaitPointerEvent().changes.first();move(pointer.position);pointer.consume()} while(pointer.pressed)
                        }
                    }){
                        val radius=size.minDimension/2
                        drawCircle(Brush.sweepGradient((0..6).map {Color.hsv((it*60%360).toFloat(),1f,brightness)},center),radius)
                        drawCircle(Brush.radialGradient(listOf(Color.hsv(0f,0f,brightness),Color.Transparent),center,radius),radius)
                        val a=Math.toRadians(hue.toDouble())
                        val marker=Offset(center.x+cos(a).toFloat()*radius*saturation,center.y+sin(a).toFloat()*radius*saturation)
                        drawCircle(Color.Black,6.dp.toPx(),marker,style=Stroke(3.dp.toPx()));drawCircle(Color.White,6.dp.toPx(),marker,style=Stroke(1.dp.toPx()))
                    }
                }
                Text("Brightness · ${(brightness*100).roundToInt()}%")
                Slider(brightness,{brightness=it;sync()})
            }
            if(mode=="Pad") {
            Canvas(Modifier.fillMaxWidth().height(108.dp).pointerInput(Unit){
                awaitEachGesture{
                    val down=awaitFirstDown()
                    fun move(p:Offset)=drag((p.x/size.width).coerceIn(0f,1f),(1-p.y/size.height).coerceIn(0f,1f))
                    move(down.position);down.consume()
                    do{val c=awaitPointerEvent().changes.first();move(c.position);c.consume()}while(c.pressed)
                }
            }){
                drawRect(Brush.horizontalGradient(listOf(Color.White,Color.hsv(hue.coerceAtMost(359.99f),1f,1f))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black)))
                val marker=Offset(saturation*size.width,(1-brightness)*size.height)
                drawCircle(Color.Black,8.dp.toPx(),marker,style=Stroke(3.dp.toPx()));drawCircle(Color.White,8.dp.toPx(),marker,style=Stroke(1.dp.toPx()))
            }
            Text("Hue · ${hue.toInt()}°")
            Slider(hue,{hue=it;sync()},valueRange=0f..359.99f)
            }
            if(mode=="HSL") {
                val current=FloatArray(3).also {ColorUtils.colorToHSL(argb,it)}
                var h by remember { mutableStateOf(current[0].roundToInt().toString()) }
                var sat by remember { mutableStateOf((current[1]*100).roundToInt().toString()) }
                var light by remember { mutableStateOf((current[2]*100).roundToInt().toString()) }
                OutlinedTextField(h,{h=it.take(5)},Modifier.fillMaxWidth(),label={Text("Hue degrees")},singleLine=true)
                OutlinedTextField(sat,{sat=it.take(5)},Modifier.fillMaxWidth(),label={Text("Saturation percent")},singleLine=true)
                OutlinedTextField(light,{light=it.take(5)},Modifier.fillMaxWidth(),label={Text("Lightness percent")},singleLine=true)
                val hv=h.toFloatOrNull();val sv=sat.toFloatOrNull();val lv=light.toFloatOrNull()
                val valid=hv!=null && hv in 0f..360f && sv!=null && sv in 0f..100f && lv!=null && lv in 0f..100f
                OutlinedButton(enabled=valid,onClick={
                    val rgb=ColorUtils.HSLToColor(floatArrayOf(hv!!%360f,sv!!/100f,lv!!/100f))
                    setColor((rgb and 0xffffff) or (alpha shl 24));sync()
                }) {Text("Apply HSL")}
            }
            Text("Opacity · ${(alpha*100/255)}%")
            Slider(alpha.toFloat(),{alpha=it.roundToInt();sync()},valueRange=0f..255f)
            OutlinedTextField(hex,{value->
                hex=value.trim().removePrefix("#").take(8).uppercase(Locale.ROOT)
                if(hex.matches(Regex("[0-9A-F]{8}")))setColor(hex.toLong(16).toInt())
            },label={Text("Hex · AARRGGBB")},singleLine=true)
            if(mode=="RGB") for((name,shift) in listOf("R" to 16,"G" to 8,"B" to 0)){
                val channel=(argb ushr shift) and 255
                Text("$name  $channel")
                Slider(channel.toFloat(),{n->setColor((argb and (255 shl shift).inv()) or (n.roundToInt() shl shift));sync()},valueRange=0f..255f)
            }
        }
    },confirmButton={Button({apply(hex.toLong(16).toInt());open=false},enabled=hex.matches(Regex("[0-9A-F]{8}"))){Text("Use color")}},dismissButton={TextButton({open=false}){Text("Cancel")}})
}
