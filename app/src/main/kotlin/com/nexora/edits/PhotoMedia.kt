package com.nexora.edits

import android.content.ContentValues
import android.content.Context
import android.graphics.BlendMode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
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
import com.nexora.editing.PhotoLayer
import com.nexora.editing.PhotoEdit
import com.nexora.editing.PhotoGrade
import com.nexora.editing.PhotoGradeTransform
import java.io.File
import java.io.OutputStream
import kotlin.math.roundToInt

internal val photoBlendModes=linkedMapOf("Normal" to BlendMode.SRC_OVER,"Multiply" to BlendMode.MULTIPLY,
    "Screen" to BlendMode.SCREEN,"Overlay" to BlendMode.OVERLAY,"Soft light" to BlendMode.SOFT_LIGHT,
    "Hard light" to BlendMode.HARD_LIGHT,"Add" to BlendMode.PLUS,"Difference" to BlendMode.DIFFERENCE,
    "Darken" to BlendMode.DARKEN,"Lighten" to BlendMode.LIGHTEN,"Color" to BlendMode.COLOR,
    "Saturation" to BlendMode.SATURATION,"Hue" to BlendMode.HUE,"Luminosity" to BlendMode.LUMINOSITY)

internal fun decodePhoto(context: Context, uri: Uri, limit: Int, export: Boolean = false, bytesPerPixelBudget:Int=20): Bitmap {
    val source = ImageDecoder.createSource(context.contentResolver, uri)
    return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
        val width = info.size.width
        val height = info.size.height
        require(width > 0 && height > 0) { "Unsupported image dimensions" }
        val factor = minOf(1.0, limit.toDouble() / maxOf(width, height))
        val targetWidth = maxOf(1, (width * factor).roundToInt())
        val targetHeight = maxOf(1, (height * factor).roundToInt())
        if (export) {
            val runtime = Runtime.getRuntime()
            val available = runtime.maxMemory() - runtime.totalMemory() + runtime.freeMemory()
            require(targetWidth.toLong() * targetHeight * bytesPerPixelBudget + 8L * 1024 * 1024 < available) {
                "There is not enough memory for this export. Choose a smaller long edge."
            }
        }
        decoder.setTargetSize(targetWidth, targetHeight)
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        decoder.setTargetColorSpace(android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB))
    }
}

internal fun renderPhoto(source: Bitmap, edit: PhotoEdit, context: Context? = null): Bitmap {
    val ratio = if (edit.rotation % 180 == 0 || edit.aspectRatio == 0f) edit.aspectRatio else 1f / edit.aspectRatio
    val maxWidth = if (ratio > 0) minOf(source.width.toFloat(), source.height * ratio) else source.width.toFloat()
    val maxHeight = if (ratio > 0) minOf(source.height.toFloat(), source.width / ratio) else source.height.toFloat()
    val width = (maxWidth * edit.crop).roundToInt().coerceIn(1, source.width)
    val height = (maxHeight * edit.crop).roundToInt().coerceIn(1, source.height)
    val transform = Matrix().apply {
        setScale(if (edit.flipped) -1f else 1f, 1f)
        postRotate(edit.rotation + edit.straighten)
    }
    val retouched = renderRetouch(source, edit.retouch)
    val rotated = Bitmap.createBitmap(retouched, (source.width - width) / 2, (source.height - height) / 2,
        width, height, transform, true)
    if (retouched !== source && retouched !== rotated) retouched.recycle()
    val transformed = if (edit.straighten == 0f) rotated else {
        val radians = Math.toRadians(kotlin.math.abs(edit.straighten.toDouble()))
        val sin = kotlin.math.sin(radians)
        val cos = kotlin.math.cos(radians)
        val factor = 1 / maxOf(cos + height.toDouble() / width * sin, cos + width.toDouble() / height * sin)
        val sideways = edit.rotation % 180 != 0
        val w = ((if (sideways) height else width) * factor).toInt().coerceIn(1, rotated.width)
        val h = ((if (sideways) width else height) * factor).toInt().coerceIn(1, rotated.height)
        Bitmap.createBitmap(rotated, (rotated.width - w) / 2, (rotated.height - h) / 2, w, h)
    }
    if (rotated !== transformed && rotated !== source) rotated.recycle()
    val output = Bitmap.createBitmap(transformed.width, transformed.height, Bitmap.Config.ARGB_8888)
    val color = ColorMatrix().apply { setSaturation(edit.saturation) }
    val offset = 255f * edit.brightness + 127.5f * (1f - edit.contrast)
    val contrast = edit.contrast
    color.postConcat(ColorMatrix(floatArrayOf(
        contrast, 0f, 0f, 0f, offset + edit.warmth * 42,
        0f, contrast, 0f, 0f, offset,
        0f, 0f, contrast, 0f, offset - edit.warmth * 42,
        0f, 0f, 0f, 1f, 0f,
    )))
    val canvas = Canvas(output)
    val fill=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {colorFilter=ColorMatrixColorFilter(color)}
    if(edit.canvas.horizontal!=0f || edit.canvas.vertical!=0f)
        canvas.drawBitmap(transformed,correctPerspective(transformed.width,transformed.height,edit.canvas),fill)
    else canvas.drawBitmap(transformed,0f,0f,fill)
    if (transformed !== source) transformed.recycle()
    val lut = if (edit.lutId.isNotBlank() && edit.lutStrength > 0f) PhotoLut.load(requireNotNull(context),edit.lutId) else null
    if (edit.grade != PhotoGrade() || lut != null) {
        val grade = edit.grade.takeIf { it != PhotoGrade() }?.let(::PhotoGradeTransform)
        val strip = IntArray(output.width * minOf(32, output.height))
        for (y in 0 until output.height step 32) {
            val rows = minOf(32, output.height - y)
            output.getPixels(strip, 0, output.width, 0, y, output.width, rows)
            grade?.apply(strip, output.width * rows)
            lut?.apply(strip, edit.lutStrength, output.width * rows)
            output.setPixels(strip, 0, output.width, 0, y, output.width, rows)
        }
    }
    com.nexora.editing.applyPhotoRaster(output.width,output.height,edit.raster,
        { y,row -> output.getPixels(row,0,output.width,0,y,output.width,1) },
        { y,row -> output.setPixels(row,0,output.width,0,y,output.width,1) })
    if (edit.vignette > 0f) {
        val w = output.width.toFloat()
        val h = output.height.toFloat()
        val shadow = Color.argb((edit.vignette * 210).toInt(), 0, 0, 0)
        val gradient = RadialGradient(w / 2, h / 2, kotlin.math.hypot(w, h) / 2,
            intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, shadow), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, w, h, Paint().apply { shader = gradient; blendMode = BlendMode.SRC_ATOP })
    }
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
    val framed=applyPhotoCanvas(output,edit.canvas)
    if(framed!==output) output.recycle()
    drawPhotoLayers(Canvas(framed),edit.layers,context)
    return framed
}

internal enum class PhotoFormat(val label: String, val extension: String, val mime: String) {
    JPEG("JPEG","jpg","image/jpeg"), PNG("PNG","png","image/png"), WEBP("WebP","webp","image/webp")
}

internal fun exportPhoto(context: Context, project: Project, png: Boolean, maxEdge: Int = 4096, quality: Int = 94): Uri =
    exportPhoto(context, project, if (png) PhotoFormat.PNG else PhotoFormat.JPEG, maxEdge, quality)

@Suppress("DEPRECATION")
internal fun exportPhoto(context: Context, project: Project, format: PhotoFormat, maxEdge: Int, quality: Int): Uri {
    require(maxEdge in 16..8192 && quality in 1..100)
    val complexLayers=project.adjustments.layers.any {it.mask.isNotEmpty() || it.clipToBelow}
    val neighborhoodBrush=project.adjustments.retouch.any {it.mode.portrait || it.mode==com.nexora.editing.BrushMode.Blur}
    val photo = decodePhoto(context, requireNotNull(project.photo), maxEdge, export = true,
        bytesPerPixelBudget=if(complexLayers || neighborhoodBrush) 32 else 20)
    val result = try { renderPhoto(photo, project.adjustments, context) } finally { photo.recycle() }
    try {
        val codec = when (format) {
            PhotoFormat.JPEG -> Bitmap.CompressFormat.JPEG
            PhotoFormat.PNG -> Bitmap.CompressFormat.PNG
            PhotoFormat.WEBP -> if (android.os.Build.VERSION.SDK_INT >= 30) {
                if (quality == 100) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
            } else Bitmap.CompressFormat.WEBP
        }
        return saveExport(context, project.title, format.extension, format.mime) {
            check(result.compress(codec, quality, it))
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


private fun drawPhotoLayers(canvas:Canvas,layers:List<PhotoLayer>,context:Context?) {
    val bounds=android.graphics.Rect(0,0,canvas.width,canvas.height)
    var below:Bitmap?=null
    try {
        layers.forEachIndexed { i,layer ->
            val keep=layers.getOrNull(i+1)?.clipToBelow==true
            if(!keep && below==null && layer.mask.isEmpty()) drawPhotoLayer(canvas,layer,context)
            else {
                val plane=Bitmap.createBitmap(canvas.width,canvas.height,Bitmap.Config.ARGB_8888)
                try {
                    val local=Canvas(plane)
                    drawPhotoLayer(local,layer.copy(blend="Normal"),context)
                    if(layer.mask.isNotEmpty()) applyLayerMask(plane,layer)
                    below?.let {local.drawBitmap(it,bounds,bounds,Paint().apply {blendMode=BlendMode.DST_IN})}
                    canvas.drawBitmap(plane,bounds,bounds,Paint().apply {blendMode=photoBlendModes[layer.blend] ?: BlendMode.SRC_OVER})
                    below?.recycle()
                    below=if(keep) plane else null
                } finally {if(below!==plane) plane.recycle()}
            }
        }
    } finally {below?.recycle()}
}

private fun drawPhotoLayer(canvas: Canvas, layer: PhotoLayer, context: Context?) {
    val width = canvas.width.toFloat()
    val height = canvas.height.toFloat()
    val centerX = width * layer.x
    val centerY = height * layer.y
    val layerWidth = width * layer.scale
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        color = layer.color
        alpha = (layer.opacity * (if(layer.type=="Image")255 else Color.alpha(layer.color))).toInt().coerceIn(0, 255)
        blendMode = photoBlendModes[layer.blend] ?: BlendMode.SRC_OVER
    }
    val saved = canvas.save()
    canvas.rotate(layer.rotationDegrees,centerX,centerY)
    try { when (layer.type) {
        "Text" -> {
            paint.typeface = if (layer.font.isBlank()) Typeface.DEFAULT_BOLD else {
                val resolver = requireNotNull(context).contentResolver
                requireNotNull(resolver.openFileDescriptor(Uri.parse(layer.font), "r")).use { Typeface.Builder(it.fileDescriptor).build() }
            }
            drawLayerText(canvas, layer, centerX, centerY, layerWidth, paint)
        }
        "Circle" -> canvas.drawCircle(centerX, centerY, layerWidth / 2, paint)
        "Rectangle" -> canvas.drawRect(centerX - layerWidth / 2, centerY - layerWidth / 3,
            centerX + layerWidth / 2, centerY + layerWidth / 3, paint)
        "Image" -> {
            val image = decodePhoto(requireNotNull(context), Uri.parse(layer.source), layerWidth.toInt().coerceIn(1, 4096))
            try {
                val layerHeight = layerWidth * image.height / image.width
                val bounds = RectF(centerX - layerWidth / 2, centerY - layerHeight / 2,
                    centerX + layerWidth / 2, centerY + layerHeight / 2)
                canvas.drawBitmap(image, null, bounds, paint)
            } finally { image.recycle() }
        }
    } } finally {canvas.restoreToCount(saved)}
}

internal fun drawLayerText(canvas: Canvas, layer: PhotoLayer, centerX: Float, centerY: Float, width: Float, paint: Paint) {
    val lines = layer.text.take(320).lines().take(12)
    val style = when(layer.textStyle) {
        "Regular" -> Typeface.NORMAL
        "Bold" -> Typeface.BOLD
        "Italic" -> Typeface.ITALIC
        "Bold italic" -> Typeface.BOLD_ITALIC
        else -> null
    }
    if(style != null) paint.typeface=Typeface.create(paint.typeface,style)
    paint.textSize=canvas.height*.12f
    val measured=lines.maxOf {paint.measureText(it)}
    if(measured<=0f) return
    paint.textSize=(paint.textSize*width/measured).coerceAtMost(maxOf(canvas.width,canvas.height)*2f)
    val shaped = layer.textPath=="Curved" || layer.textPath=="Circular"
    if (shaped) {
        val sweep=if(layer.textPath=="Circular") 330f else 110f
        val outer=width*.5f
        val length=Math.toRadians(sweep.toDouble()).toFloat()*outer
        val fit=paint.textSize*length/width
        val rings=1f+(lines.size-1)*1.4f*layer.lineSpacing
        paint.textSize=minOf(fit,outer*.75f/rings)
    }
    paint.textAlign=when(layer.textAlign) {
        "Left" -> Paint.Align.LEFT
        "Right" -> Paint.Align.RIGHT
        else -> Paint.Align.CENTER
    }
    val x=when(paint.textAlign) {
        Paint.Align.LEFT -> centerX-width/2
        Paint.Align.RIGHT -> centerX+width/2
        else -> centerX
    }
    val spacing=paint.fontSpacing*layer.lineSpacing
    val baseline=centerY-(paint.descent()+paint.ascent())/2-(lines.size-1)*spacing/2
    val opacity=paint.alpha
    val outline=if(layer.outline>0) Paint(paint).apply {
        this.style=Paint.Style.STROKE
        strokeJoin=Paint.Join.ROUND
        strokeWidth=paint.textSize*layer.outline*2
        color=if(Color.luminance(layer.color)>.45f) Color.BLACK else Color.WHITE
        alpha=opacity
    } else null
    if(layer.shadow) {
        (outline ?: paint).setShadowLayer(maxOf(1f,paint.textSize*.065f),paint.textSize*.035f,
            paint.textSize*.06f,Color.argb((opacity*.8f).toInt(),0,0,0))
    }
    if(layer.gradient) {
        val end=if(layer.color==0xffb397ff.toInt()) 0xffffbc59.toInt() else 0xffb397ff.toInt()
        paint.shader=android.graphics.LinearGradient(centerX-width/2,centerY,centerX+width/2,centerY,
            layer.color,end,Shader.TileMode.CLAMP)
    }
    if(shaped) drawArcText(canvas,layer,lines,centerX,centerY,width,spacing,paint,outline)
    else {
        paint.isUnderlineText=layer.underline
        paint.isStrikeThruText=layer.strike
        lines.forEachIndexed { i,line ->
            val y=baseline+i*spacing
            if(layer.highlight && line.isNotEmpty()) {
                val length=paint.measureText(line)
                val left=when(paint.textAlign) {
                    Paint.Align.RIGHT -> x-length
                    Paint.Align.CENTER -> x-length/2
                    else -> x
                }
                canvas.drawRect(left,y+paint.ascent(),left+length,y+paint.descent(),highlightPaint(layer,paint))
            }
            if(outline!=null) canvas.drawText(line,x,y,outline)
            canvas.drawText(line,x,y,paint)
        }
    }
}
