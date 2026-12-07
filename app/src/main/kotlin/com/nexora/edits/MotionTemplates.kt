package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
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
    LazyColumn(modifier, contentPadding=PaddingValues(16.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item { Heading("Motion templates") }
        items(motionTemplates) { template ->
            Surface(onClick={ create(template.name,template.scene) },shape=MaterialTheme.shapes.large) {
                Column {
                    Canvas(Modifier.fillMaxWidth().height(115.dp)) {
                        val scene=template.scene
                        val native=drawContext.canvas.nativeCanvas
                        native.drawColor(scene.background)
                        val scale=minOf(size.width/scene.width,size.height/scene.height)
                        val mark=native.save()
                        native.translate((size.width-scene.width*scale)/2,0f)
                        native.scale(scale,scale)
                        drawMotion(native,scene,scene.duration,scene.width.toFloat(),scene.height.toFloat())
                        native.restoreToCount(mark)
                    }
                    Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                        Text(template.name,Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                        Text("Use",color=MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
