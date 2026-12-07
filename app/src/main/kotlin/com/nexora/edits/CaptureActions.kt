package com.nexora.edits

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.File

@Composable
internal fun CaptureActions(model:StudioModel, report:(String)->Unit) {
    val context=LocalContext.current
    var filename by rememberSaveable {mutableStateOf("")}
    val root=remember { File(context.filesDir,"captures").apply{mkdirs()} }
    fun complete(ok:Boolean,video:Boolean) {
        if(filename.isEmpty())return
        val file=File(root,filename)
        filename=""
        if(ok && file.length()>0)model.openCapture(file,video,report) else file.delete()
    }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){complete(it,false)}
    val video=rememberLauncherForActivityResult(ActivityResultContracts.CaptureVideo()){complete(it,true)}
    fun launch(record:Boolean) {
        try {
            val file=File.createTempFile("capture-",if(record)".mp4" else ".jpg",root)
            filename=file.name
            val uri=FileProvider.getUriForFile(context,context.packageName+".captures",file)
            if(record)video.launch(uri) else camera.launch(uri)
        } catch(e:Exception){
            if(filename.isNotBlank())File(root,filename).delete()
            filename="";report("A camera app is unavailable on this device.")
        }
    }
    EditorActions {
        OutlinedButton({launch(false)},enabled=filename.isEmpty()){Text("Take photo")}
        OutlinedButton({launch(true)},enabled=filename.isEmpty()){Text("Record video")}
    }
}
