package com.nexora.edits

import androidx.compose.foundation.layout.*
import com.nexora.editing.imageStyles
import com.nexora.editing.styledImagePrompt
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun AiStudio(model: StudioModel, modifier: Modifier, pick: () -> Unit, accountPage: () -> Unit, report: (String) -> Unit) {
    var tab by rememberSaveable { mutableStateOf("Generate") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var style by rememberSaveable {mutableStateOf("As described")}
    var crop by rememberSaveable {mutableFloatStateOf(0f)}
    var steps by rememberSaveable { mutableIntStateOf(4) }
    var available by remember { mutableStateOf(false) }
    var paid by remember { mutableStateOf(false) }
    var confirmPaid by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf("Checking availability…") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val cloud = model.cloud
    val tabState = rememberSaveableStateHolder()
    suspend fun refresh() {
        val reply = cloud.imageStatus()
        available = reply.getBoolean("available")
        paid = reply.optString("costClass") == "paid"
        confirmPaid = false
        state = when {
            available -> "Ready to generate"
            reply.optBoolean("quotaExhausted") -> "Image generation quota exhausted. Try again after the next UTC reset."
            else -> "Image generation is currently unavailable."
        }
    }
    fun run(label: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        state = label
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state = e.message ?: "Request failed"; report(state) }
            finally { busy = false }
        }
    }
    LaunchedEffect(cloud) {
        if (cloud.session != null) {
            busy = true
            try { refresh() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { state = e.message ?: "Image generation unavailable" }
            finally { busy = false }
        }
    }
    Column(modifier.background(CreativeInk).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val shape=RoundedCornerShape(14.dp)
        Box(Modifier.fillMaxWidth().height(118.dp).clip(shape).border(1.dp,CreativeLine,shape)) {
            Image(painterResource(R.drawable.neon_studio_cover),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(CreativeInk.copy(alpha=.90f),Color.Transparent))))
            Text("AI Studio",Modifier.align(Alignment.BottomStart).padding(16.dp),style=MaterialTheme.typography.headlineMedium,color=Color.White)
        }
        CreativeTileGrid(linkedMapOf("Generate" to R.drawable.studio_ai,"Video" to R.drawable.studio_video,
            "Edit photo" to R.drawable.studio_photo,"Storyboard" to R.drawable.studio_layers),tab,{tab=it})
        if (tab == "Edit photo") {
            Heading("Photo edit assistant", "Preview adjustments, rotation, and captions before applying them.")
            CreativeAction("Open a photo",action=pick)
        } else if (tab == "Storyboard") {
            if (cloud.session == null) {
                Heading("Storyboard", "Sign in to turn a script into a shot list.")
                CreativeAction("Sign in",action=accountPage)
            } else tabState.SaveableStateProvider("storyboard") { Storyboard(cloud, report) }
        } else if (tab == "Video") {
            if (cloud.session == null) {
                Heading("Generate a video", "Sign in to create and track video jobs.")
                CreativeAction("Sign in",action=accountPage)
            } else VideoGeneration(model)
        } else if (cloud.session == null) {
            Heading("Generate an image", "Sign in to create a photo project from a prompt.")
            CreativeAction("Sign in",action=accountPage)
        } else {
            Heading("Generate an image")
            Text(state)
            OutlinedTextField(prompt, { prompt = it.take(2000) }, label = { Text("Describe your image") },
                modifier = Modifier.fillMaxWidth(), minLines = 3, enabled = !busy)
            PromptAssistant(cloud, prompt, !busy, { prompt = it }, report)
            Text("Visual style")
            var showStyles by remember { mutableStateOf(false) }
            val composed=remember(prompt,style){runCatching {styledImagePrompt(prompt,style)}.getOrNull()}
            Box {
                OutlinedButton({showStyles=true},Modifier.fillMaxWidth(),enabled=!busy){Text(style)}
                DropdownMenu(showStyles,{showStyles=false}) { (listOf("As described")+imageStyles.keys).forEach {name->
                    DropdownMenuItem({Text(name)},{style=name;showStyles=false})
                } }
            }
            imageStyles[style]?.let {Text(it,style=MaterialTheme.typography.bodySmall)}
            if(prompt.isNotBlank() && composed==null) Text("Shorten the description to fit this visual direction.")
            Text("Project crop")
            WrapActions {listOf("Original" to 0f,"Square" to 1f,"Portrait" to .8f,"Story" to 9f/16f,"Wide" to 16f/9f).forEach {(name,value)->
                FilterChip(crop==value,{crop=value},{Text(name)},enabled=!busy)
            }}
            Text("Diffusion steps · $steps")
            Slider(value = steps.toFloat(), onValueChange = { steps = kotlin.math.round(it).toInt() },
                valueRange = 1f..8f, steps = 6, enabled = !busy)
            if (paid) Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(checked = confirmPaid, onCheckedChange = { confirmPaid = it }, enabled = !busy)
                Text("Authorize one billable studio image request")
            }
            CreativeAction("Generate and open project",enabled = !busy && available && composed!=null && (!paid || confirmPaid)) {
                val authorized = paid && confirmPaid
                confirmPaid = false
                run("Generating image…") { model.generatePhoto(requireNotNull(composed), steps, authorized,crop) }
            }
            TextButton(enabled = !busy, onClick = { run("Checking availability…") { refresh() } }) { Text("Refresh status") }
        }
    }
}
