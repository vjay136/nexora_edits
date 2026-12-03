package com.nexora.edits

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

private val Night = Color(0xFF100E15)
private val Panel = Color(0xFF1D1926)
private val Accent = Color(0xFFD5B7FF)
private val Soft = Color(0xFFC9BDD5)
private val Line = Color(0xFF40364B)
private val Mint = Color(0xFFA3E6D4)
internal val StudioColors = darkColorScheme(primary = Accent, onPrimary = Color(0xFF26143B),
    secondary = Mint, background = Night, surface = Panel, onSurface = Color(0xFFF4EEF9),
    onSurfaceVariant = Soft, outline = Line, surfaceVariant = Color(0xFF282132))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = StudioColors) { NexoraStudio(viewModel()) } }
    }
}

@Composable
private fun NexoraStudio(model: StudioModel) {
    val context = LocalContext.current
    val snack = remember { SnackbarHostState() }
    var page by rememberSaveable { mutableStateOf("Studio") }
    var message by remember { mutableStateOf<String?>(null) }
    var exported by remember { mutableStateOf<Pair<Uri, String>?>(null) }
    var delete by remember { mutableStateOf<Project?>(null) }
    var rename by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    val active = model.active

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { model.createPhoto(uri) }.onFailure { message = it.message ?: "Unable to import image" }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) runCatching { model.addVideos(uris) }.onFailure { message = it.message ?: "Unable to import videos" }
    }
    LaunchedEffect(message) {
        message?.let { text -> snack.showSnackbar(text); if (message == text) message = null }
    }
    BackHandler(active != null || page != "Studio") {
        if (active != null) model.close() else page = "Studio"
    }

    Scaffold(
        containerColor = Night,
        snackbarHost = { SnackbarHost(snack) },
        topBar = {
            Surface(color = Night) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    if (active != null) {
                        TextButton(onClick = { model.close() }) { Text("Back") }
                        Text(active.title, Modifier.weight(1f).padding(horizontal = 6.dp),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                        TextButton(onClick = { title = active.title; rename = true }) { Text("Rename") }
                    } else {
                        Text("N", Modifier.background(Accent, MaterialTheme.shapes.small).padding(horizontal = 10.dp, vertical = 5.dp),
                            color = Night, fontWeight = FontWeight.Black, fontSize = 23.sp)
                        Text("NEXORA EDITS", Modifier.padding(start = 12.dp), fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    }
                }
            }
        },
        bottomBar = {
            if (active == null) Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("Studio", "Projects", "AI", "Account").forEach { item ->
                        if (item == page) FilledTonalButton(onClick = { page = item }) { Text(item) }
                        else TextButton(onClick = { page = item }) { Text(item) }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val width = Modifier.widthIn(max = 760.dp).fillMaxWidth()
            when {
                active?.photo != null -> key(active.id) {
                    PhotoStudio(active, model.canUndo, model.canRedo, model.cloud, width, model::commit,
                        model::undo, model::redo, { exported = it to "image/*" }, { message = it })
                }
                active != null -> key(active.id) {
                    VideoStudio(active, model.canUndo, model.canRedo, width, model::commit, model::undo, model::redo,
                        { videoPicker.launch(arrayOf("video/*")) }, { exported = it to "video/mp4" }, { message = it })
                }
                page == "Account" -> AccountScreen(model.cloud, width) { message = it }
                page == "AI" -> LazyColumn(width.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    item {
                        Heading("AI Studio", "Describe an edit and preview the proposed changes in the photo editor.")
                    }
                    item {
                        Surface(color = Panel, shape = MaterialTheme.shapes.large) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                Text("Photo edit assistant", style = MaterialTheme.typography.titleLarge)
                                Text("Adjust brightness, contrast, and color. Rotate an image or add a caption.")
                                Button(onClick = { photoPicker.launch(arrayOf("image/*")) }) { Text("Open a photo") }
                                TextButton(onClick = { page = "Account" }) { Text("Account and provider status") }
                            }
                        }
                    }
                }
                else -> LazyColumn(width.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (page == "Studio") {
                        item {
                            Column(Modifier.fillMaxWidth().background(
                                Brush.linearGradient(listOf(Color(0xFF38274D), Color(0xFF1D1828), Color(0xFF102A2B))),
                                MaterialTheme.shapes.large).padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("CREATIVE STUDIO", color = Mint, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
                                Text("One Studio.\nInfinite Creativity.", style = MaterialTheme.typography.displaySmall,
                                    fontWeight = FontWeight.ExtraBold, lineHeight = 42.sp)
                                Text("Edit photos and assemble videos from your own media.", color = Soft)
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { photoPicker.launch(arrayOf("image/*")) }, modifier = Modifier.weight(1f)) {
                                    Text("New Photo")
                                }
                                OutlinedButton(onClick = { videoPicker.launch(arrayOf("video/*")) }, modifier = Modifier.weight(1f)) {
                                    Text("New Video")
                                }
                            }
                        }
                    }
                    item {
                        Heading(if (page == "Studio") "Recent projects" else "Projects",
                            if (model.projects.isEmpty()) "Import a photo or video to start your first project." else null)
                    }
                    items(if (page == "Studio") model.projects.take(5) else model.projects, key = { it.id }) { project ->
                        Surface(color = Panel, shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, Line)) {
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = { model.open(project) }, modifier = Modifier.weight(1f)) {
                                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(project.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if (project.photo != null) "Photo" else "Video · ${project.clips.size} clips",
                                            color = Soft, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                TextButton(onClick = { delete = project }) { Text("Delete") }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(14.dp)) }
                }
            }
        }
    }
    if (rename && active != null) AlertDialog(
        onDismissRequest = { rename = false },
        title = { Text("Rename project") },
        text = { OutlinedTextField(title, { title = it.take(80) }, singleLine = true, label = { Text("Project name") }) },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = {
            runCatching { model.commit(active.copy(title = title.trim())) }.onFailure { message = it.message }
            rename = false
        }) { Text("Save") } },
        dismissButton = { TextButton(onClick = { rename = false }) { Text("Cancel") } },
    )
    delete?.let { project ->
        AlertDialog(onDismissRequest = { delete = null }, title = { Text("Delete project?") },
            text = { Text("Delete the saved editing project “${project.title}”?") },
            confirmButton = { TextButton(onClick = {
                runCatching { model.delete(project) }.onFailure { message = it.message }
                delete = null
            }) { Text("Delete project") } },
            dismissButton = { TextButton(onClick = { delete = null }) { Text("Cancel") } })
    }
    exported?.let { (uri, mime) ->
        AlertDialog(onDismissRequest = { exported = null }, title = { Text("Export saved") },
            text = { Text("Find your export in the Nexora Edits gallery album.") },
            confirmButton = { TextButton(onClick = {
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                } catch (_: ActivityNotFoundException) {
                    message = "No gallery app is available"
                }
                exported = null
            }) { Text("Open export") } },
            dismissButton = { TextButton(onClick = { exported = null }) { Text("Done") } })
    }
}

@Composable
internal fun Heading(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 12.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        subtitle?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
