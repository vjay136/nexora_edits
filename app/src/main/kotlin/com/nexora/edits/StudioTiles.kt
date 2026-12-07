package com.nexora.edits

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun ProjectTool(label:String, icon:Int, colors:List<Color>, modifier:Modifier, create:()->Unit) {
    val shape=RoundedCornerShape(14.dp)
    Surface(onClick=create,modifier=modifier,shape=shape,color=Color.Transparent,
        border=androidx.compose.foundation.BorderStroke(1.dp,colors.first().copy(alpha=.85f))) {
        Column(Modifier.background(Brush.linearGradient(colors)).heightIn(min=80.dp).padding(horizontal=14.dp,vertical=9.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterVertically)) {
            Icon(painterResource(icon),null,Modifier.size(23.dp),tint=Color.White)
            Text(label,color=Color.White,style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun StudioCover(open:()->Unit) {
    Surface(onClick=open,shape=RoundedCornerShape(18.dp),color=Color(0xff201134),
        border=androidx.compose.foundation.BorderStroke(1.dp,Color(0xff694294))) {
        Box(Modifier.fillMaxWidth().heightIn(min=118.dp)) {
            Image(painterResource(R.drawable.neon_studio_cover),null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(listOf(Color(0xdd140d28),Color.Transparent))))
            Column(Modifier.align(Alignment.CenterStart).padding(15.dp)) {
                Text("Create with AI",color=Color.White,fontWeight=FontWeight.Bold,style=MaterialTheme.typography.headlineSmall)
                Text("Open AI Studio  →",color=Color(0xffe2caff),style=MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private val thumbnails = object : LruCache<String, Bitmap>(3 * 1024 * 1024) {
    override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
}

internal fun trimDraftThumbnails(level:Int) {
    if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level==android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL) thumbnails.evictAll()
    else if(level>=android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) thumbnails.trimToSize(thumbnails.maxSize()/2)
}

@Composable
internal fun DraftThumbnail(project: Project) {
    val context = LocalContext.current
    val uri = project.photo ?: project.clips.firstOrNull()?.let { Uri.parse(it.source) }
    val key = uri?.toString().orEmpty()
    val image by produceState(thumbnails.get(key), key) {
        value = withContext(Dispatchers.IO) {
            thumbnails.get(key) ?: uri?.let { readThumbnail(context, it, project.photo != null) }?.also { thumbnails.put(key,it) }
        }
    }
    Box(Modifier.size(60.dp).clip(RoundedCornerShape(9.dp)).background(Color(0xff282a30)), contentAlignment = Alignment.Center) {
        val frame = image
        if (frame != null) Image(frame.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(painterResource(if (project.photo == null) R.drawable.studio_video else R.drawable.studio_photo), null)
    }
}

private fun readThumbnail(context: Context, uri: Uri, photo: Boolean): Bitmap? {
    if (uri.scheme == "content") {
        runCatching { context.contentResolver.loadThumbnail(uri, Size(180,180), null) }.getOrNull()?.let { return it }
    }
    return runCatching {
        if (photo) decodePhoto(context, uri, 180) else {
            val reader = MediaMetadataRetriever()
            try {
                reader.setDataSource(context, uri)
                reader.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,180,180)
            } finally { reader.release() }
        }
    }.getOrNull()
}

@Composable
internal fun StudioTour(modifier:Modifier,finish:()->Unit) {
    var index by androidx.compose.runtime.saveable.rememberSaveable {mutableIntStateOf(0)}
    val steps=listOf("Edit photo and video" to "Choose a photo or video in Studio. The preview stays in place as you adjust your project.",
        "Animate a design" to "Start with a motion template or a blank animation. Use keyframes to move layers over time.",
        "Create with AI" to "Open AI Studio to see the available tools. Local editing works offline.")
    Column(modifier.fillMaxHeight().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)){
        Image(painterResource(R.drawable.neon_studio_cover),null,
            Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(18.dp)),contentScale=ContentScale.Crop)
        Text("Studio tour · ${index+1} / ${steps.size}",style=MaterialTheme.typography.labelLarge,color=MaterialTheme.colorScheme.primary)
        Text(steps[index].first,style=MaterialTheme.typography.headlineMedium)
        Text(steps[index].second,style=MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            if(index>0)OutlinedButton({index--}){Text("Previous")}
            Button({if(index<steps.lastIndex)index++ else finish()}){Text(if(index==steps.lastIndex)"Open Studio" else "Next")}
        }
    }
}
