package com.nexora.edits

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

private data class VideoJob(val id: String, val prompt: String, val status: String)
private val pendingStates = setOf("submitting", "starting", "processing")

@Composable
internal fun VideoGeneration(model: StudioModel) {
    val context = LocalContext.current
    val cloud = model.cloud
    val scope = rememberCoroutineScope()
    var jobs by remember { mutableStateOf(emptyList<VideoJob>()) }
    var enabled by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("Checking video availability…") }
    var prompt by rememberSaveable { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var image by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> image = uri }
    suspend fun listJobs() {
        val response = cloud.providerRequest(JSONObject().put("action", "video-list"))
        enabled = response.getBoolean("enabled")
        val items = response.getJSONArray("jobs")
        jobs = List(items.length()) { index ->
            val job = items.getJSONObject(index)
            VideoJob(job.getString("id"), job.getString("prompt"), job.getString("status"))
        }
        note = if (enabled) "Ready to generate" else "Video generation is currently unavailable."
    }
    fun run(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { note = e.message ?: "Video request failed" }
            finally { busy = false }
        }
    }
    LaunchedEffect(cloud) {
        try {
            listJobs()
            while (true) {
                delay(8000)
                val pending = jobs.filter { it.status in pendingStates }
                if (busy || pending.isEmpty()) continue
                for (job in pending) cloud.providerRequest(JSONObject().put("action", "video-status").put("job", job.id))
                listJobs()
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { note = e.message ?: "Video status unavailable" }
    }

    Heading("Generate a video", note)
    image?.let {selected ->
        val frame by produceState<android.graphics.Bitmap?>(null,selected) {
            value=null
            value=try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){decodePhoto(context,selected,440)}
            } catch(e:CancellationException){throw e} catch(_:Exception){null}
        }
        frame?.let {bitmap ->
            val shape=RoundedCornerShape(10.dp)
            Image(bitmap.asImageBitmap(),"Selected first frame",Modifier.fillMaxWidth().height(136.dp).clip(shape)
                .background(CreativeInk).border(1.dp,CreativeLine,shape),contentScale=ContentScale.Fit)
        }
    }
    OutlinedTextField(prompt, { prompt = it.take(1500) }, label = { Text("Scene and camera movement") },
        minLines = 2, modifier = Modifier.fillMaxWidth(), enabled = !busy)
    Row {
        TextButton(onClick = { picker.launch(arrayOf("image/*")) }, enabled = !busy) {
            Text(if (image == null) "Select first frame" else "Change first frame")
        }
        if (image != null) TextButton(onClick = { image = null }, enabled = !busy) { Text("Remove frame") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(consent, { consent = it }, enabled = !busy && enabled)
        Text("Send my prompt and selected frame to generate a video.")
    }
    CreativeAction(if (image == null) "Generate from text" else "Animate first frame",enabled = consent && enabled && !busy && prompt.isNotBlank()) {
        run {
            consent = false
            note = "Submitting video job…"
            val request = JSONObject().put("action", "video-create").put("job", UUID.randomUUID().toString())
                .put("confirmCost", true).put("prompt", prompt.trim())
            image?.let { request.put("image", cloud.uploadFirstFrame(context, it)) }
            cloud.providerRequest(request)
            listJobs()
        }
    }
    TextButton(enabled = !busy, onClick = { run {
        listJobs()
        jobs.filter { it.status in pendingStates }.forEach { cloud.providerRequest(JSONObject().put("action","video-status").put("job",it.id)) }
        listJobs()
    } }) { Text("Refresh video jobs") }
    for (job in jobs) {
        Surface(shape = MaterialTheme.shapes.medium,color=CreativeSurface,border=androidx.compose.foundation.BorderStroke(1.dp,CreativeLine)) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(job.prompt, maxLines = 2)
                Text(job.status.replace('_', ' '), style = MaterialTheme.typography.labelMedium)
                when (job.status) {
                    "starting", "processing" -> TextButton(enabled = !busy, onClick = { run {
                        cloud.providerRequest(JSONObject().put("action","video-cancel").put("job",job.id))
                        listJobs()
                    } }) { Text("Cancel generation") }
                    "succeeded" -> TextButton(enabled = !busy, onClick = { run {
                        val response = cloud.providerRequest(JSONObject().put("action","video-status").put("job",job.id))
                        check(!response.isNull("output")) { "Generated video expired or unavailable" }
                        model.importGeneratedVideo(response.getString("output"),job.prompt)
                    } }) { Text("Download and edit") }
                }
            }
        }
    }
}
