package com.nexora.edits

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun Dictate(enabled: Boolean, receive: (String) -> Unit, report: (String) -> Unit) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim()
            if (!words.isNullOrEmpty()) receive(words) else report("No speech was recognized")
        }
    }
    OutlinedButton(enabled = enabled, onClick = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Dictate your instruction")
        try { launcher.launch(intent) }
        catch (_: ActivityNotFoundException) { report("Speech recognition is unavailable on this device. You can type your instructions.") }
        catch (_: SecurityException) { report("This device blocked speech recognition. You can type your instructions.") }
    }) { Text("Dictate") }
}

@Composable
internal fun Storyboard(cloud: Cloud, report: (String) -> Unit) {
    var script by rememberSaveable { mutableStateOf("") }
    var raw by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val board = remember(raw) { if (raw.isBlank()) null else JSONObject(raw) }
    val shots = board?.getJSONArray("shots")
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(raw.encodeToByteArray()) }
                }
                report("Storyboard saved")
            } catch (e: Exception) { report(e.message ?: "Unable to save storyboard") }
        }
    }
    Heading("Storyboard", "Turn a script into a timed shot list with camera direction, captions and audio cues.")
    OutlinedTextField(script, { script = it.take(2000) }, modifier = Modifier.fillMaxWidth(),
        minLines = 3, enabled = !busy, label = { Text("Script") })
    Dictate(!busy, { script = listOf(script, it).filter(String::isNotBlank).joinToString(" ").take(2000) }, report)
    Button(enabled = !busy && script.isNotBlank(), onClick = {
        busy = true
        scope.launch {
            try {
                raw = cloud.providerRequest(JSONObject().put("action","storyboard").put("prompt",script.trim())).toString()
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { report(e.message ?: "Unable to create storyboard") }
            finally { busy = false }
        }
    }) { Text(if (busy) "Planning shots…" else "Create shot list") }
    if (board != null && shots != null) {
        val items = List(shots.length()) { shots.getJSONObject(it) }
        Heading(board.getString("title"), "${items.size} shots · ${items.sumOf { it.getInt("seconds") }} seconds")
        items.forEachIndexed { index, shot ->
            Surface(shape = MaterialTheme.shapes.medium) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Shot ${index + 1} · ${shot.getInt("seconds")} s", style = MaterialTheme.typography.labelLarge)
                    Text(shot.getString("scene"), style = MaterialTheme.typography.titleMedium)
                    for ((field,label) in listOf("camera" to "Camera","overlay" to "On-screen text","voiceover" to "Voiceover","music" to "Music")) {
                        val value = shot.getString(field)
                        if (value.isNotBlank()) Text("$label · $value")
                    }
                    EditorActions {
                        fun move(to: Int) {
                            val next = items.toMutableList()
                            next.add(to, next.removeAt(index))
                            raw = JSONObject(board.toString()).put("shots", JSONArray(next)).toString()
                        }
                        TextButton(enabled = index > 0 && !busy, onClick = { move(index - 1) }) { Text("Earlier") }
                        TextButton(enabled = index < items.lastIndex && !busy, onClick = { move(index + 1) }) { Text("Later") }
                    }
                }
            }
        }
        OutlinedButton(onClick = { save.launch("nexora-storyboard.json") }) { Text("Save storyboard") }
    }
}
