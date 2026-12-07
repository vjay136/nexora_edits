package com.nexora.edits

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nexora.editing.PhotoEdit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val presets = linkedMapOf(
    "Silver print" to PhotoEdit(contrast = 1.25f, saturation = 0f),
    "Soft daylight" to PhotoEdit(brightness = .08f, contrast = .88f, saturation = .82f),
    "Night poster" to PhotoEdit(brightness = -.06f, contrast = 1.32f, saturation = 1.35f),
)
private data class ExportRecord(val uri: Uri, val name: String, val mime: String, val size: Long, val date: Long)
private fun exports(context: Context): List<ExportRecord> {
    return listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaStore.Video.Media.EXTERNAL_CONTENT_URI).flatMap { collection ->
        val columns = arrayOf("_id","_display_name","mime_type","_size","date_added")
        context.contentResolver.query(collection, columns, "relative_path IN (?,?)",
            arrayOf("Pictures/Nexora Edits/","Movies/Nexora Edits/"),"date_added DESC")?.use { rows ->
            buildList {
                while (rows.moveToNext()) add(ExportRecord(ContentUris.withAppendedId(collection,rows.getLong(0)),
                    rows.getString(1),rows.getString(2),rows.getLong(3),rows.getLong(4)))
            }
        }.orEmpty()
    }.sortedByDescending { it.date }
}

@Composable
internal fun LibraryScreen(model: StudioModel, modifier: Modifier, initialTab:String="Templates", report: (String) -> Unit) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(initialTab) }
    var preset by rememberSaveable { mutableStateOf("") }
    var records by remember { mutableStateOf(emptyList<ExportRecord>()) }
    var loading by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importPhoto(uri, presets.getValue(preset), report)
    }
    LaunchedEffect(tab) {
        if (tab == "Exports") {
            loading = true
            runCatching { withContext(Dispatchers.IO) { exports(context) } }
                .onSuccess { records = it }.onFailure { report(it.message ?: "Could not read exports") }
            loading = false
        }
    }
    LazyColumn(modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { WorkspaceHeading("Media library",R.drawable.studio_layers) }
        item { EditorActions {
            listOf("Templates","Assets","Imports","Exports").forEach { name ->
                FilterChip(selected = tab == name, onClick = { tab = name }, label = { Text(name) })
            }
        } }
        when(tab) {
            "Assets" -> {item {CaptureActions(model,report)};item {AssetCatalog(model,report)}}
            "Templates" -> items(presets.keys.toList()) { name ->
                ListItem(leadingContent = { Icon(androidx.compose.ui.res.painterResource(R.drawable.studio_photo),null,tint=MaterialTheme.colorScheme.primary) }, headlineContent = { Text(name) }, supportingContent = { Text("Photo color preset") },
                    trailingContent = { TextButton(onClick = { preset = name; picker.launch(arrayOf("image/*")) }) { Text("Use template") } })
            }
            "Imports" -> {
                if (model.projects.isEmpty()) item { Text("Import media from the Studio to see it here.") }
                items(model.projects) { project ->
                    val sources = listOfNotNull(project.photo?.toString()) + project.clips.map { it.source }
                    ListItem(leadingContent = { DraftThumbnail(project) }, headlineContent = { Text(project.title) }, supportingContent = { Text("${sources.distinct().size} source files") },
                        trailingContent = { TextButton(onClick = { model.open(project) }) { Text("Open") } })
                }
            }
            else -> {
                item { Text(if (loading) "Reading gallery…" else "${records.size} exports · ${"%.1f".format(records.sumOf { it.size } / 1048576.0)} MB") }
                items(records) { record ->
                    ListItem(leadingContent = { Icon(androidx.compose.ui.res.painterResource(if(record.mime.startsWith("video")) R.drawable.studio_video else R.drawable.studio_photo),null,tint=MaterialTheme.colorScheme.secondary) }, headlineContent = { Text(record.name) }, supportingContent = { Text(record.mime) },
                        trailingContent = { TextButton(onClick = {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(record.uri,record.mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }.onFailure { report("No viewer is available") }
                        }) { Text("View") } })
                }
            }
        }
    }
}

