package com.nexora.edits

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var prompt by remember { mutableStateOf("") }
    var plan by remember(saved) { mutableStateOf(emptyList<PhotoCommand>()) }
    var tab by rememberSaveable { mutableStateOf("Adjust") }
    var format by rememberSaveable { mutableStateOf(studioPrefs(context).getString("photoFormat",PhotoFormat.JPEG.name) ?: PhotoFormat.JPEG.name) }
    var edge by rememberSaveable { mutableIntStateOf(studioPrefs(context).getInt("photoEdge",4096)) }
    var quality by rememberSaveable { mutableIntStateOf(94) }
    val proposed = plan.fold(edit) { current, operation -> operation.apply(current) }
    LaunchedEffect(project.photo) {
        runCatching { withContext(Dispatchers.IO) { decodePhoto(context, requireNotNull(project.photo), previewBudget(context).photoEdge) } }
            .onSuccess { source = it }.onFailure { report(it.message ?: "Could not open photo") }
    }
    val currentProposal by rememberUpdatedState(proposed)
    LaunchedEffect(source, tab == "Retouch") {
        if (tab == "Retouch") return@LaunchedEffect
        source?.let { bitmap ->
            snapshotFlow { currentProposal }.conflate().collect { change ->
                try { preview = withContext(Dispatchers.Default) { renderPhoto(bitmap, change, context) } }
                catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (error: Exception) { report(error.message ?: "Unable to preview this edit") }
            }
        }
    }
    fun save(next: PhotoEdit) { edit = next; commit(project.copy(adjustments = next)) }
    val brush = remember(project.photo) { BrushSettings() }
    val maskBrush=remember(project.id){BrushSettings().apply {mode=com.nexora.editing.BrushMode.Erase}}
    var selectedLayer by rememberSaveable(project.id){mutableIntStateOf(0)}
    var paintingMask by rememberSaveable(project.id){mutableStateOf(false)}
    val maskIndex=selectedLayer.coerceIn(0,edit.layers.lastIndex.coerceAtLeast(0))
    val maskLayer=edit.layers.getOrNull(maskIndex)
    var colorSample by remember(project.id){mutableStateOf<Bitmap?>(null)}
    var sampleLayer by remember(project.id){mutableIntStateOf(-1)}
    fun openSampler(layer:Int) {sampleLayer=layer;colorSample=preview}
    colorSample?.let {frame->
        val target=edit.layers.getOrNull(sampleLayer)
        val applyColor:((Int)->Unit)?=if(target==null) null else {color->
            val layers=edit.layers.toMutableList()
            layers[sampleLayer]=target.copy(color=color or 0xff000000.toInt(),opacity=(color ushr 24)/255f)
            save(edit.copy(layers=layers))
            colorSample=null
        }
        PhotoEyedropper(frame,applyColor,{colorSample=null})
    }
    val monitor: @Composable (Modifier) -> Unit = { area ->
        if (tab=="Layers" && paintingMask && maskLayer!=null) {
            RetouchCanvas(preview,emptyList(),maskBrush,area,"Layer mask canvas") {stroke ->
                val frame=preview
                if(maskLayer.mask.size>=MAX_RETOUCH_STROKES) report("This layer has reached its mask stroke limit")
                else if(frame!=null) {
                    val item=com.nexora.editing.LayerMaskStroke(stroke,maskLayer.x,maskLayer.y,maskLayer.scale,
                        maskLayer.rotationDegrees,frame.width.toFloat()/frame.height)
                    save(edit.copy(layers=edit.layers.toMutableList().apply {set(maskIndex,maskLayer.copy(mask=maskLayer.mask+item))}))
                }
            }
        } else if (tab == "Retouch") RetouchCanvas(source, edit.retouch, brush, area) { stroke ->
            if (edit.retouch.size < MAX_RETOUCH_STROKES) save(edit.copy(retouch = edit.retouch + stroke))
            else report("This project has reached its $MAX_RETOUCH_STROKES-stroke limit")
        } else PhotoMonitor(source, preview, undo, redo, canUndo, canRedo, area)
    }
    val inspector: @Composable (Modifier) -> Unit = { panel ->
        BoxWithConstraints(panel.background(creativePanel)) {
            val compactTools=maxHeight < 235.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.35f
            Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(key(tab) { rememberScrollState() })
                .padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (tab) {
                    "Effects" -> PhotoEffectsPanel(edit, { edit=it }, ::save,source)
                    "Retouch" -> RetouchPanel(brush, undo, redo, canUndo, canRedo)
                    "Adjust" -> {
                        var group by rememberSaveable { mutableStateOf("Basic") }
                        WrapActions { listOf("Basic","Pro grade","Primaries","Color wheels","Curves","HSL","LUT").forEach { name ->
                            CreativeTab(name,group==name,{group=name})
                        } }
                        if (group == "Basic") PhotoAdjustmentPanel(edit, { edit = it }, ::save)
                        else if (group == "HSL") PhotoHslPanel(edit, { edit = it }, ::save)
                        else if (group=="Primaries" || group=="Color wheels") PrimaryGradePanel(edit,group=="Color wheels",{edit=it},::save)
                        else if (group == "LUT") PhotoLutPanel(edit, { edit = it }, ::save, report)
                        else PhotoGradingPanel(edit, group == "Curves", { edit = it }, ::save)
                        WrapActions {
                            OutlinedButton({openSampler(-1)},enabled=preview!=null){Text("Preview eyedropper")}
                            OutlinedButton({ save(edit.copy(saturation = 0f)) }) { Text("Monochrome") }
                            OutlinedButton({ save(edit.copy(saturation = 1.4f, contrast = 1.15f)) }) { Text("Vivid") }
                            TextButton({ save(PhotoEdit()) }) { Text("Reset edits") }
                        }
                    }
                    "Transform" -> {
                        WrapActions {
                            OutlinedButton({ save(edit.copy(rotation = (edit.rotation + 90) % 360)) }) { Text("Rotate 90°") }
                            OutlinedButton({ save(edit.copy(flipped = !edit.flipped)) }) { Text("Flip horizontally") }
                        }
                        PhotoCanvasPanel(edit.canvas,{edit=edit.copy(canvas=it)},{save(edit.copy(canvas=it))})
                        Text("Aspect ratio")
                        WrapActions {
                            mapOf("Original" to 0f, "Square" to 1f, "4:5" to .8f, "9:16" to 9f/16, "16:9" to 16f/9).forEach { (name, ratio) ->
                                FilterChip(edit.aspectRatio == ratio, { save(edit.copy(aspectRatio = ratio)) }, { Text(name) })
                            }
                        }
                        LayerSlider("Straighten", edit.straighten, -15f..15f, preview = { edit = edit.copy(straighten = it) }) { save(edit.copy(straighten = it)) }
                        Text("Center crop  ${(100 * edit.crop).toInt()}%")
                        Slider(edit.crop, { edit = edit.copy(crop = it) }, valueRange = .25f..1f, onValueChangeFinished = { save(edit) })
                    }
                    "Layers" -> if(paintingMask && maskLayer!=null) {
                        Button({paintingMask=false}) {Text("Done masking")}
                        RetouchPanel(maskBrush,undo,redo,canUndo,canRedo,"Mask · ${maskIndex+1} · ${maskLayer.type}")
                    } else PhotoLayers(edit.layers, { edit = edit.copy(layers = it) }, { save(edit.copy(layers = it)) }, report,
                        maskIndex,{selectedLayer=it},{paintingMask=true},{openSampler(maskIndex)})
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
                            try { plan = cloud.plan(prompt) }
                            catch (e: Exception) { report(e.message ?: "Unable to create a plan") }
                            finally { busy = false }
                        } }, enabled = !busy && prompt.isNotBlank() && source != null && cloud.session != null) {
                            Text(if (busy) "Preparing…" else "Preview AI edits")
                        }
                        if (cloud.session == null) Text("Sign in under Account to use AI.")
                    }
                    "Export" -> {
                        val outputFormat = PhotoFormat.valueOf(format)
                        WrapActions {
                            PhotoFormat.entries.forEach { option ->
                                FilterChip(outputFormat == option, { format = option.name }, { Text(option.label) })
                            }
                        }
                        Text("Maximum long edge")
                        WrapActions {
                            listOf(720, 1080, 2048, 4096, 8192).forEach { size ->
                                FilterChip(edge == size, { edge = size }, { Text("$size px") })
                            }
                        }
                        PreciseSlider("Long edge (px)", edge.toFloat(), 16f..8192f, 1f, 4096f,
                            { edge = it.toInt() }, { edge = it.toInt() })
                        if (outputFormat != PhotoFormat.PNG) {
                            PreciseSlider("${outputFormat.label} quality",quality.toFloat(),1f..100f,1f,94f,
                                { quality = it.toInt() }, { quality = it.toInt() })
                        }
                        Button({ busy = true; scope.launch {
                            try { exported(withContext(Dispatchers.IO) { exportPhoto(context, project.copy(adjustments = edit), outputFormat, edge, quality) }) }
                            catch (e: Exception) { report(e.message ?: "Export failed") }
                            finally { busy = false }
                        } }, enabled = !busy && source != null && plan.isEmpty()) { Text(if (busy) "Exporting…" else "Save to gallery") }
                    }
                }
                if (plan.isNotEmpty()) {
                    Text("Previewing ${plan.size} proposed edits")
                    plan.forEach { Text(it.toString()) }
                    WrapActions {
                        Button({ save(proposed); plan = emptyList() }) { Text("Apply edits") }
                        TextButton({ plan = emptyList() }) { Text("Discard") }
                    }
                }
            }
            PhotoDock(tab,compactTools) { tab = it; paintingMask=false }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().imePadding()) {
        if ((maxWidth > maxHeight && maxWidth >= 530.dp) || maxWidth >= 840.dp) {
            Row(Modifier.fillMaxSize()) {
                monitor(Modifier.weight(1.15f).fillMaxHeight())
                inspector(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                monitor(Modifier.weight(.90f).fillMaxWidth())
                inspector(Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PhotoAdjustmentPanel(edit: PhotoEdit, preview: (PhotoEdit) -> Unit, save: (PhotoEdit) -> Unit) {
    var setting by rememberSaveable { mutableStateOf("Brightness") }
    val value = when (setting) {
        "Brightness" -> edit.brightness
        "Contrast" -> edit.contrast
        "Saturation" -> edit.saturation
        "Warmth" -> edit.warmth
        else -> edit.vignette
    }
    val range = when (setting) {
        "Brightness" -> -.5f..0.5f
        "Contrast" -> .5f..2f
        "Saturation" -> 0f..2f
        "Warmth" -> -1f..1f
        else -> 0f..1f
    }
    fun changed(amount: Float) = when (setting) {
        "Brightness" -> edit.copy(brightness = amount)
        "Contrast" -> edit.copy(contrast = amount)
        "Saturation" -> edit.copy(saturation = amount)
        "Warmth" -> edit.copy(warmth = amount)
        else -> edit.copy(vignette = amount)
    }
    PreciseSlider(setting, value, range, .01f, if (setting in setOf("Contrast","Saturation")) 1f else 0f,
        { preview(changed(it)) }, { save(changed(it)) })
    WrapActions {
        listOf("Brightness", "Contrast", "Saturation", "Warmth", "Vignette").forEach { name ->
            FilterChip(setting == name, { setting = name }, { Text(name) })
        }
    }
}
