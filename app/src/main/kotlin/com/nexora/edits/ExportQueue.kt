package com.nexora.edits

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun ExportQueue(model:StudioModel,modifier:Modifier,report:(String)->Unit) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val manager=remember{WorkManager.getInstance(ctx)}
    val jobs by remember {manager.getWorkInfosByTagFlow(EXPORT_QUEUE)}.collectAsState(emptyList())
    var retryable by remember { mutableStateOf(emptySet<java.util.UUID>()) }
    LaunchedEffect(jobs) { retryable = pruneExportSnapshots(ctx,jobs) }
    var adding by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf(setOf<String>())}
    var output by remember {mutableStateOf<Uri?>(null)}
    var submitting by remember{mutableStateOf(false)}
    LazyColumn(modifier.padding(horizontal=18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {WorkspaceHeading("Export queue",R.drawable.studio_export,"Queue a saved version for background rendering. Output goes to your Nexora Edits gallery album.")}
        item {Button({adding=true},enabled=model.projects.isNotEmpty()){Text("Queue projects")}}
        if(jobs.isEmpty())item{WorkspaceCard { Text("No queued exports",style=MaterialTheme.typography.titleMedium) }}
        items(jobs,key={it.id}) {job->
            val title=job.tags.find {it.startsWith("title=")}?.removePrefix("title=") ?: "Export"
            val label=when(job.state){
                WorkInfo.State.ENQUEUED->"Queued";WorkInfo.State.RUNNING->job.progress.getString("phase") ?: job.progress.getInt("percent",-1).takeIf{it>=0}?.let{"Rendering · $it%"} ?: "Rendering";WorkInfo.State.SUCCEEDED->"Saved"
                WorkInfo.State.FAILED->job.outputData.getString("error") ?: "Failed"
                WorkInfo.State.BLOCKED->"Waiting";WorkInfo.State.CANCELLED->"Cancelled"
            }
            ListItem(headlineContent={Text(title)},supportingContent={
                Column {
                    Text(label)
                    if(job.state==WorkInfo.State.RUNNING){
                        val percent=job.progress.getInt("percent",-1)
                        if(percent in 0..100) LinearProgressIndicator(progress={percent/100f},modifier=Modifier.fillMaxWidth())
                        else LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
                    }
                }
            },trailingContent={
                if(!job.state.isFinished) TextButton({manager.cancelWorkById(job.id)}){Text("Cancel")}
                else if(job.state==WorkInfo.State.SUCCEEDED)TextButton({
                    job.outputData.getString("uri")?.let {output=Uri.parse(it)}
                }){Text("Open")} else if(job.id in retryable) TextButton({
                    scope.launch {runCatching {retryQueued(ctx,job)}.onFailure {report(it.message ?: "Retry failed")}}
                }){Text("Retry")}
            })
        }
    }
    output?.let {ExportActions(it,ctx.contentResolver.getType(it) ?: "application/octet-stream",{output=null},report)}
    if(adding)AlertDialog(onDismissRequest={if(!submitting)adding=false},title={Text("Queue saved projects")},text={
        Column {
            Text("Photo · PNG up to 4096 px. Animation · 15 fps GIF. Video · saved export profile.")
            LazyColumn(Modifier.heightIn(max=260.dp)) {items(model.projects,key={it.id}) {p->
                FilterChip(p.id in selected,{selected=if(p.id in selected) selected-p.id else selected+p.id},{Text(p.title)})
            }}
        }
    },confirmButton={Button({
        submitting=true
        scope.launch {
            try { for(p in model.projects.filter {it.id in selected}){enqueueDraft(ctx,p);selected=selected-p.id};adding=false }
            catch(e:Exception){report(e.message ?: "Could not queue export")}finally{submitting=false}
        }
    },enabled=selected.isNotEmpty() && !submitting){Text("Queue selected")}},dismissButton={TextButton({adding=false},enabled=!submitting){Text("Close")}})
}

private suspend fun retryQueued(context: Context,job:WorkInfo)=withContext(Dispatchers.IO){
    val file=java.io.File(context.filesDir,"export-queue/${job.id}.json")
    val output = job.tags.firstOrNull { it.startsWith("output=") }?.removePrefix("output=")?.let(java.util.UUID::fromString) ?: job.id
    enqueueDraft(context,Projects(context).decodeLocal(JSONObject(android.util.AtomicFile(file).readFully().decodeToString())),output)
}
