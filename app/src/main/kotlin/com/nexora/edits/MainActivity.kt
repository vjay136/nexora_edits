package com.nexora.edits

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.SystemBarStyle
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

private val Night = Color(0xFF101113)
private val Panel = Color(0xFF1E2024)
private val Accent = Color(0xFFD5B7FF)
private val Soft = Color(0xFFC9BDD5)
private val Line = Color(0xFF44454D)
private val Mint = Color(0xFFA3E6D4)
internal val StudioColors = darkColorScheme(primary = Accent, onPrimary = Color(0xFF26143B),
    secondary = Mint, background = Night, surface = Panel, onSurface = Color(0xFFF4EEF9),
    onSurfaceVariant = Soft, outline = Line, surfaceVariant = Color(0xFF282132))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.BLACK))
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
    var draftFilter by rememberSaveable {mutableStateOf("All")}
    var search by rememberSaveable {mutableStateOf("")}
    var newDesign by rememberSaveable { mutableStateOf(false) }
    var details by remember {mutableStateOf<Project?>(null)}
    var relinkId by rememberSaveable {mutableStateOf("")}
    var revisionProject by remember { mutableStateOf<Project?>(null) }
    val active = model.active

    var bundleId by rememberSaveable {mutableStateOf("")}
    val saveBundle=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){uri->
        if(uri!=null)model.projects.firstOrNull {it.id==bundleId}?.let { model.exportBundle(it,uri){message=it} }
        bundleId=""
    }
    val loadBundle=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)model.restoreBundle(uri){message=it}
    }
    val relink=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)model.projects.firstOrNull {it.id==relinkId}?.let {p->model.relinkPhoto(p,uri){message=it}}
        relinkId=""
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) model.importPhoto(uri) { message = it }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) model.addVideos(uris) { message = it }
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
                        Text("NEXORA EDITS PRO", Modifier.padding(start = 12.dp), fontFamily = FontFamily.Monospace,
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
                        val slot = Modifier.weight(1f)
                        val inset = PaddingValues(horizontal = 2.dp, vertical = 8.dp)
                        if (item == page) FilledTonalButton(onClick = { page = item }, modifier = slot, contentPadding = inset) { Text(item, maxLines = 1) }
                        else TextButton(onClick = { page = item }, modifier = slot, contentPadding = inset) { Text(item, maxLines = 1) }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
            .then(if (active != null) Modifier.navigationBarsPadding() else Modifier), contentAlignment = Alignment.TopCenter) {
            val width = if (active == null) Modifier.widthIn(max = 760.dp).fillMaxWidth() else Modifier.fillMaxWidth()
            when {
                active?.motion != null -> key(active.id) {
                    MotionStudio(active,model::commit,model.canUndo,model.canRedo,model::undo,model::redo,
                        { exported=it to "image/gif" },{ message=it })
                }
                active?.photo != null -> key(active.id) {
                    PhotoStudio(active, model.canUndo, model.canRedo, model.cloud, width, model::commit,
                        model::undo, model::redo, { exported = it to "image/*" }, { message = it })
                }
                active != null -> key(active.id) {
                    VideoStudio(active, model.canUndo, model.canRedo, width, model::commit, model::undo, model::redo,
                        { videoPicker.launch(timelineMediaTypes) }, { exported = it to "video/mp4" }, { message = it })
                }
                page == "Assets" || page == "Exports" -> key(page) {LibraryScreen(model,width,page){message=it}}
                page == "Settings" -> StudioSettings(width)
                page == "Queue" -> ExportQueue(model,width){message=it}
                page == "Library" -> LibraryScreen(model, width) { message = it }
                page == "Sync" -> SyncScreen(model, width) { page = "Account" }
                page == "Account" -> AccountScreen(model.cloud, width) { message = it }
                page == "AI" -> AiStudio(model, width, { photoPicker.launch(arrayOf("image/*")) }, { page = "Account" }, { message = it })
                else -> LazyColumn(width.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (page == "Studio") {
                        item { Heading("Create a project") }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                NewProjectTile(false, Modifier.weight(1f)) { videoPicker.launch(timelineMediaTypes) }
                                NewProjectTile(true, Modifier.weight(1f)) { photoPicker.launch(arrayOf("image/*")) }
                            }
                        }
                    }
                    if (page=="Studio") item {
                        EditorActions {
                            FilledTonalButton({newDesign=true}) {Text("New Design")}
                            FilledTonalButton({model.newAnimation()}) {Text("New Animation")}
                        }
                    }
                    item {
                        EditorActions {
                            OutlinedButton(onClick = { page = "Library" }) { Text("Media library") }
                            OutlinedButton(onClick = { page = "Sync" }) { Text("Cloud sync") }
                            OutlinedButton({page="Queue"}) {Text("Export queue")}
                            OutlinedButton({page="Assets"}) {Text("Assets")}
                            OutlinedButton({page="Exports"}) {Text("Export history")}
                            OutlinedButton({loadBundle.launch(arrayOf("application/zip","application/octet-stream"))}){Text("Restore bundle")}
                            OutlinedButton({page="Settings"}) {Text("Settings")}
                        }
                    }
                    item {
                        Heading(if (page == "Studio") "Recent projects" else "Projects",
                            if (model.projects.isEmpty()) "Import a photo or video to start your first project." else null)
                    }
                    if(page=="Projects")item {
                        OutlinedTextField(search,{search=it},label={Text("Find a project")},singleLine=true)
                        EditorActions {listOf("All","Photo","Video","Motion").forEach {f->FilterChip(f==draftFilter,{draftFilter=f},{Text(f)})}}
                    }
                    items(if (page == "Studio") model.projects.take(5) else model.projects.filter {
                        it.title.contains(search,true) && when(draftFilter){"Photo"->it.photo!=null;"Motion"->it.motion!=null;"Video"->it.motion==null && it.photo==null;else->true}
                    }, key = { it.id }) { project ->
                        Surface(color = Panel, shape = MaterialTheme.shapes.medium, border = BorderStroke(1.dp, Line)) {
                            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                DraftThumbnail(project)
                                TextButton(onClick = { model.open(project) }, modifier = Modifier.weight(1f)) {
                                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(project.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(if(project.motion!=null) "Motion · ${project.motion.layers.size} layers" else if (project.photo != null) "Photo" else "Video · ${project.clips.size} clips",
                                            color = Soft, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                var menu by remember { mutableStateOf(false) }
                                Box {
                                    TextButton({menu=true}){Text("More")}
                                    DropdownMenu(menu,{menu=false}){
                                        DropdownMenuItem({Text("Back up with source media")},{menu=false;bundleId=project.id;saveBundle.launch(project.title.take(60)+".nexora.zip")})
                                        DropdownMenuItem({Text("Media details")},{menu=false;details=project})
                                        if(project.photo!=null)DropdownMenuItem({Text("Relink photo")},{menu=false;relinkId=project.id;relink.launch(arrayOf("image/*"))})
                                        DropdownMenuItem({Text("Version history")},{menu=false;revisionProject=project})
                                        DropdownMenuItem({Text("Duplicate project")},{menu=false;model.duplicate(project)})
                                        DropdownMenuItem({Text("Delete project")},{menu=false;delete=project})
                                    }
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(14.dp)) }
                }
            }
        }
    }
    details?.let {MediaDetails(it){details=null}}
    if(newDesign) DesignDialog({newDesign=false}) { w,h,c -> newDesign=false;model.newDesign(w,h,c){message=it} }
    revisionProject?.let { project ->
        val versions=remember(project) { model.revisions(project) }
        AlertDialog(onDismissRequest={revisionProject=null},title={Text("Version history")},text={
            LazyColumn {
                if(versions.isEmpty()) item {Text("Earlier versions appear after you edit this project.")}
                items(versions) { (time,version) ->
                    TextButton({revisionProject=null;model.restore(version)}) {
                        Text("Restore "+java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time))+" · "+version.title)
                    }
                }
            }
        },confirmButton={TextButton({revisionProject=null}){Text("Close")}})
    }
    if (model.importing) AlertDialog(onDismissRequest = model::cancelImport,
        title = { Text("Processing project media") }, text = { LinearProgressIndicator(Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = model::cancelImport) { Text("Cancel") } })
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



@Composable
private fun DesignDialog(close:()->Unit,create:(Int,Int,Int)->Unit) {
    var size by remember { mutableStateOf(1080 to 1080) }
    var color by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    AlertDialog(onDismissRequest=close,title={Text("New design")},text={
        Column {
            Text("Canvas dimensions")
            listOf("Square" to (1080 to 1080),"Story" to (1080 to 1920),"Landscape" to (1920 to 1080)).forEach { (label,wh)->
                FilterChip(size==wh,{size=wh},{Text("$label · ${wh.first} × ${wh.second}")})
            }
            Text("Background")
            EditorActions {listOf("White" to -1,"Black" to android.graphics.Color.BLACK,"Cream" to 0xffffead0.toInt()).forEach { (name,c)->
                FilterChip(color==c,{color=c},{Text(name)})
            }}
        }
    },confirmButton={Button({create(size.first,size.second,color)}){Text("Create design")}},dismissButton={TextButton(close){Text("Cancel")}})
}
