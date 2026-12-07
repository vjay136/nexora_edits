package com.nexora.edits

import android.content.Intent
import android.graphics.Typeface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nexora.editing.PhotoLayer

@Composable
internal fun PhotoLayers(layers: List<PhotoLayer>, preview: (List<PhotoLayer>) -> Unit, update: (List<PhotoLayer>) -> Unit,
    report: (String) -> Unit, selection:Int, select:(Int)->Unit, paintMask:()->Unit, sampleColor:()->Unit) {
    val context = LocalContext.current
    val index = selection.coerceIn(0, layers.lastIndex.coerceAtLeast(0))
    val current = layers.getOrNull(index)
    fun add(layer: PhotoLayer) {
        val next = layers + layer
        select(next.lastIndex)
        update(next)
    }
    fun replace(layer: PhotoLayer, apply: (List<PhotoLayer>) -> Unit = update) {
        if (index in layers.indices) apply(layers.toMutableList().apply { set(index, layer) })
    }
    fun move(to: Int) {
        if (to !in layers.indices || index == to) return
        val next = layers.toMutableList()
        val layer = next.removeAt(index)
        next.add(to, layer)
        select(to)
        update(next)
    }
    val image = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            decodePhoto(context, uri, 64).recycle()
            add(PhotoLayer("Image", source = uri.toString()))
        }.onFailure { report(it.message ?: "Unable to add image layer") }
    }
    val font = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && current != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            checkNotNull(context.contentResolver.openFileDescriptor(uri, "r")).use {
                require(android.graphics.fonts.Font.Builder(it).build().buffer.remaining() > 0) { "Select a TTF or OTF font" }
                Typeface.Builder(it.fileDescriptor).build()
            }
            replace(current.copy(font = uri.toString()))
        }.onFailure { report(it.message ?: "Could not load font") }
    }
    Heading("Layers", "Layers toward the end of the stack appear on top.")
    WrapActions {
        listOf("Text", "Rectangle", "Circle", "Image").forEach { type ->
            OutlinedButton(enabled = layers.size < 12, onClick = {
                if (type == "Image") image.launch(arrayOf("image/*"))
                else add(PhotoLayer(type, text = if (type == "Text") "Your text" else ""))
            }) { Text("Add $type") }
        }
    }
    WrapActions {
        layers.forEachIndexed { position, layer ->
            FilterChip(index == position, { select(position) }, { Text("${position + 1} · ${layer.type}") })
        }
    }
    if (current == null) return
    WrapActions {
        OutlinedButton(paintMask) {Text("Paint layer mask")}
        if(current.type!="Image") OutlinedButton(sampleColor) {Text("Sample layer color")}
        if(index>0) FilterChip(current.clipToBelow,{replace(current.copy(clipToBelow=!current.clipToBelow))},{Text("Clip to layer below")})
        if(current.mask.isNotEmpty()) TextButton({replace(current.copy(mask=emptyList()))}) {Text("Clear layer mask")}
    }
    if (current.type == "Text") {
        var caption by remember(index, current.text) { mutableStateOf(current.text) }
        OutlinedTextField(caption, { caption = it.take(320).lines().take(12).joinToString("\n") },
            modifier=Modifier.fillMaxWidth(),label = { Text("Layer text") }, minLines = 2, maxLines = 5)
        PhotoTextPresets(current.copy(text=caption),{replace(it)})
        WrapActions {
            TextButton({ replace(current.copy(text = caption)) }, enabled = caption != current.text) { Text("Save text") }
            TextButton({ font.launch(arrayOf("*/*")) }) { Text("Import font") }
            if (current.font.isNotBlank()) TextButton({ replace(current.copy(font = "")) }) { Text("Default font") }
        }
        WrapActions {
            listOf("Left", "Center", "Right").forEach { align ->
                FilterChip(current.textAlign==align, {replace(current.copy(textAlign=align))}, {Text("Align " + align.lowercase())})
            }
        }
        WrapActions {
            listOf("Original", "Regular", "Bold", "Italic", "Bold italic").forEach { style ->
                FilterChip(current.textStyle==style, {replace(current.copy(textStyle=style))}, {Text(style)})
            }
        }
        WrapActions {
            FilterChip(current.shadow, {replace(current.copy(shadow=!current.shadow))}, {Text("Text shadow")})
            FilterChip(current.gradient, {replace(current.copy(gradient=!current.gradient))}, {Text("Gradient fill")})
            FilterChip(current.underline,{replace(current.copy(underline=!current.underline))},{Text("Underline")})
            FilterChip(current.strike,{replace(current.copy(strike=!current.strike))},{Text("Strikethrough")})
            FilterChip(current.highlight,{replace(current.copy(highlight=!current.highlight))},{Text("Text highlight")})
        }
        WrapActions {
            for (path in listOf("Straight","Curved","Circular")) {
                FilterChip(current.textPath==path,{replace(current.copy(textPath=path))},{Text("$path text")})
            }
        }
        if (current.text.contains('\n')) PreciseSlider("Line spacing (%)",current.lineSpacing*100,60f..200f,1f,100f,
            {replace(current.copy(lineSpacing=it/100),preview)},{replace(current.copy(lineSpacing=it/100))})
        PreciseSlider("Outline width (% of type size)",current.outline*100,0f..15f,.5f,0f,
            {replace(current.copy(outline=it/100),preview)},{replace(current.copy(outline=it/100))})
    }
    LayerSlider("Horizontal position", current.x, 0f..1f, preview = { replace(current.copy(x = it), preview) }) { replace(current.copy(x = it)) }
    LayerSlider("Vertical position", current.y, 0f..1f, preview = { replace(current.copy(y = it), preview) }) { replace(current.copy(y = it)) }
    LayerSlider("Size", current.scale, .05f..1f, preview = { replace(current.copy(scale = it), preview) }) { replace(current.copy(scale = it)) }
    LayerSlider("Opacity", current.opacity, 0f..1f, preview = { replace(current.copy(opacity = it), preview) }) { replace(current.copy(opacity = it)) }
    PreciseSlider("Layer rotation (degrees)",current.rotationDegrees,-180f..180f,1f,0f,
        {replace(current.copy(rotationDegrees=it),preview)},{replace(current.copy(rotationDegrees=it))})
    if(current.type!="Image") ColorPickerButton(current.color){replace(current.copy(color=it))}
    if (current.type != "Image") WrapActions {
        mapOf("White" to -1, "Black" to 0xff000000.toInt(), "Violet" to 0xffb397ff.toInt(),
            "Amber" to 0xffffbc59.toInt(), "Mint" to 0xff83f1cd.toInt()).forEach { (name, color) ->
            FilterChip(current.color == color, { replace(current.copy(color = color)) }, { Text(name) })
        }
    }
    WrapActions {
        photoBlendModes.keys.forEach { mode ->
            FilterChip(current.blend == mode, { replace(current.copy(blend = mode)) }, { Text(mode) })
        }
    }
    WrapActions {
        TextButton({ move(index - 1) }, enabled = index > 0) { Text("Move backward") }
        TextButton({ move(index + 1) }, enabled = index < layers.lastIndex) { Text("Move forward") }
        TextButton({ update(layers.toMutableList().apply { removeAt(index) }) }) { Text("Remove layer") }
    }
}

@Composable
internal fun LayerSlider(label: String, saved: Float, range: ClosedFloatingPointRange<Float>, preview: (Float) -> Unit = {}, save: (Float) -> Unit) {
    var value by remember(saved) { mutableFloatStateOf(saved) }
    Text("$label  ${"%.2f".format(value)}")
    Slider(value, { value = it; preview(it) }, modifier = Modifier.fillMaxWidth(), valueRange = range,
        onValueChangeFinished = { save(value) })
}
