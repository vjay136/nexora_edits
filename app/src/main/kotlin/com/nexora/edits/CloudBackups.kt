package com.nexora.edits

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal data class CloudBackup(val file:String,val title:String,val created:String,val size:Long)
internal data class BackupPage(val items:List<CloudBackup>,val next:Int?)
internal const val BUNDLE_LIMIT=50L*1024*1024

private val backupName=Regex("""([0-9a-f-]{36})_([A-Za-z0-9_-]{1,180})\.zip""")
internal fun newBackupName(title:String):String {
    val clean=title.take(32).trim().ifBlank{"Project"}
    val label=Base64.encodeToString(clean.toByteArray(),Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    return "${UUID.randomUUID()}_$label.zip"
}
internal fun backupTitle(name:String):String? {
    val match=backupName.matchEntire(name) ?: return null
    return runCatching {
        require(UUID.fromString(match.groupValues[1]).toString()==match.groupValues[1])
        Base64.decode(match.groupValues[2],Base64.URL_SAFE).decodeToString(throwOnInvalidSequence=true)
            .replace(Regex("""[\p{Cc}\p{Cf}]""")," ").ifBlank {"Project"}
    }.getOrNull()
}

internal class LimitedBundleOutput(out:OutputStream,private val maximum:Long=BUNDLE_LIMIT):FilterOutputStream(out) {
    private var size=0L
    private fun reserve(bytes:Int){ require(bytes>=0 && size+bytes<=maximum){"A cloud backup can contain up to 50 MiB compressed."};size+=bytes }
    override fun write(b:Int){reserve(1);out.write(b)}
    override fun write(b:ByteArray,off:Int,len:Int){reserve(len);out.write(b,off,len)}
}

internal class CloudBackups(private val context:Context,private val projects:CloudProjects,
    private val connection:(String)->HttpURLConnection={ path ->
        URL("${BuildConfig.SUPABASE_URL}/storage/v1/object/$path").openConnection() as HttpURLConnection
    }) {
    private suspend fun <T> request(owner:String,method:String,path:String,send:(suspend (HttpURLConnection)->Unit)?=null,
        read:suspend (InputStream)->T):T = withContext(Dispatchers.IO) {
        val token=projects.active(owner).access
        val conn=connection(path)
        try {
            conn.requestMethod=method;conn.instanceFollowRedirects=false;conn.connectTimeout=15_000;conn.readTimeout=120_000
            conn.setRequestProperty("apikey",BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            conn.setRequestProperty("Authorization","Bearer $token")
            send?.invoke(conn)
            check(conn.responseCode in 200..299) { when(conn.responseCode) {
                401,403 -> "Sign in again to access cloud backups."
                413 -> "This backup exceeds the storage size limit."
                404 -> "This backup is unavailable. Refresh the list."
                else -> "Backup request failed (HTTP ${conn.responseCode}). Check storage quota and connection."
            } }
            conn.inputStream.use {read(it)}
        }finally{conn.disconnect()}
    }
    private fun path(owner:String,file:String):String {
        require(UUID.fromString(owner).toString()==owner && backupTitle(file)!=null)
        return "project-assets/$owner/backups/$file"
    }
    suspend fun list(owner:String,offset:Int=0):BackupPage {
        require(offset>=0)
        return request(owner,"POST","list/project-assets",send={conn->
            conn.doOutput=true;conn.setRequestProperty("Content-Type","application/json")
            val body=JSONObject().put("prefix","$owner/backups").put("limit",21).put("offset",offset)
                .put("sortBy",JSONObject().put("column","created_at").put("order","desc"))
            conn.outputStream.use {it.write(body.toString().toByteArray())}
        }) { input->
            val rows=JSONArray(input.bufferedReader().readText())
            val items=(0 until minOf(rows.length(),20)).mapNotNull { i->
                val row=rows.getJSONObject(i);val name=row.getString("name")
                val title=backupTitle(name) ?: return@mapNotNull null
                CloudBackup(name,title,row.optString("created_at"),row.optJSONObject("metadata")?.optLong("size") ?: 0)
            }
            BackupPage(items,if(rows.length()>20)offset+20 else null)
        }
    }
    suspend fun upload(owner:String,project:Project)=withContext(Dispatchers.IO) {
        projects.active(owner)
        val temp=File.createTempFile("upload-backup-",".zip",context.cacheDir)
        try {
            temp.outputStream().use {ProjectBundle.write(context,project,LimitedBundleOutput(it))}
            request(owner,"POST",path(owner,newBackupName(project.title)),send={conn->
                conn.doOutput=true;conn.setRequestProperty("Content-Type","application/zip")
                conn.setFixedLengthStreamingMode(temp.length())
                temp.inputStream().use {src->conn.outputStream.use {out->copy(src,out,BUNDLE_LIMIT)}}
            }) {Unit}
        }finally{temp.delete()}
    }
    suspend fun restore(owner:String,item:CloudBackup):Project=withContext(Dispatchers.IO) {
        val temp=File.createTempFile("restore-backup-",".zip",context.cacheDir)
        try {
            request(owner,"GET","authenticated/"+path(owner,item.file)){src->temp.outputStream().use {copy(src,it,BUNDLE_LIMIT)}}
            projects.active(owner)
            temp.inputStream().use { ProjectBundle.restore(context,it) }
        }finally{temp.delete()}
    }
    suspend fun delete(owner:String,item:CloudBackup)=request(owner,"DELETE",path(owner,item.file)){Unit}
    private suspend fun copy(input:InputStream,out:OutputStream,limit:Long) {
        val bytes=ByteArray(65536);var total=0L
        while(true){
            currentCoroutineContext().ensureActive()
            val count=input.read(bytes);if(count<0)break
            total+=count;require(total<=limit){"Cloud backup exceeds its transfer limit."}
            out.write(bytes,0,count)
        }
    }
}
