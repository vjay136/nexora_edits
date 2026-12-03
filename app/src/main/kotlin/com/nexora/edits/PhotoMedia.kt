package com.nexora.edits

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.provider.MediaStore
import com.nexora.editing.PhotoEdit
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

internal fun decodePhoto(context: Context, uri: Uri, limit: Int): Bitmap {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val width = info.size.width
        val height = info.size.height
        require(width > 0 && height > 0) { "Unsupported image dimensions" }
        val factor = minOf(1.0, limit.toDouble() / maxOf(width, height))
        decoder.setTargetSize(maxOf(1, (width * factor).roundToInt()), maxOf(1, (height * factor).roundToInt()))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
}

internal fun renderPhoto(source: Bitmap, edit: PhotoEdit): Bitmap {
    val width = (source.width * edit.crop).roundToInt().coerceIn(1, source.width)
    val height = (source.height * edit.crop).roundToInt().coerceIn(1, source.height)
    val transform = Matrix().apply {
        setScale(if (edit.flipped) -1f else 1f, 1f)
        postRotate(edit.rotation.toFloat())
    }
    val transformed = Bitmap.createBitmap(source, (source.width - width) / 2, (source.height - height) / 2,
        width, height, transform, true)
    val output = Bitmap.createBitmap(transformed.width, transformed.height, Bitmap.Config.ARGB_8888)
    val color = ColorMatrix().apply { setSaturation(edit.saturation) }
    val offset = 255f * edit.brightness + 127.5f * (1f - edit.contrast)
    val contrast = edit.contrast
    color.postConcat(ColorMatrix(floatArrayOf(
        contrast, 0f, 0f, 0f, offset,
        0f, contrast, 0f, 0f, offset,
        0f, 0f, contrast, 0f, offset,
        0f, 0f, 0f, 1f, 0f,
    )))
    val canvas = Canvas(output)
    canvas.drawColor(Color.BLACK)
    canvas.drawBitmap(transformed, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(color)
    })
    if (transformed !== source) transformed.recycle()
    if (edit.caption.isNotBlank()) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = output.height * 0.085f
            val measured = measureText(edit.caption)
            if (measured > output.width * .9f) textSize *= output.width * .9f / measured
            setShadowLayer(textSize * .12f, 0f, textSize * .05f, Color.BLACK)
        }
        canvas.drawText(edit.caption, output.width / 2f, output.height * .9f, paint)
    }
    return output
}

internal fun exportPhoto(context: Context, project: Project, png: Boolean): Uri {
    val photo = decodePhoto(context, requireNotNull(project.photo), 4096)
    val result = try { renderPhoto(photo, project.adjustments) } finally { photo.recycle() }
    try {
        return saveExport(context, project.title, if (png) "png" else "jpg", if (png) "image/png" else "image/jpeg") {
            check(result.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 94, it))
        }
    } finally {
        result.recycle()
    }
}

internal fun publishVideo(context: Context, title: String, file: File): Uri =
    saveExport(context, title, "mp4", "video/mp4") { output ->
        file.inputStream().use { it.copyTo(output) }
    }

private fun saveExport(context: Context, title: String, extension: String, mime: String, write: (OutputStream) -> Unit): Uri {
    val video = mime.startsWith("video/")
    val collection = if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    val resolver = context.contentResolver
    val safeTitle = title.replace(Regex("[^a-zA-Z0-9 _-]"), "_").take(48).ifBlank { "Nexora" }
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "$safeTitle-${System.currentTimeMillis()}.$extension")
        put(MediaStore.MediaColumns.MIME_TYPE, mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, if (video) "Movies/Nexora Edits" else "Pictures/Nexora Edits")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val uri = checkNotNull(resolver.insert(collection, values)) { "The gallery could not create the export" }
    try {
        checkNotNull(resolver.openOutputStream(uri)).use(write)
        check(resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) == 1)
        return uri
    } catch (exception: Exception) {
        resolver.delete(uri, null, null)
        throw exception
    }
}
