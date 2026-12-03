package com.nexora.edits

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nexora.editing.PhotoCommand
import com.nexora.editing.PhotoEdit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun EditorActions(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

@Composable
internal fun PhotoStudio(project: Project, canUndo: Boolean, canRedo: Boolean, cloud: Cloud, modifier: Modifier,
    commit: (Project) -> Unit, undo: () -> Unit, redo: () -> Unit, exported: (Uri) -> Unit, report: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val saved = project.adjustments
    var edit by remember(saved) { mutableStateOf(saved) }
    var original by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf("") }
    var plan by remember(saved) { mutableStateOf(emptyList<PhotoCommand>()) }
    var tab by remember { mutableStateOf("Adjust") }
    var png by remember { mutableStateOf(false) }
    var edge by remember { mutableIntStateOf(4096) }
    var quality by remember { mutableIntStateOf(94) }
    val proposed = plan.fold(edit) { current, operation -> operation.apply(current) }
    LaunchedEffect(project.photo) {
        runCatching { withContext(Dispatchers.IO) { decodePhoto(context, requireNotNull(project.photo), 1080) } }
            .onSuccess { source = it }.onFailure { report(it.message ?: "Could not open photo") }
    }
    LaunchedEffect(source, proposed) {
        source?.let { bitmap ->
            try { preview = withContext(Dispatchers.Default) { renderPhoto(bitmap, proposed, context) } }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (error: Exception) { preview = null; report(error.message ?: "Unable to preview this edit") }
        }
    }
    fun save(next: PhotoEdit) { edit = next; commit(project.copy(adjustments = next)) }
    Column(modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val picture = if (original) source else preview
        Box(Modifier.fillMaxWidth().height(250.dp), contentAlignment = Alignment.Center) {
            picture?.let { Image(it.asImageBitmap(), "Photo preview", Modifier.fillMaxSize()) }
        }
        EditorActions {
            TextButton({ original = !original }) { Text(if (original) "Show edits" else "Compare original") }
            TextButton(undo, enabled = canUndo) { Text("Undo") }
            TextButton(redo, enabled = canRedo) { Text("Redo") }
        }
        EditorActions {
            listOf("Adjust", "Transform", "Text", "Layers", "AI", "Export").forEach {
                FilterChip(selected = tab == it, onClick = { tab = it }, label = { Text(it) })
            }
        }
        when (tab) {
            "Adjust" -> {
                for (setting in listOf("Brightness", "Contrast", "Saturation")) {
                    val value = when (setting) { "Brightness" -> edit.brightness; "Contrast" -> edit.contrast; else -> edit.saturation }
                    Text("$setting  ${"%.2f".format(value)}")
                    Slider(value, { edit = when (setting) {
                        "Brightness" -> edit.copy(brightness = it)
                        "Contrast" -> edit.copy(contrast = it)
                        else -> edit.copy(saturation = it)
                    } }, onValueChangeFinished = { save(edit) }, valueRange = when (setting) {
                        "Brightness" -> -.5f..0.5f; "Contrast" -> .5f..2f; else -> 0f..2f
                    })
                }
                LayerSlider("Warmth", edit.warmth, -1f..1f) { save(edit.copy(warmth = it)) }
                LayerSlider("Vignette", edit.vignette, 0f..1f) { save(edit.copy(vignette = it)) }
                EditorActions {
                    OutlinedButton({ save(edit.copy(saturation = 0f)) }) { Text("Monochrome") }
                    OutlinedButton({ save(edit.copy(saturation = 1.4f, contrast = 1.15f)) }) { Text("Vivid") }
                    TextButton({ save(PhotoEdit()) }) { Text("Reset edits") }
                }
            }
            "Transform" -> {
                EditorActions {
                    OutlinedButton({ save(edit.copy(rotation = (edit.rotation + 90) % 360)) }) { Text("Rotate 90°") }
                    OutlinedButton({ save(edit.copy(flipped = !edit.flipped)) }) { Text("Flip horizontally") }
                }
                Text("Aspect ratio")
                EditorActions {
                    mapOf("Original" to 0f, "Square" to 1f, "4:5" to .8f, "9:16" to 9f/16, "16:9" to 16f/9).forEach { (name, ratio) ->
                        FilterChip(edit.aspectRatio == ratio, { save(edit.copy(aspectRatio = ratio)) }, { Text(name) })
                    }
                }
                LayerSlider("Straighten", edit.straighten, -15f..15f) { save(edit.copy(straighten = it)) }
                Text("Center crop  ${(100 * edit.crop).toInt()}%")
                Slider(edit.crop, { edit = edit.copy(crop = it) }, valueRange = .25f..1f, onValueChangeFinished = { save(edit) })
            }
            "Layers" -> PhotoLayers(edit.layers, { save(edit.copy(layers = it)) }, report)
            "Text" -> {
                OutlinedTextField(edit.caption, { edit = edit.copy(caption = it.take(80)) }, label = { Text("Caption") }, singleLine = true)
                Button({ save(edit) }, enabled = edit.caption != saved.caption) { Text("Save caption") }
            }
            "AI" -> {
                Text("Describe a photo adjustment. Only your instructions are sent.")
                OutlinedTextField(prompt, { prompt = it.take(1500); plan = emptyList() }, enabled = !busy, label = { Text("Editing instructions") })
                Dictate(!busy, { words ->
                    prompt = listOf(prompt, words).filter(String::isNotBlank).joinToString(" ").take(1500)
                    plan = emptyList()
                }, report)
                Button({ busy = true; scope.launch {
                    try { plan = cloud.plan(prompt); original = false }
                    catch (e: Exception) { report(e.message ?: "Unable to create a plan") }
                    finally { busy = false }
                } }, enabled = !busy && prompt.isNotBlank() && source != null && cloud.session != null) {
                    Text(if (busy) "Preparing…" else "Preview AI edits")
                }
                if (cloud.session == null) Text("Sign in under Account to use AI.")
            }
            "Export" -> {
                EditorActions {
                    FilterChip(!png, { png = false }, { Text("JPEG") })
                    FilterChip(png, { png = true }, { Text("PNG") })
                }
                Text("Maximum long edge")
                EditorActions {
                    listOf(720, 1080, 2048, 4096).forEach { size ->
                        FilterChip(edge == size, { edge = size }, { Text("$size px") })
                    }
                }
                if (!png) {
                    Text("JPEG quality  $quality")
                    Slider(quality.toFloat(), { quality = it.toInt() }, valueRange = 50f..100f)
                }
                Button({ busy = true; scope.launch {
                    try { exported(withContext(Dispatchers.IO) { exportPhoto(context, project.copy(adjustments = edit), png, edge, quality) }) }
                    catch (e: Exception) { report(e.message ?: "Export failed") }
                    finally { busy = false }
                } }, enabled = !busy && source != null && plan.isEmpty()) { Text(if (busy) "Exporting…" else "Save to gallery") }
            }
        }
        if (plan.isNotEmpty()) {
            Text("Previewing ${plan.size} proposed edits")
            plan.forEach { Text(it.toString()) }
            EditorActions {
                Button({ save(proposed); plan = emptyList() }) { Text("Apply edits") }
                TextButton({ plan = emptyList() }) { Text("Discard") }
            }
        }
    }
}
