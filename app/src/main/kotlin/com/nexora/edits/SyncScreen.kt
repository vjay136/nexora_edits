package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class SyncAction(val title: String, val detail: String, val execute: suspend () -> Unit)

@Composable
internal fun SyncScreen(model: StudioModel, modifier: Modifier, account: () -> Unit) {
    val cloud = model.cloud.projects
    val email = model.cloud.session?.email
    var index by remember(email) { mutableStateOf<CloudIndex?>(null) }
    var message by remember(email) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var action by remember(email) { mutableStateOf<SyncAction?>(null) }
    var viewing by remember(email) { mutableStateOf<CloudHead?>(null) }
    var versions by remember { mutableStateOf(emptyList<CloudVersion>()) }
    var more by remember { mutableStateOf(false) }
    var showBackups by remember(email) { mutableStateOf(false) }
    var comparison by remember(email) { mutableStateOf<Pair<String,RevisionDiff>?>(null) }
    val scope = rememberCoroutineScope()
    fun perform(done: String, work: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                work()
                message = done
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { message = e.message ?: "Cloud request failed" }
            finally { busy = false }
        }
    }
    fun refresh() = perform("Cloud records refreshed") { index = cloud.status() }
    fun restore(head: CloudHead, version: Long?, status: CloudIndex) {
        val historical = version != null && version != head.stamp.revision
        action = SyncAction(if (historical) "Restore revision $version?" else "Load cloud copy?",
            if (historical) "Replace the local draft and save this revision as the latest cloud copy."
            else "Replace this device’s draft with the selected cloud copy.") {
            model.restoreCloud(head,version,status)
            index = cloud.status()
        }
    }
    fun loadVersions(head: CloudHead, status: CloudIndex, cursor: Long?) = perform("Revision history loaded") {
        val page = cloud.history(head,status,cursor)
        versions = if (cursor == null) page else versions + page
        more = page.size == 20
        viewing = head
    }
    LaunchedEffect(email) { if (email != null) refresh() }
    Column(modifier) {
    val current=index
    if(email!=null && current!=null) Row(Modifier.padding(horizontal=20.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        FilterChip(selected=!showBackups,onClick={showBackups=false},label={Text("Edit settings")})
        FilterChip(selected=showBackups,onClick={showBackups=true},label={Text("Media backups")})
    }
    if(showBackups && current!=null) BackupScreen(model,current.owner,Modifier.weight(1f))
    else LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { WorkspaceHeading("Cloud sync", R.drawable.studio_layers, "Save edit settings to your account. Source media stays on this device.") }
        if (email == null) item { Button(onClick = account) { Text("Sign in to sync") } }
        else {
            item {
                WorkspaceCard {
                OutlinedButton(onClick = { refresh() }, enabled = !busy) { Text("Refresh status") }
                Text(if (busy) "Contacting Supabase…" else message)
                }
            }
            val status = index
            if (status != null) {
                if (!status.revisions) item { Text("Cloud saves use timestamp checks. Motion sync and revision history require the project-history database update.") }
                val local = model.projects.associateBy { it.id }
                items((local.keys + status.heads.keys).toList(), key = { it }) { id ->
                    val project = local[id]
                    val head = status.heads[id]
                    val baseline = cloud.baseline(status.owner,id)
                    val different = head != null && baseline?.updatedAt != head.stamp.updatedAt
                    WorkspaceCard {
                        Text(project?.title ?: head?.title.orEmpty(), style = MaterialTheme.typography.titleMedium)
                        Text(when {
                            head == null -> "Local draft"
                            project == null -> "Available in cloud"
                            different -> "Cloud copy available for review"
                            else -> "Last cloud save ${head.stamp.updatedAt}"
                        })
                        EditorActions {
                            if (project != null) TextButton(enabled = !busy, onClick = {
                                if (different) action = SyncAction("Replace cloud copy?", "Save this local draft over the cloud copy you reviewed.") {
                                    model.sync(project,status,true)
                                    index = cloud.status()
                                } else perform("Editing metadata saved") {
                                    model.sync(project,status)
                                    index = cloud.status()
                                }
                            }) { Text("Save to cloud") }
                            if (head != null) TextButton(enabled = !busy, onClick = { restore(head,null,status) }) { Text("Load latest") }
                            if (head != null && status.revisions) TextButton(enabled = !busy, onClick = {
                                loadVersions(head,status,null)
                            }) { Text("Versions") }
                            if (project!=null && head!=null) TextButton(enabled=!busy,onClick={
                                perform("Compared cloud and local settings") {
                                    comparison="Cloud → local draft" to compareDocuments(
                                        cloud.download(head,null,status),model.projectDocument(project))
                                }
                            }){Text("Compare")}
                        }
                    }
                }
            }
        }
    }
    }
    viewing?.let { head ->
        val status = index ?: return@let
        AlertDialog(onDismissRequest = { viewing = null }, title = { Text("Cloud revisions") },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) {
                versions.forEach { version ->
                    Text("Revision ${version.revision} · ${version.title}\n${version.createdAt}")
                    EditorActions {
                        TextButton(onClick={viewing=null;restore(head,version.revision,status)},enabled=!busy){Text("Restore")}
                        if(version.revision!=head.stamp.revision)TextButton(enabled=!busy,onClick={
                            perform("Compared cloud revisions"){
                                val prior=cloud.download(head,version.revision,status)
                                comparison="Revision ${version.revision} → ${head.stamp.revision}" to compareDocuments(prior,cloud.download(head,null,status))
                                viewing=null
                            }
                        }){Text("Compare to latest")}
                    }
                }
                if (more) TextButton(onClick = { loadVersions(head,status,versions.last().revision) }, enabled = !busy) { Text("Load older revisions") }
            } }, confirmButton = { TextButton(onClick = { viewing = null }) { Text("Close") } })
    }
    comparison?.let { (title,diff)->
        AlertDialog(onDismissRequest={comparison=null},title={Text(title)},text={
            LazyColumn(Modifier.heightIn(max=360.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                if(diff.changes.isEmpty())item{Text("The edit settings match.")}
                items(diff.changes){change->Column{
                    Text(change.field,style=MaterialTheme.typography.labelLarge)
                    Text("${change.before} → ${change.after}")
                }}
                if(diff.truncated)item{Text("Showing the first ${diff.changes.size} changes.")}
            }
        },confirmButton={TextButton(onClick={comparison=null}){Text("Close")}})
    }
    action?.let { selected ->
        AlertDialog(onDismissRequest = { action = null }, title = { Text(selected.title) },
            text = { Text(selected.detail) }, confirmButton = {
                TextButton(onClick = { action = null; perform("Project synchronized",selected.execute) }) { Text("Confirm") }
            }, dismissButton = { TextButton(onClick = { action = null }) { Text("Cancel") } })
    }
}
