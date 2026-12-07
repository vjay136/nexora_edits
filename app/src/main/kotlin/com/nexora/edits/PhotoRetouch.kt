package com.nexora.edits

import android.graphics.*
import com.nexora.editing.*
import kotlin.math.*
import org.json.JSONArray
import org.json.JSONObject

internal const val MAX_RETOUCH_STROKES = 120
internal const val MAX_BRUSH_POINTS = 512
private fun BrushPoint.json() = JSONArray().put(x.toDouble()).put(y.toDouble())
private fun JSONArray.point(): BrushPoint? {
    val x = optDouble(0)
    val y = optDouble(1)
    return if (x in 0.0..1.0 && y in 0.0..1.0) BrushPoint(x.toFloat(), y.toFloat()) else null
}

internal fun encodeRetouch(strokes: List<RetouchStroke>) = JSONArray().apply {
    strokes.forEach { stroke ->
        put(JSONObject().put("mode", stroke.mode.name).put("radius", stroke.radius.toDouble())
            .put("strength", stroke.strength.toDouble()).put("anchor", stroke.anchor?.json())
            .put("points", JSONArray().apply { stroke.points.forEach { put(it.json()) } }))
    }
}

internal fun decodeRetouch(json: JSONArray?) = buildList {
    if (json == null) return@buildList
    for (i in 0 until min(json.length(), MAX_RETOUCH_STROKES)) {
        val obj = json.optJSONObject(i) ?: continue
        val mode = BrushMode.entries.find { it.name == obj.optString("mode") } ?: continue
        val radius = obj.optDouble("radius")
        val strength = obj.optDouble("strength")
        val path = obj.optJSONArray("points") ?: continue
        if (radius !in .002..0.251 || strength !in 0.0..1.0 || path.length() !in 1..MAX_BRUSH_POINTS) continue
        val points = (0 until path.length()).mapNotNull { path.optJSONArray(it)?.point() }
        val anchor = obj.optJSONArray("anchor")?.point()
        if (points.size == path.length() && (!mode.samplesSource || anchor != null))
            add(RetouchStroke(mode, radius.toFloat(), strength.toFloat(), points, anchor))
    }
}

internal fun renderRetouch(source: Bitmap, strokes: List<RetouchStroke>): Bitmap {
    if (strokes.isEmpty()) return source
    val requiresAlpha = strokes.any { it.mode == BrushMode.Erase }
    val result = if (requiresAlpha && !source.hasAlpha()) {
        Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).also {
            val bounds=Rect(0,0,source.width,source.height)
            Canvas(it).drawBitmap(source,bounds,bounds,null)
        }
    } else checkNotNull(source.copy(Bitmap.Config.ARGB_8888, true))
    val canvas = Canvas(result)
    var mask: Bitmap? = null
    var maskCanvas: Canvas? = null
    for (s in strokes) {
        if (s.points.isEmpty() || s.strength <= 0f) continue
        val w = result.width.toFloat()
        val h = result.height.toFloat()
        val radius = max(.5f, s.radius * min(w, h))
        val head = s.points.first()
        val path = Path().apply {
            moveTo(head.x*w, head.y*h)
            for (i in 1 until s.points.size) lineTo(s.points[i].x*w, s.points[i].y*h)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = 2*radius
            maskFilter = BlurMaskFilter(max(.2f, radius*.16f), BlurMaskFilter.Blur.NORMAL)
            color = if (s.mode == BrushMode.Dodge) Color.WHITE else Color.BLACK
            alpha = (255*s.strength*(if (s.mode == BrushMode.Dodge || s.mode == BrushMode.Burn) .65f else 1f)).roundToInt()
            blendMode = BlendMode.SRC_ATOP
        }
        val target = if (s.mode == BrushMode.Erase || s.mode == BrushMode.Restore) {
            if (maskCanvas == null) {
                // Skia uses ALPHA_8 as draw coverage. DST_IN needs a color bitmap with a sampled source alpha.
                mask = Bitmap.createBitmap(result.width, result.height, Bitmap.Config.ARGB_8888)
                mask.eraseColor(Color.WHITE)
                maskCanvas = Canvas(mask)
            }
            paint.blendMode = if (s.mode == BrushMode.Erase) BlendMode.DST_OUT else BlendMode.SRC_OVER
            maskCanvas
        } else canvas
        var sample: Bitmap? = null
        if (s.mode.samplesSource || s.mode == BrushMode.Desaturate || s.mode == BrushMode.Blur || s.mode.portrait) {
            val anchor = if(s.mode.samplesSource) s.anchor ?: continue else head
            val dx = (anchor.x-head.x)*w
            val dy = (anchor.y-head.y)*h
            val margin = radius*2+2f
            val left = floor(s.points.minOf { it.x }*w + dx-margin).toInt().coerceIn(0,result.width-1)
            val top = floor(s.points.minOf { it.y }*h + dy-margin).toInt().coerceIn(0,result.height-1)
            val right = ceil(s.points.maxOf { it.x }*w + dx+margin).toInt().coerceIn(left+1,result.width)
            val bottom = ceil(s.points.maxOf { it.y }*h + dy+margin).toInt().coerceIn(top+1,result.height)
            // Freeze the sampled pixels before painting so overlapping clone paths cannot feed back.
            val captured = Bitmap.createBitmap(result, left, top, right-left, bottom-top)
            sample = if (s.mode.portrait) {
                val corrected=portraitRegion(captured,s.mode,s.strength,max(1,(radius*.2f).roundToInt()))
                if(captured!==result) captured.recycle()
                paint.alpha=255
                paint.blendMode=BlendMode.SRC
                corrected
            } else if (s.mode == BrushMode.Blur) {
                val softened=blurPhotoRegion(captured,max(1,(radius*.3f).roundToInt()))
                if(captured!==result) captured.recycle()
                softened
            } else if (captured === result) checkNotNull(captured.copy(Bitmap.Config.ARGB_8888,false)) else captured
            paint.shader = BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply { setTranslate(left-dx,top-dy) })
            }
            if (s.mode == BrushMode.Heal) {
                val donor = surroundingColor(result,anchor,radius)
                val targetColor = surroundingColor(result,head,radius)
                paint.colorFilter = ColorMatrixColorFilter(floatArrayOf(
                    1f,0f,0f,0f,targetColor[0]-donor[0],
                    0f,1f,0f,0f,targetColor[1]-donor[1],
                    0f,0f,1f,0f,targetColor[2]-donor[2],
                    0f,0f,0f,1f,0f))
            }
            if (s.mode == BrushMode.Desaturate) {
                paint.alpha = 255
                paint.blendMode = BlendMode.SRC
                paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(1f-s.strength) })
            }
        }
        if (s.points.size == 1) {
            paint.style = Paint.Style.FILL
            target.drawCircle(head.x*w, head.y*h, radius, paint)
        } else target.drawPath(path,paint)
        sample?.recycle()
    }
    mask?.let { coverage ->
        // Reveal restores the edited source, retaining both its original alpha and the retouch beneath the mask.
        val bounds = Rect(0, 0, result.width, result.height)
        canvas.drawBitmap(coverage, bounds, bounds, Paint().apply { blendMode = BlendMode.DST_IN })
        coverage.recycle()
    }
    return result
}

/** Sample the surrounding ring so the blemish at the center cannot dominate the correction. */
private fun surroundingColor(bitmap: Bitmap, point: BrushPoint, radius: Float): FloatArray {
    val rgb=FloatArray(3)
    var weight=0f
    for(i in 0 until 24) {
        val angle=i*(2*Math.PI/24)
        val x=(point.x*bitmap.width+radius*cos(angle)).roundToInt().coerceIn(0,bitmap.width-1)
        val y=(point.y*bitmap.height+radius*sin(angle)).roundToInt().coerceIn(0,bitmap.height-1)
        val sample=bitmap.getPixel(x,y)
        val alpha=Color.alpha(sample)/255f
        rgb[0]+=alpha*Color.red(sample)
        rgb[1]+=alpha*Color.green(sample)
        rgb[2]+=alpha*Color.blue(sample)
        weight+=alpha
    }
    if(weight>0f) for(c in rgb.indices) rgb[c]/=weight
    return rgb
}
