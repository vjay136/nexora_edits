package com.nexora.edits

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import android.util.Size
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
internal fun NewProjectTile(photo: Boolean, modifier: Modifier, create: () -> Unit) {
    val base = if (photo) Color(0xffc7e4bb) else Color(0xffc5bafa)
    val ink = if (photo) Color(0xff254334) else Color(0xff33295b)
    Surface(onClick = create, modifier = modifier.height(144.dp), color = base,
        shape = RoundedCornerShape(16.dp)) {
        Box {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                if (photo) {
                    drawCircle(ink.copy(alpha = .34f), h * .24f, Offset(w * .78f, h * .26f))
                    val ridge = Path().apply { moveTo(0f,h); lineTo(w*.62f,h*.21f); lineTo(w,h*.64f); lineTo(w,h);close() }
                    drawPath(ridge, Brush.linearGradient(listOf(base,ink.copy(alpha=.45f))))
                    val hill = Path().apply { moveTo(w*.33f,h); lineTo(w,h*.29f); lineTo(w,h); close() }
                    drawPath(hill,ink.copy(alpha=.24f))
                } else {
                    repeat(7) { i ->
                        val x = w * (.41f + i*.105f)
                        val stripe = Path().apply {
                            moveTo(x,0f); lineTo(x+w*.064f,0f); lineTo(x-w*.32f,h);lineTo(x-w*.39f,h);close()
                        }
                        drawPath(stripe,ink.copy(alpha=.10f+i*.045f))
                    }
                }
            }
            Icon(painterResource(if (photo) R.drawable.studio_photo else R.drawable.studio_video),
                null, Modifier.align(Alignment.TopStart).padding(14.dp).size(24.dp), tint = ink)
            Text(if (photo) "New Photo" else "New Video", Modifier.align(Alignment.BottomStart).padding(14.dp),
                color = ink, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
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
