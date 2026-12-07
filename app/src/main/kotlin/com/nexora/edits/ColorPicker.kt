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
            Text("Opacity · ${(alpha*100/255)}%")
            Slider(alpha.toFloat(),{alpha=it.roundToInt();sync()},valueRange=0f..255f)
            OutlinedTextField(hex,{value->
                hex=value.trim().removePrefix("#").take(8).uppercase(Locale.ROOT)
                if(hex.matches(Regex("[0-9A-F]{8}")))setColor(hex.toLong(16).toInt())
            },label={Text("Hex · AARRGGBB")},singleLine=true)
            for((name,shift) in listOf("R" to 16,"G" to 8,"B" to 0)){
                val channel=(argb ushr shift) and 255
                Text("$name  $channel")
                Slider(channel.toFloat(),{n->setColor((argb and (255 shl shift).inv()) or (n.roundToInt() shl shift));sync()},valueRange=0f..255f)
            }
        }
    },confirmButton={Button({apply(hex.toLong(16).toInt());open=false},enabled=hex.matches(Regex("[0-9A-F]{8}"))){Text("Use color")}},dismissButton={TextButton({open=false}){Text("Cancel")}})
}
