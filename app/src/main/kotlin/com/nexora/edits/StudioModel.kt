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

    var projects by mutableStateOf(storage.list())
        private set
    var active by mutableStateOf<Project?>(null)
        private set
    private var history: History<Project>? = null
    val canUndo get() = history?.canUndo == true
    val canRedo get() = history?.canRedo == true

    fun open(project: Project) {
        history = History(project)
        active = project
    }

    fun close() {
        active = null
        history = null
    }

    fun commit(project: Project) {
        check(active?.id == project.id)
        persist(project)
        active = requireNotNull(history).commit(project)
    }

    fun undo() = changeHistory { it.undo() }
    fun redo() = changeHistory { it.redo() }

    private fun changeHistory(update: (History<Project>) -> Project) {
        val project = update(requireNotNull(history))
        active = project
        persist(project)
    }

    var importing by mutableStateOf(false)
        private set
    private var importJob: Job? = null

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

    suspend fun generatePhoto(prompt: String, steps: Int, confirmPaid: Boolean) {
        val file = cloud.generateImage(prompt, steps, java.io.File(context.filesDir, "generated"), confirmPaid)
        try {
            val uri = Uri.fromFile(file)
            withContext(Dispatchers.IO) { decodePhoto(context, uri, 128).recycle() }
            val project = Project(title = prompt.trim().take(60), photo = uri)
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

    fun addVideos(uris: List<Uri>, report: (String) -> Unit) = prepareImport(report) {
        val targetId = active?.id
        require(uris.size + (active?.clips?.size ?: 0) <= 30) { "A project can contain up to 30 clips" }
        val (title, clips) = withContext(Dispatchers.IO) {
            title(uris.first()) to uris.map { uri -> retain(uri); readClip(context, uri) }
        }
        check(targetId == active?.id) { "The open project changed during import" }
        val project = active
        if (project != null) commit(project.copy(clips = project.clips + clips))
        else {
            val new = Project(title = title, clips = clips)
            persist(new)
            open(new)
        }
    }

    suspend fun sync(project: Project) = cloud.syncProject(project, storage.document(project))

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

