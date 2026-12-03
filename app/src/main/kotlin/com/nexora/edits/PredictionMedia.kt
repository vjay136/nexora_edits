package com.nexora.edits

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal suspend fun Cloud.uploadFirstFrame(context: Context, uri: Uri): String {
    val token = activeSession().access
    val claims = JSONObject(Base64.decode(token.split('.')[1], Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP).decodeToString())
    val owner = UUID.fromString(claims.getString("sub"))
    val path = "$owner/${UUID.randomUUID()}.jpg"
    return withContext(Dispatchers.IO) {
        val bitmap = decodePhoto(context, uri, 1024)
        val upload = URL(BuildConfig.SUPABASE_URL + "/storage/v1/object/user-media/" + path).openConnection() as HttpURLConnection
        try {
            upload.requestMethod = "POST"
            upload.doOutput = true
            upload.instanceFollowRedirects = false
            upload.connectTimeout = 12000
            upload.readTimeout = 30000
            upload.setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            upload.setRequestProperty("Authorization", "Bearer $token")
            upload.setRequestProperty("Content-Type", "image/jpeg")
            upload.outputStream.use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it)) }
            check(upload.responseCode in 200..299) { "Unable to upload first frame" }
            path
        } finally {
            upload.disconnect()
            bitmap.recycle()
        }
    }
}

internal suspend fun downloadPrediction(location: String, directory: File): File = withContext(Dispatchers.IO) {
    val url = URL(location)
    require(url.protocol == "https" && url.port == -1 && url.userInfo == null &&
        (url.host == "replicate.delivery" || url.host.endsWith(".replicate.delivery"))) { "Invalid video output" }
    directory.mkdirs()
    val result = File.createTempFile("wan-", ".mp4", directory)
    val download = url.openConnection() as HttpURLConnection
    try {
        download.instanceFollowRedirects = false
        download.connectTimeout = 12000
        download.readTimeout = 60000
        check(download.responseCode == 200) { "Video has expired or could not be downloaded" }
        download.inputStream.use { source ->
            result.outputStream().use { destination ->
                val buffer = ByteArray(32768)
                var total = 0L
                while (true) {
                    val count = source.read(buffer)
                    if (count < 0) break
                    total += count
                    check(total <= 100 * 1024 * 1024) { "Video exceeds 100 MiB" }
                    destination.write(buffer, 0, count)
                }
            }
        }
        result
    } catch (e: Exception) {
        result.delete()
        throw e
    } finally { download.disconnect() }
}
