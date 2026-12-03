package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
internal fun SyncScreen(model: StudioModel, modifier: Modifier, account: () -> Unit) {
    var cloud by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun refresh(project: Project? = null) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                project?.let { model.sync(it) }
                val rows = model.cloud.syncStatus().getJSONArray("projects")
                cloud = buildMap {
                    repeat(rows.length()) {
                        val row = rows.getJSONObject(it)
                        put(row.getString("id"), row.getString("updated_at"))
                    }
                }
                message = if (project == null) "Cloud records refreshed" else "Editing metadata saved"
            } catch (e: Exception) { message = e.message ?: "Sync failed" }
            finally { busy = false }
        }
    }
    LaunchedEffect(Unit) { if (model.cloud.session != null) refresh() }
    LazyColumn(modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Heading("Cloud sync", "Save a project's edit settings to your account. Source media stays on this device.") }
        if (model.cloud.session == null) item { Button(onClick = account) { Text("Sign in to sync") } }
        else {
            item {
                OutlinedButton(onClick = { refresh() }, enabled = !busy) { Text("Refresh status") }
                Text(if (busy) "Contacting Supabase…" else message)
            }
            items(model.projects, key = { it.id }) { project ->
                ListItem(headlineContent = { Text(project.title) },
                    supportingContent = { Text(cloud[project.id]?.let { "Last cloud save $it" } ?: "Local draft") },
                    trailingContent = { TextButton(onClick = { refresh(project) }, enabled = !busy) { Text("Save to cloud") } })
            }
        }
    }
}
