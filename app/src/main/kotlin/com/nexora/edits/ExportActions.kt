package com.nexora.edits

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.io.IOException

internal suspend fun copyExport(context: Context, source: Uri, target: Uri): Long = withContext(Dispatchers.IO) {
    require(source != target) { "Choose a different destination file." }
    val resolver=context.contentResolver
    val expected=resolver.openAssetFileDescriptor(source,"r")?.use { it.length } ?: -1
    val bytes=requireNotNull(resolver.openInputStream(source)).use { input ->
        requireNotNull(resolver.openOutputStream(target,"wt")).use { out ->
            val buffer=ByteArray(64*1024)
            var written=0L
            while(true) {
                currentCoroutineContext().ensureActive()
                val count=input.read(buffer)
                if(count<0) break
                out.write(buffer,0,count)
                written+=count
            }
            written
        }
    }
    if(bytes==0L || expected>=0 && bytes!=expected) throw IOException("The copy was incomplete. Your gallery export is available.")
    bytes
}

internal fun shareExport(context:Context,uri:Uri,mime:String):Intent =
    Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).apply {
        clipData=ClipData.newUri(context.contentResolver,"Nexora export",uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

@Composable
internal fun ExportActions(uri:Uri,defaultMime:String,close:()->Unit,report:(String)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var copying by remember { mutableStateOf(false) }
    val mime=remember(uri) { context.contentResolver.getType(uri) ?: defaultMime }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)){ target ->
        if(target!=null) scope.launch {
            copying=true
            try {
                copyExport(context,uri,target)
                close()
                report("Copy saved")
            } catch(e:CancellationException){ throw e }
            catch(e:Exception){ report(e.message ?: "Could not save a copy") }
            finally { copying=false }
        }
    }
    AlertDialog(onDismissRequest={if(!copying)close()},title={Text("Export saved")},text={
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("Saved to the Nexora Edits gallery album.")
            OutlinedButton(enabled=!copying,onClick={
                val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                    if(it.moveToFirst()) it.getString(0) else null
                } ?: "Nexora export"
                picker.launch(name)
            },modifier=Modifier.fillMaxWidth()) { Text(if(copying) "Saving copy…" else "Save a copy to…") }
            OutlinedButton(enabled=!copying,onClick={
                runCatching {context.startActivity(Intent.createChooser(shareExport(context,uri,mime),"Share export"))}
                    .onFailure {report("No sharing app is available")}
            },modifier=Modifier.fillMaxWidth()) {Text("Share export")}
        }
    },confirmButton={TextButton(enabled=!copying,onClick={
        runCatching {context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))}
            .onFailure {report("No gallery app is available")}
        close()
    }) {Text("Open export")}},dismissButton={TextButton(enabled=!copying,onClick=close){Text("Done")}})
}
