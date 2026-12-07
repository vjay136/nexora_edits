package com.nexora.edits

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.MediaStore
import com.nexora.editing.MotionScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.OutputStream

/** GIF89a with a global RGB332 palette and per-frame LZW dictionary. Streams one raster at a time. */
internal suspend fun writeMotionGif(scene: MotionScene, fps: Int, loop: Boolean, out: OutputStream, media: Map<String,MotionMedia> = emptyMap(), progress: (Float) -> Unit = {}) {
    require(fps in 1..30)
    fun word(n: Int) { out.write(n and 255); out.write(n ushr 8) }
    fun bytes(vararg values: Int) { values.forEach(out::write) }
    out.write("GIF89a".toByteArray(Charsets.US_ASCII))
    word(scene.width); word(scene.height); bytes(0xf7,0,0)
    for (i in 0..255) bytes((i ushr 5)*255/7, ((i ushr 2) and 7)*255/7, (i and 3)*85)
    if (loop) {
        bytes(0x21,0xff,11)
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        bytes(3,1,0,0,0)
    }
    val frames = (scene.playbackDuration*fps+999)/1000
    val bitmap = Bitmap.createBitmap(scene.width,scene.height,Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val pixels = IntArray(scene.width*scene.height)
    try {
        for (frame in 0 until frames) {
            currentCoroutineContext().ensureActive()
            // Sample the final pose on the last frame, distribute centiseconds across the requested runtime.
            val time = if (frames == 1) 0 else (frame.toLong()*scene.playbackDuration/(frames-1)).toInt()
            drawMotion(canvas,scene,scene.timeAtPlayback(time),scene.width.toFloat(),scene.height.toFloat(),media)
            bitmap.getPixels(pixels,0,scene.width,0,0,scene.width,scene.height)
            val delay = ((frame+1L)*scene.playbackDuration/(10*frames) - frame.toLong()*scene.playbackDuration/(10*frames)).toInt().coerceAtLeast(1)
            bytes(0x21,0xf9,4,4); word(delay); bytes(0,0,0x2c)
            word(0); word(0); word(scene.width); word(scene.height); bytes(0,8)
            writeLzw(pixels,out)
            progress((frame+1f)/frames)
        }
        out.write(0x3b)
    } finally { bitmap.recycle() }
}

private fun writeLzw(pixels: IntArray, out: OutputStream) {
    val dictionary = HashMap<Int,Int>(4096)
    val block = ByteArray(255)
    var count = 0
    var buffer = 0
    var bits = 0
    var width = 9
    var next = 258
    fun flush() { if (count > 0) { out.write(count); out.write(block,0,count); count = 0 } }
    fun byte(n: Int) { block[count++] = n.toByte(); if (count == 255) flush() }
    fun emit(code: Int) {
        buffer = buffer or (code shl bits)
        bits += width
        while (bits >= 8) { byte(buffer and 255); buffer = buffer ushr 8; bits -= 8 }
    }
    fun index(rgb: Int) = ((rgb ushr 16) and 0xe0) or ((rgb ushr 11) and 0x1c) or ((rgb ushr 6) and 3)
    emit(256)
    var prefix = index(pixels[0])
    for (i in 1 until pixels.size) {
        val color = index(pixels[i])
        val pair = (prefix shl 8) or color
        val existing = dictionary[pair]
        if (existing != null) { prefix = existing; continue }
        emit(prefix)
        if (next < 4096) {
            dictionary[pair] = next++
            if (width < 12 && next > (1 shl width)) width++
        } else {
            emit(256); width = 9; next = 258; dictionary.clear()
        }
        prefix = color
    }
    emit(prefix)
    if (width < 12 && next == (1 shl width)) width++
    emit(257)
    if (bits > 0) byte(buffer)
    flush()
    out.write(0)
}

internal suspend fun writeProjectGif(context: Context, scene: MotionScene, fps: Int, loop: Boolean,
    out: OutputStream, progress: (Float) -> Unit = {}) {
    val assets = mutableMapOf<String,MotionMedia>()
    try {
        for (layer in scene.layers) if (layer.kind in setOf("Image", "GIF") && layer.source !in assets) {
            currentCoroutineContext().ensureActive()
            assets[layer.source] = loadMotionMedia(context,layer.source,layer.kind)
        }
        writeMotionGif(scene,fps,loop,out,assets,progress)
    } finally {
        assets.values.forEach { it.bitmap?.recycle() }
    }
}

internal suspend fun exportMotion(context: Context, project: Project, fps: Int, loop: Boolean, progress: (Float) -> Unit): Uri =
    withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val metadata = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,project.title.take(70).replace(Regex("[^\\p{L}\\p{N} _-]"),"_")+".gif")
            put(MediaStore.Images.Media.MIME_TYPE,"image/gif")
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Nexora Edits")
            put(MediaStore.Images.Media.IS_PENDING,1)
        }
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,metadata))
        try {
            val scene=requireNotNull(project.motion)
            requireNotNull(resolver.openOutputStream(uri)).buffered().use { writeProjectGif(context,scene,fps,loop,it,progress) }
            currentCoroutineContext().ensureActive()
            check(resolver.update(uri,ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING,0) },null,null)==1)
            uri
        } catch (e: Throwable) { resolver.delete(uri,null,null); throw e }
    }
