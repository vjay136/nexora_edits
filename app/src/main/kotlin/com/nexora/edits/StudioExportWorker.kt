package com.nexora.edits

import android.content.ContentValues
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.AtomicFile
import androidx.media3.transformer.*
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal const val EXPORT_QUEUE="studio-export-queue"

private fun queueFile(context: Context, id: UUID): File =
    File(File(context.filesDir,"export-queue").apply {mkdirs()}, "$id.json")

// Failed/cancelled drafts stay available for retry while their WorkInfo and snapshot are retained.
internal suspend fun pruneExportSnapshots(context: Context, jobs: List<WorkInfo>): Set<UUID> = withContext(Dispatchers.IO) {
    val records = jobs.associateBy { it.id }
    val retained = mutableSetOf<UUID>()
    val directory = File(context.filesDir,"export-queue")
    val deadline = System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000
    val files = directory.listFiles().orEmpty().filter { it.extension == "json" }.sortedByDescending { it.lastModified() }
    for (file in files) {
        val id = runCatching { UUID.fromString(file.nameWithoutExtension) }.getOrNull() ?: continue
        val state = records[id]?.state
        when {
            state == null && file.lastModified() >= deadline -> continue // enqueue can be in flight
            state != null && !state.isFinished -> continue
            (state == WorkInfo.State.FAILED || state == WorkInfo.State.CANCELLED) &&
                retained.size < 32 && file.lastModified() >= deadline -> retained.add(id)
            else -> AtomicFile(file).delete()
        }
    }
    retained
}

internal suspend fun enqueueDraft(context: Context,project:Project,exportId:UUID=UUID.randomUUID()): UUID=withContext(Dispatchers.IO) {
    val request=OneTimeWorkRequestBuilder<StudioExportWorker>().addTag(EXPORT_QUEUE).addTag("output=$exportId")
        .setInputData(workDataOf("output" to exportId.toString()))
        .addTag("title="+project.title.take(80)).setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build()).build()
    val file=AtomicFile(queueFile(context,request.id))
    val stream=file.startWrite()
    try {stream.write(Projects(context).document(project).toString().toByteArray());file.finishWrite(stream)}
    catch(e:Exception){file.failWrite(stream);throw e}
    try {WorkManager.getInstance(context).enqueue(request).result.get()}
    catch(e:Exception){file.delete();throw e}
    request.id
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class StudioExportWorker(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    companion object { private val render=Mutex() }

    private var lastPercent=-1
    private fun updatePercent(percent:Int){
        val bucket=percent.coerceIn(0,100)/5*5
        if(bucket>lastPercent){lastPercent=bucket;setProgressAsync(workDataOf("percent" to bucket))}
    }

    private fun exportNotification(title:String):ForegroundInfo {
        val channel="studio-render"
        val notifications=applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifications.createNotificationChannel(NotificationChannel(channel,"Media exports",NotificationManager.IMPORTANCE_LOW))
        val cancel=WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val notification=NotificationCompat.Builder(applicationContext,channel)
            .setSmallIcon(R.drawable.studio_export).setContentTitle("Exporting project").setContentText(title)
            .setOngoing(true).setOnlyAlertOnce(true).addAction(0,"Cancel",cancel).build()
        val type=if(Build.VERSION.SDK_INT>=35) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        return ForegroundInfo(id.hashCode() or 1,notification,type)
    }
    override suspend fun doWork():Result=withContext(Dispatchers.IO) {
        val snapshot=queueFile(applicationContext,id)
        val temp=File(applicationContext.cacheDir,"queue-$id.mp4")
        render.withLock {
            var uri:Uri?=null
            try {
                val doc=Projects(applicationContext).decodeLocal(JSONObject(AtomicFile(snapshot).readFully().decodeToString()))
                if(doc.clips.sumOf { it.lengthMs } >= 60_000L || doc.motion?.let { it.width.toLong()*it.height*it.duration >= 2_000_000_000L } == true) {
                    setForeground(exportNotification(doc.title))
                }
                val video=doc.motion==null && doc.photo==null
                val mime=if(video)"video/mp4" else if(doc.motion!=null)"image/gif" else "image/png"
                val extension=mime.substringAfter('/')
                val collection=if(video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val resolver=applicationContext.contentResolver
                val prefix=doc.title.replace(Regex("[^\\p{L}\\p{N} _-]"),"_").take(48)
                val outputId=inputData.getString("output")?.let(UUID::fromString) ?: id
                val name="$prefix-$outputId.$extension"
                val relative=(if(video)"Movies" else "Pictures")+"/Nexora Edits/"
                val storage=MediaStore.setIncludePending(collection)
                val existing=resolver.query(storage,arrayOf("_id","is_pending"),"_display_name=? AND relative_path=?",arrayOf(name,relative),null)?.use { rows->
                    if(rows.moveToFirst()) android.content.ContentUris.withAppendedId(collection,rows.getLong(0)) to rows.getInt(1) else null
                }
                if(existing?.second==0) return@withLock Result.success(workDataOf("uri" to existing.first.toString()))
                val destination=existing?.first ?: requireNotNull(resolver.insert(collection,ContentValues().apply {
                    put("_display_name",name);put("mime_type",mime);put("relative_path",relative);put("is_pending",1)
                }))
                uri=destination
                requireNotNull(resolver.openOutputStream(destination,"wt")).buffered().use {out->
                    updatePercent(0)
                    when {
                        doc.motion!=null -> writeProjectGif(applicationContext,doc.motion,15,true,out){updatePercent((it*95).toInt())}
                        doc.photo!=null -> {
                            val source=decodePhoto(applicationContext,doc.photo,4096,export=true,bytesPerPixelBudget=if(doc.adjustments.layers.any{it.mask.isNotEmpty() || it.clipToBelow})32 else 20)
                            setProgress(workDataOf("phase" to "Applying photo edits"))
                            val bitmap=try {renderPhoto(source,doc.adjustments,applicationContext)} finally {source.recycle()}
                            setProgress(workDataOf("phase" to "Writing PNG"))
                            try {check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out))}finally{bitmap.recycle()}
                        }
                        else -> {
                            temp.delete()
                            renderVideo(doc,temp)
                            temp.inputStream().use {it.copyTo(out)}
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
                check(resolver.update(destination,ContentValues().apply {put("is_pending",0)},null,null)==1)
                uri=null
                Result.success(workDataOf("uri" to destination.toString()))
            } catch(e:CancellationException) {
                throw e
            } catch(e:Exception) {
                Result.failure(workDataOf("error" to (e.message ?: "Export failed").take(250)))
            } finally {
                uri?.let { applicationContext.contentResolver.delete(it,null,null) }
                temp.delete()
            }
        }
    }

    private suspend fun renderVideo(project:Project,file:File)=withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine<Unit> {cont->
            val handler=android.os.Handler(android.os.Looper.getMainLooper())
            var poll:Runnable?=null
            val engine=timelineEncoder(applicationContext,project.clips,project.videoOutput).addListener(object: Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult){poll?.let(handler::removeCallbacks);if(cont.isActive)cont.resume(Unit)}
                override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException){poll?.let(handler::removeCallbacks);if(cont.isActive)cont.resumeWithException(exportException)}
            }).build()
            val holder=androidx.media3.transformer.ProgressHolder()
            poll=object:Runnable {
                override fun run(){
                    if(!cont.isActive)return
                    if(engine.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE)updatePercent(holder.progress*95/100)
                    handler.postDelayed(this,500)
                }
            }
            cont.invokeOnCancellation {handler.post {poll?.let(handler::removeCallbacks);engine.cancel()}}
            engine.start(videoComposition(project.clips,project.audioTracks,project.overlays,output=project.videoOutput),file.absolutePath)
            handler.post(requireNotNull(poll))
        }
    }
}
