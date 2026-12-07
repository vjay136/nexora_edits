package com.nexora.edits

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
    "Export" to R.drawable.studio_export)

@Composable
internal fun PhotoDock(selected: String, choose: (String) -> Unit) {
    HorizontalDivider()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = (maxWidth / photoTools.size).coerceIn(58.dp, 110.dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.Center) {
            photoTools.forEach { (name, icon) ->
                val active = name == selected
                val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(Modifier.width(cell).clickable { choose(name) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.width(42.dp).height(28.dp).background(
                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = .16f) else Color.Transparent,
                        RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(icon), null, tint = tint, modifier = Modifier.size(20.dp))
                    }
                    Text(name, color = tint, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
internal fun PhotoMonitor(source: Bitmap?, preview: Bitmap?, undo: () -> Unit, redo: () -> Unit,
    canUndo: Boolean, canRedo: Boolean, modifier: Modifier) {
    var compare by rememberSaveable { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    var histogram by rememberSaveable { mutableStateOf(false) }
    val picture = if (compare || pressed) source else preview
    Column(modifier.background(Color(0xff101113)).testTag("photo-monitor")) {
        Box(Modifier.weight(1f).fillMaxWidth().pointerInput(source) {
            detectTapGestures(onPress = { pressed = true; try { tryAwaitRelease() } finally { pressed = false } })
        }, contentAlignment = Alignment.Center) {
            if (picture != null) Image(picture.asImageBitmap(), "Photo preview", Modifier.fillMaxSize().padding(8.dp))
            if (histogram && picture != null) LuminanceHistogram(picture, Modifier.align(Alignment.TopStart).padding(10.dp))
        }
        Row(Modifier.fillMaxWidth().background(Color(0xff17181b)).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconToggleButton(histogram, { histogram = it }) { Icon(painterResource(R.drawable.studio_histogram), "Histogram") }
            IconToggleButton(compare, { compare = it }) { Icon(painterResource(R.drawable.studio_compare), "Compare original") }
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
