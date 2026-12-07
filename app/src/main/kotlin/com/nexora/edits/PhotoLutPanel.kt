package com.nexora.edits

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.nexora.editing.PhotoEdit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PhotoLutPanel(edit: PhotoEdit, preview: (PhotoEdit)->Unit, save: (PhotoEdit)->Unit, report: (String)->Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(edit)
    val commit by rememberUpdatedState(save)
    var importing by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importing = true
            scope.launch {
                try {
                    val (id,name) = withContext(Dispatchers.IO) { PhotoLut.importFile(context,uri) }
                    commit(current.copy(lutId=id,lutName=name,lutStrength=1f))
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { report(e.message ?: "Unable to read the 3D LUT") }
                finally { importing=false }
            }
        }
    }
    Text(edit.lutName.ifBlank { "3D color LUT" },style=MaterialTheme.typography.titleMedium)
    EditorActions {
        Button(enabled=!importing,onClick={picker.launch(arrayOf("*/*"))}) {
            Text(if(importing) "Importing…" else if(edit.lutId.isEmpty()) "Import .cube LUT" else "Replace .cube LUT")
        }
        if(edit.lutId.isNotBlank()) TextButton(onClick={save(edit.copy(lutId="",lutName="",lutStrength=1f))}) { Text("Remove LUT") }
    }
    if(edit.lutId.isNotBlank()) PreciseSlider("LUT strength (%)",edit.lutStrength*100,0f..100f,1f,100f,
        {preview(edit.copy(lutStrength=it/100f))},{save(edit.copy(lutStrength=it/100f))})
}
