package com.nexora.edits

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.nexora.editing.History
import com.nexora.editing.PhotoEdit
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class StudioModel(application: Application) : AndroidViewModel(application) {
    private val context = application
    private val storage = Projects(application)
    val cloud = Cloud(application)
    val backups = CloudBackups(application,cloud.projects)

    var projects by mutableStateOf(storage.list())
        private set
    var active by mutableStateOf<Project?>(null)
        private set
    private var history: History<Project>? = null
    val canUndo get() = history?.canUndo == true
    val canRedo get() = history?.canRedo == true

    fun open(project: Project) {
        history = storage.loadUndo(project)
        active = project
    }

    fun close() {
        active = null
        history = null
    }

    fun commit(project: Project) {
        check(active?.id == project.id)
        persist(project)
        val stack=requireNotNull(history)
        active = stack.commit(project)
        storage.saveUndo(stack)
    }

    fun undo() = changeHistory { it.undo() }
    fun redo() = changeHistory { it.redo() }

    private fun changeHistory(update: (History<Project>) -> Project) {
        val project = update(requireNotNull(history))
        active = project
        persist(project)
        storage.saveUndo(requireNotNull(history))
    }

    var importing by mutableStateOf(false)
        private set
    private var importJob: Job? = null

    fun openCapture(file:java.io.File, video:Boolean, report:(String)->Unit)=prepareImport(report) {
        val uri=Uri.fromFile(file)
        val project=withContext(Dispatchers.IO) {
            if(video)Project(title="Camera recording",clips=listOf(readClip(context,uri)))
            else { decodePhoto(context,uri,128).recycle();Project(title="Camera photo",photo=uri) }
        }
        persist(project)
        open(project)
    }

    fun cancelImport() { importJob?.cancel() }

    private fun prepareImport(report: (String) -> Unit, action: suspend () -> Unit) {
        if (importing) return
        importing = true
        importJob = viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { report(e.message ?: "Unable to open this media") }
            finally { importing = false }
        }
    }

    fun importPhoto(uri: Uri, initial: PhotoEdit = PhotoEdit(), report: (String) -> Unit) = prepareImport(report) {
        val project = withContext(Dispatchers.IO) {
            retain(uri)
            decodePhoto(context, uri, 128).recycle()
            Project(title = title(uri), photo = uri, adjustments = initial)
        }
        persist(project)
        open(project)
    }

    suspend fun generatePhoto(prompt: String, steps: Int, confirmPaid: Boolean, aspect:Float=0f) {
        val file = cloud.generateImage(prompt, steps, java.io.File(context.filesDir, "generated"), confirmPaid)
        try {
            val uri = Uri.fromFile(file)
            withContext(Dispatchers.IO) { decodePhoto(context, uri, 128).recycle() }
            val project = Project(title = prompt.trim().take(60), photo = uri, adjustments=PhotoEdit(aspectRatio=aspect))
            persist(project)
            open(project)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    suspend fun importGeneratedVideo(output: String, prompt: String) {
        val file = downloadPrediction(output, java.io.File(context.filesDir, "generated"))
        try {
            val clip = withContext(Dispatchers.IO) { readClip(context, Uri.fromFile(file)) }
            val project = Project(title = prompt.take(60), clips = listOf(clip))
            persist(project)
            open(project)
        } catch (e: Exception) {
            file.delete()
            throw e
        }
    }

    fun addVideos(uris: List<Uri>, aspect:com.nexora.editing.FrameAspect=com.nexora.editing.FrameAspect.SOURCE,
        output:VideoOutput=VideoOutput(), report: (String) -> Unit) = prepareImport(report) {
        val targetId = active?.id
        require(uris.size + (active?.clips?.size ?: 0) <= 30) { "A project can contain up to 30 clips" }
        val (title, clips) = withContext(Dispatchers.IO) {
            title(uris.first()) to uris.map { uri -> retain(uri); readClip(context, uri) }
        }
        check(targetId == active?.id) { "The open project changed during import" }
        val project = active
        if (project != null) commit(project.copy(clips = project.clips + clips))
        else {
            val new = Project(title = title, videoOutput=output, clips=clips.map { clip ->
                clip.copy(style=clip.style.copy(frame=clip.style.frame.copy(aspect=aspect)))
            })
            persist(new)
            open(new)
        }
    }

    suspend fun sync(project: Project, status: CloudIndex, replaceObserved: Boolean = false) =
        cloud.projects.save(project, storage.document(project), status, replaceObserved)

    suspend fun restoreBackup(owner:String,item:CloudBackup) {
        val restored=backups.restore(owner,item)
        persist(restored)
    }

    internal fun projectDocument(project:Project) = storage.document(project)

    suspend fun restoreCloud(head: CloudHead, revision: Long?, status: CloudIndex) {
        val download = cloud.projects.download(head, revision, status)
        val restored = storage.fromCloud(download, head.id, projects)
        val stamp = cloud.projects.selectRevision(head, revision, status)
        persist(restored)
        cloud.projects.accept(head.id, stamp, status.owner)
    }

    fun exportBundle(project:Project,destination:Uri,report:(String)->Unit)=prepareImport(report){
        withContext(Dispatchers.IO) {
            requireNotNull(context.contentResolver.openOutputStream(destination,"wt")).use {ProjectBundle.write(context,project,it)}
        }
        report("Project bundle saved")
    }

    fun restoreBundle(source:Uri,report:(String)->Unit)=prepareImport(report){
        val project=withContext(Dispatchers.IO){
            requireNotNull(context.contentResolver.openInputStream(source)).use {ProjectBundle.restore(context,it)}
        }
        persist(project)
        open(project)
    }

    fun relinkClip(id:String,index:Int,expectedSource:String,uri:Uri,report:(String)->Unit)=prepareImport(report) {
        val replacement=withContext(Dispatchers.IO){retain(uri);readClip(context,uri)}
        val current=projects.firstOrNull {it.id==id} ?: error("Project is unavailable")
        val original=current.clips.getOrNull(index)
        require(original!=null && original.source==expectedSource){"The selected clip changed. Select it again."}
        val relinked=original.relinkSource(replacement)
        open(current)
        commit(current.copy(clips=current.clips.toMutableList().apply {set(index,relinked)}))
        report("Clip source updated")
    }

    fun relinkPhoto(project:Project,uri:Uri,report:(String)->Unit)=prepareImport(report) {
        withContext(Dispatchers.IO){retain(uri);decodePhoto(context,uri,128).recycle()}
        val current=projects.firstOrNull {it.id==project.id && it.photo!=null} ?: error("Project is unavailable")
        open(current)
        commit(current.copy(photo=uri))
    }

    fun createMotion(name:String,scene:com.nexora.editing.MotionScene) {
        val project=Project(title=name,motion=scene)
        persist(project)
        open(project)
    }

    fun newAnimation() {
        val layer = com.nexora.editing.MotionLayer(java.util.UUID.randomUUID().toString(), "Text", "Nexora",
            keys=listOf(com.nexora.editing.MotionKey(0,com.nexora.editing.Pose(x=.3f),com.nexora.editing.Easing.Smooth),
                com.nexora.editing.MotionKey(2000,com.nexora.editing.Pose(x=.7f))))
        val project = Project(title="Untitled animation",motion=com.nexora.editing.MotionScene(layers=listOf(layer)))
        persist(project)
        open(project)
    }

    fun newDesign(width: Int,height: Int,color: Int,report: (String)->Unit) = prepareImport(report) {
        require(width in 64..4096 && height in 64..4096 && width.toLong()*height<=8_000_000)
        val source = withContext(Dispatchers.IO) {
            val dir = java.io.File(context.filesDir,"canvases").apply { mkdirs() }
            val file = java.io.File.createTempFile("design-", ".png",dir)
            try {
                val bitmap = android.graphics.Bitmap.createBitmap(width,height,android.graphics.Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(color)
                    file.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)) }
                } finally { bitmap.recycle() }
            } catch(e: Throwable) { file.delete(); throw e }
            file
        }
        val project = Project(title="Untitled design", photo=Uri.fromFile(source))
        persist(project)
        open(project)
    }

    fun duplicate(project: Project) {
        val copy=project.copy(id=java.util.UUID.randomUUID().toString(),title=project.title.take(70)+" copy")
        persist(copy)
        open(copy)
    }

    fun revisions(project: Project) = storage.previous(project.id)
    fun restore(project: Project) {
        val head=projects.first { it.id==project.id }
        open(head)
        commit(project)
    }

    fun delete(project: Project) {
        storage.delete(project)
        projects = storage.list()
    }

    private fun persist(project: Project) {
        storage.save(project)
        projects = listOf(project) + projects.filter { it.id != project.id }
    }

    private fun retain(uri: Uri) {
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun title(uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { rows ->
            if (rows.moveToFirst()) rows.getString(0)?.substringBeforeLast('.')?.take(80) else null
        }?.ifBlank { null } ?: "Untitled"
}
