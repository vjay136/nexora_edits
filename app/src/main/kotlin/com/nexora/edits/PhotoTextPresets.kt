package com.nexora.edits

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nexora.editing.PhotoLayer

private fun applyTextLook(current:PhotoLayer,name:String):PhotoLayer {
    val base=current.copy(textPath="Straight",textAlign="Center",textStyle="Regular",color=-1,
        shadow=false,gradient=false,highlight=false,outline=0f,underline=false,strike=false,lineSpacing=1f)
    return when(name) {
        "Neon" -> base.copy(textStyle="Bold italic",color=0xff82f4fc.toInt(),gradient=true,outline=.025f,shadow=true)
        "Lower third" -> base.copy(textStyle="Bold",textAlign="Left",highlight=true,y=.82f)
        "Editorial" -> base.copy(textStyle="Italic",color=0xffffdbb3.toInt(),lineSpacing=1.2f)
        else -> base
    }
}

@Composable
internal fun PhotoTextPresets(current:PhotoLayer,apply:(PhotoLayer)->Unit) {
    Text("Text presets",style=MaterialTheme.typography.titleSmall)
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        listOf(listOf("Minimal","Neon"),listOf("Lower third","Editorial")).forEach {pair ->
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                pair.forEach {name ->
                    val next=applyTextLook(current,name)
                    val shape=RoundedCornerShape(9.dp)
                    Column(Modifier.weight(1f).clip(shape).background(creativePanel)
                        .border(1.dp,if(next==current) CreativeViolet else CreativeLine,shape)
                        .clickable(role=Role.Button){apply(next)}.padding(6.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Canvas(Modifier.fillMaxWidth().height(33.dp)) {
                            val preview=next.copy(text=name)
                            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color=preview.color
                                typeface=Typeface.DEFAULT_BOLD
                            }
                            drawLayerText(drawContext.canvas.nativeCanvas,preview,size.width/2,size.height*.5f,
                                minOf(size.width*.78f,size.height*2.5f),paint)
                        }
                        Text(name,color=Color.White,style=MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
