package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private data class BackupAction(val title:String,val detail:String,val label:String,val work:suspend ()->Unit)

@Composable
internal fun BackupScreen(model:StudioModel,owner:String,modifier:Modifier=Modifier) {
    val scope=rememberCoroutineScope()
    var items by remember(owner){mutableStateOf(emptyList<CloudBackup>())}
    var next by remember(owner){mutableStateOf<Int?>(null)}
    var busy by remember(owner){mutableStateOf(false)}
    var message by remember(owner){mutableStateOf("")}
    var action by remember(owner){mutableStateOf<BackupAction?>(null)}
    var picking by remember(owner){mutableStateOf(false)}
    suspend fun load(offset:Int) {
        val result=model.backups.list(owner,offset)
        items=if(offset==0)result.items else (items+result.items).distinctBy {it.file}
        next=result.next
    }
    fun run(work:suspend ()->Unit) {
        if(busy)return
        busy=true;message=""
        scope.launch {
            try{work()}catch(e:CancellationException){throw e}
            catch(e:Exception){message=e.message ?: "Backup request failed"}finally{busy=false}
        }
    }
    LaunchedEffect(owner){run {load(0)}}
    LazyColumn(modifier.padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item {WorkspaceHeading("Media backups",R.drawable.studio_layers,"Save a private copy of a project with its source files. Each compressed backup can use up to 50 MiB of your account storage.")}
        item {EditorActions {
            Button(enabled=!busy && model.projects.isNotEmpty(),onClick={picking=true}){Text("Back up project")}
            TextButton(enabled=!busy,onClick={run {load(0)}}){Text("Refresh backups")}
        }}
        if(busy || message.isNotBlank()) item {Text(if(busy)"Working on your cloud backup…" else message)}
        if(!busy && items.isEmpty() && message.isEmpty())item{Text("No media backups yet")}
        items(items,key={it.file}){item->
            WorkspaceCard {
                Text(item.title,style=MaterialTheme.typography.titleMedium)
                Text("${item.created} · ${(item.size+1023)/1024} KiB")
                EditorActions {
                    TextButton(enabled=!busy,onClick={action=BackupAction("Restore backup?","Create a new local project from this backup and its source files.","Restore"){
                        model.restoreBackup(owner,item);message="Restored to Projects"
                    }}){Text("Restore copy")}
                    TextButton(enabled=!busy,onClick={action=BackupAction("Delete backup?","Remove this private cloud backup and its bundled source files.","Delete"){
                        model.backups.delete(owner,item);load(0);message="Backup deleted"
                    }}){Text("Delete")}
                }
            }
        }
        next?.let {offset->item{TextButton(enabled=!busy,onClick={run {load(offset)}}){Text("Load more backups")}}}
    }
    if(picking)AlertDialog(onDismissRequest={picking=false},title={Text("Select a project")},text={
        LazyColumn(Modifier.heightIn(max=300.dp)){items(model.projects,key={it.id}){project->
            TextButton(onClick={picking=false;action=BackupAction("Back up source files?","Upload a private copy of “${project.title}”, including its media and fonts, to your Supabase account.","Upload"){
                model.backups.upload(owner,project);load(0);message="Media backup saved"
            }}){Text(project.title)}
        }}
    },confirmButton={TextButton(onClick={picking=false}){Text("Close")}})
    action?.let{selected->AlertDialog(onDismissRequest={action=null},title={Text(selected.title)},text={Text(selected.detail)},
        confirmButton={TextButton(onClick={action=null;run(selected.work)}){Text(selected.label)}},
        dismissButton={TextButton(onClick={action=null}){Text("Cancel")}})}
}
