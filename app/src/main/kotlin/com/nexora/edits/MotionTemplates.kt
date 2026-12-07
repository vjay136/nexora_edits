package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.nexora.editing.*

internal data class MotionTemplate(val name: String, val scene: MotionScene)

internal val motionTemplates = listOf(
    MotionTemplate("Opening title", MotionScene(width=640,height=360,background=0xff14283b.toInt(),layers=listOf(
        MotionLayer("frame","Frame",color=0xff87ddbc.toInt(),keys=listOf(MotionKey(0,Pose(scale=.6f,alpha=.2f),Easing.EaseOut),MotionKey(1000,Pose(scale=1.7f)))),
        MotionLayer("title","Text","Premiere",0xfff0eddd.toInt(),keys=listOf(MotionKey(0,Pose(y=.62f,alpha=0f),Easing.Smooth),MotionKey(1200,Pose())))
    ))),
    MotionTemplate("Celebration story", MotionScene(duration=3000,width=288,height=512,background=0xff622c44.toInt(),layers=listOf(
        MotionLayer("star","Star",color=0xffffc69a.toInt(),keys=listOf(MotionKey(0,Pose(y=.6f,angle=-90f,alpha=0f),Easing.EaseOut),MotionKey(1200,Pose(y=.37f,scale=1.35f)))),
        MotionLayer("caption","Text","Celebrate",0xffffede2.toInt(),keys=listOf(MotionKey(0,Pose(y=.86f,alpha=0f),Easing.Smooth),MotionKey(1500,Pose(y=.69f))))
    ))),
    MotionTemplate("Looping badge", MotionScene(duration=1500,width=384,height=384,background=0xff182d28.toInt(),pingPong=true,layers=listOf(
        MotionLayer("badge","Circle",color=0xffbeedab.toInt(),keys=listOf(MotionKey(0,Pose(scale=1.6f),Easing.Smooth),MotionKey(1500,Pose(scale=2.1f)))),
        MotionLayer("label","Text","HELLO",0xff183829.toInt(),keys=listOf(MotionKey(0,Pose(scale=.7f,angle=-8f),Easing.Smooth),MotionKey(1500,Pose(scale=1f,angle=8f))))
    )))
)

@Composable
internal fun MotionTemplates(modifier: Modifier, create: (String, MotionScene) -> Unit) {
    LazyVerticalGrid(GridCells.Adaptive(144.dp),modifier.background(CreativeInk),contentPadding=PaddingValues(14.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item(span={GridItemSpan(maxLineSpan)}) { Heading("Motion templates") }
        items(motionTemplates) { template ->
            Surface(onClick={ create(template.name,template.scene) },shape=RoundedCornerShape(12.dp),color=CreativeSurface,
                border=BorderStroke(1.dp,CreativeLine)) {
                Column {
                    Canvas(Modifier.fillMaxWidth().aspectRatio(1.22f)) {
                        val scene=template.scene
                        val native=drawContext.canvas.nativeCanvas
                        native.drawColor(scene.background)
                        val scale=minOf(size.width/scene.width,size.height/scene.height)
                        val mark=native.save()
                        native.translate((size.width-scene.width*scale)/2,(size.height-scene.height*scale)/2)
                        native.scale(scale,scale)
                        drawMotion(native,scene,scene.duration,scene.width.toFloat(),scene.height.toFloat())
                        native.restoreToCount(mark)
                    }
                    Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(template.name,color=Color.White,style=MaterialTheme.typography.titleSmall)
                            Text("${template.scene.width} × ${template.scene.height} · ${template.scene.layers.size} layers",
                                color=CreativeCyan,style=MaterialTheme.typography.labelSmall)
                        }
                        Icon(painterResource(R.drawable.studio_layers),"Use",Modifier.size(17.dp),tint=CreativeViolet)
                    }
                }
            }
        }
    }
}
