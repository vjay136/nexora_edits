package com.nexora.edits

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val photoTools = linkedMapOf("Adjust" to R.drawable.studio_adjust, "Transform" to R.drawable.studio_transform,
    "Text" to R.drawable.studio_text, "Layers" to R.drawable.studio_layers, "AI" to R.drawable.studio_ai,
    "Retouch" to R.drawable.studio_retouch, "Effects" to R.drawable.studio_adjust, "Export" to R.drawable.studio_export)

@Composable
internal fun PhotoDock(selected: String, compact:Boolean, choose: (String) -> Unit) {
    if(compact) StudioToolRail(photoTools,selected,choose)
    else CreativeTileGrid(photoTools, selected, choose)
}

@Composable
internal fun PhotoMonitor(source: Bitmap?, preview: Bitmap?, undo: () -> Unit, redo: () -> Unit,
    canUndo: Boolean, canRedo: Boolean, modifier: Modifier) {
    var compare by rememberSaveable { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var histogram by rememberSaveable { mutableStateOf(false) }
    var zoom by remember(source) { mutableFloatStateOf(1f) }
    var offset by remember(source) { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val transform = rememberTransformableState { scale, pan, _ ->
        val nextZoom = (zoom * scale).coerceIn(1f, 5f)
        val proposed = offset * (nextZoom / zoom) + pan
        val xLimit = viewport.width * (nextZoom - 1f) / 2
        val yLimit = viewport.height * (nextZoom - 1f) / 2
        offset = Offset(proposed.x.coerceIn(-xLimit,xLimit), proposed.y.coerceIn(-yLimit,yLimit))
        zoom = nextZoom
    }
    val picture = if (compare || pressed) source else preview
    Column(modifier.background(creativePanel).testTag("photo-monitor")) {
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { viewport = it }
            .transformable(transform).pointerInput(source) {
                detectTapGestures(onDoubleTap = {
                    zoom = if (zoom > 1f) 1f else 2f
                    offset = Offset.Zero
                }, onPress = {
                    coroutineScope {
                        val hold = launch { delay(220); pressed = true }
                        try { tryAwaitRelease() } finally { hold.cancel(); pressed = false }
                    }
                })
            }, contentAlignment = Alignment.Center) {
            if (picture != null) Image(picture.asImageBitmap(), "Photo preview", Modifier.fillMaxSize().padding(8.dp)
                .graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y })
            if (histogram && picture != null) LuminanceHistogram(picture, Modifier.align(Alignment.TopStart).padding(10.dp))
        }
        Row(Modifier.fillMaxWidth().background(Color(0xff17181b)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconToggleButton(histogram, { histogram = it }) { Icon(painterResource(R.drawable.studio_histogram), "Histogram") }
            IconToggleButton(compare, { compare = it }) { Icon(painterResource(R.drawable.studio_compare), "Compare original") }
            if (zoom > 1f) TextButton({ zoom = 1f; offset = Offset.Zero }) { Text("Fit") }
            Spacer(Modifier.weight(1f))
            if (compare || pressed) Text("Original", fontFamily = FontFamily.Monospace, color = Color.White)
            IconButton(undo, enabled = canUndo) { Icon(painterResource(R.drawable.studio_undo), "Undo") }
            IconButton(redo, enabled = canRedo) { Icon(painterResource(R.drawable.studio_redo), "Redo") }
        }
    }
}

@Composable
private fun LuminanceHistogram(image: Bitmap, modifier: Modifier) {
    val bins by produceState<IntArray?>(null, image) {
        value = withContext(Dispatchers.Default) {
            val small = Bitmap.createScaledBitmap(image, 96, 64, true)
            val pixels = IntArray(96 * 64)
            small.getPixels(pixels, 0, 96, 0, 0, 96, 64)
            if (small !== image) small.recycle()
            IntArray(64).also { histogram ->
                for (pixel in pixels) {
                    val y = 54 * (pixel ushr 16 and 255) + 183 * (pixel ushr 8 and 255) + 19 * (pixel and 255)
                    histogram[y ushr 10]++
                }
            }
        }
    }
    Canvas(modifier.size(116.dp, 52.dp).background(Color.Black.copy(alpha = .76f), RoundedCornerShape(6.dp)).padding(6.dp)) {
        val values = bins ?: return@Canvas
        val peak = (values.maxOrNull() ?: 1).coerceAtLeast(1)
        val step = size.width / values.size
        values.forEachIndexed { i, n ->
            val x = step * (i + .5f)
            drawLine(Color(0xffb3eacd), Offset(x,size.height), Offset(x,size.height * (1f - n.toFloat()/peak)), step)
        }
    }
}
