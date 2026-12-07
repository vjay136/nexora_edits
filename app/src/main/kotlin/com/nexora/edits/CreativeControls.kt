package com.nexora.edits

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

internal val CreativeInk=Color(0xFF090A14)
internal val CreativeSurface=Color(0xFF151726)
internal val CreativeLine=Color(0xFF35364A)
internal val CreativeCyan=Color(0xFF7FEEEF)
internal val CreativeViolet=Color(0xFFC094FF)
internal val creativePanel=Brush.verticalGradient(listOf(Color(0xFF191928),Color(0xFF0C0D17)))
internal val creativeActive=Brush.linearGradient(listOf(Color(0xFF9047D9),Color(0xFF5924B7)))
private val quietTile=Brush.verticalGradient(listOf(Color(0xFF242537),Color(0xFF151624)))

@Composable
internal fun CreativeTab(label:String,active:Boolean,select:()->Unit,modifier:Modifier=Modifier,icon:Int?=null) {
    val shape=RoundedCornerShape(9.dp)
    Row(modifier.clip(shape).background(if(active) creativeActive else quietTile)
        .border(1.dp,if(active) CreativeViolet else CreativeLine,shape)
        .selectable(active,onClick=select,role=Role.Tab)
        .heightIn(min=48.dp).padding(horizontal=10.dp,vertical=5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp,Alignment.CenterHorizontally)) {
        if(icon!=null) Icon(painterResource(icon),null,Modifier.size(18.dp),tint=if(active) Color.White else CreativeViolet)
        Text(label,color=Color.White,style=MaterialTheme.typography.labelMedium)
    }
}

@Composable
internal fun CreativeTileGrid(tools:Map<String,Int>,active:String,select:(String)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().background(CreativeInk).padding(6.dp)) {
        val effectiveWidth=maxWidth/androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f)
        val columns=(effectiveWidth.value/68).toInt().coerceIn(1,tools.size)
        Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
            for(row in tools.entries.chunked(columns)) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                for((name,icon) in row) {
                    val selected=name==active
                    val shape=RoundedCornerShape(8.dp)
                    Column(Modifier.weight(1f).clip(shape).background(if(selected) creativeActive else quietTile)
                        .border(1.dp,if(selected) CreativeViolet else CreativeLine,shape)
                        .selectable(selected,onClick={select(name)},role=Role.Tab)
                        .heightIn(min=48.dp).padding(3.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                        Icon(painterResource(icon),null,Modifier.size(17.dp),tint=if(selected) Color.White else CreativeViolet)
                        Text(name,color=Color.White,style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                }
                repeat(columns-row.size){Spacer(Modifier.weight(1f))}
            }
        }
    }
}

@Composable
internal fun CreativeAction(label:String,enabled:Boolean=true,action:()->Unit) {
    val shape=RoundedCornerShape(10.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(if(enabled) creativeActive else quietTile)
        .border(1.dp,if(enabled) CreativeViolet else CreativeLine,shape)
        .clickable(enabled=enabled,role=Role.Button,onClick=action).heightIn(min=48.dp).padding(8.dp),contentAlignment=Alignment.Center) {
        Text(label,style=MaterialTheme.typography.titleSmall,color=if(enabled) Color.White else Color.LightGray)
    }
}
