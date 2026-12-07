package com.nexora.edits

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.nexora.editing.PhotoCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class Session(val access: String, val refresh: String, val email: String, val expiresAt: Long)

internal class Cloud(context: Context) {
    private val vault = SessionVault(context)
    private val mutex = Mutex()
    var session: Session? = vault.load()
        private set

    suspend fun signup(email: String, password: String) {
        call("/auth/v1/signup", credentials(email, password))
    }

    suspend fun signIn(email: String, password: String): Session =
        remember(call("/auth/v1/token?grant_type=password", credentials(email, password)))

    suspend fun resend(email: String) {
        call("/auth/v1/resend", JSONObject().put("email", email).put("type", "signup"))
    }

    suspend fun recovery(email: String) {
        call("/auth/v1/recover", JSONObject().put("email", email))
    }

    suspend fun verify(email: String, token: String, recovery: Boolean): Session =
        remember(call("/auth/v1/verify", JSONObject().put("email", email).put("token", token)
            .put("type", if (recovery) "recovery" else "email")))

    suspend fun updatePassword(password: String) {
        val active = activeSession()
        call("/auth/v1/user", JSONObject().put("password", password), active.access, "PUT")
    }

    suspend fun requestEmailChange(email: String) {
        call("/auth/v1/user", JSONObject().put("email", email), activeSession().access, "PUT")
    }

    suspend fun deleteAccount(password: String) {
        call("/functions/v1/delete-account", JSONObject().put("password", password), activeSession().access)
        session = null
        vault.clear()
    }

    suspend fun signOut() {
        try {
            session?.let { call("/auth/v1/logout?scope=local", JSONObject(), it.access) }
        } finally {
            session = null
            vault.clear()
        }
    }

    suspend fun supportList(offset:Int)=call("/rest/v1/rpc/studio_support_list",
        JSONObject().put("as_operator",false).put("page_offset",offset),activeSession().access).getJSONArray("tickets")

    suspend fun supportSubmit(id:String,subject:String,message:String)=call("/rest/v1/rpc/studio_support_submit",
        JSONObject().put("request_id",id).put("subject",subject).put("message",message),activeSession().access)

    suspend fun transcribe(audio:ByteArray):org.json.JSONArray {
        val token=activeSession().access
        val body=JSONObject().put("audio",Base64.encodeToString(audio,Base64.NO_WRAP))
        return call("/functions/v1/ai-plan/transcribe",body,token).getJSONArray("cues")
    }

    suspend fun clipPlan(prompt:String,clip:com.nexora.editing.Clip):JSONObject =
        call("/functions/v1/ai-plan/video-plan", JSONObject().put("prompt",prompt).put("durationMs",clip.lengthMs)
            .put("hasAudio",clip.hasAudio),activeSession().access)

    suspend fun assistPrompt(prompt: String, jpeg: String? = null): String {
        val body = JSONObject().put("action", if (jpeg == null) "enhance" else "describe").put("prompt", prompt)
        if (jpeg != null) body.put("image", jpeg)
        return call("/functions/v1/ai-plan/assist", body, activeSession().access).getString("text")
    }

    suspend fun imageStatus(): JSONObject = providerRequest(JSONObject().put("action", "image-status"))

    suspend fun generateImage(prompt: String, steps: Int, directory: java.io.File, confirmPaid: Boolean): java.io.File {
        val token = activeSession().access
        val request = JSONObject().put("action", "image-generate").put("prompt", prompt).put("steps", steps)
            .put("confirmPaid", confirmPaid)
        val path = call("/functions/v1/ai-plan", request, token).getString("path")
        require(Regex("[0-9a-f-]{36}/[0-9a-f-]{36}\\.(jpg|png)").matches(path)) { "Invalid generated image path" }
        return withContext(Dispatchers.IO) {
            directory.mkdirs()
            val file = java.io.File.createTempFile("generated-", "." + path.substringAfterLast('.'), directory)
            val url = URL(BuildConfig.SUPABASE_URL + "/storage/v1/object/authenticated/generated-media/" + path)
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 12000
                connection.readTimeout = 30000
                connection.setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                connection.setRequestProperty("Authorization", "Bearer $token")
                check(connection.responseCode == 200) { "Image download failed" }
                connection.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            check(total <= 8 * 1024 * 1024) { "Image download too large" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                file
            } catch (e: Exception) {
                file.delete()
                throw e
            } finally { connection.disconnect() }
        }
    }

    internal suspend fun providerRequest(body: JSONObject): JSONObject =
        call("/functions/v1/ai-plan", body, activeSession().access)

    val projects = CloudProjects(context, ::activeSession, ::call)

    suspend fun plan(prompt: String): List<PhotoCommand> {
        val reply = call("/functions/v1/ai-plan", JSONObject().put("prompt", prompt), activeSession().access)
        val operations = reply.getJSONArray("operations")
        require(operations.length() in 1..8) { "The assistant returned an invalid edit plan" }
        return List(operations.length()) { index ->
            val operation = operations.getJSONObject(index)
            when (operation.getString("type")) {
                "brightness" -> PhotoCommand.Brightness(operation.getDouble("value").toFloat())
                "contrast" -> PhotoCommand.Contrast(operation.getDouble("value").toFloat())
                "saturation" -> PhotoCommand.Saturation(operation.getDouble("value").toFloat())
                "rotate" -> PhotoCommand.Rotate(operation.getInt("value"))
                "caption" -> PhotoCommand.Caption(operation.getString("text"))
                else -> error("The assistant returned an unsupported edit")
            }
        }
    }

    private fun credentials(email: String, password: String) = JSONObject().put("email", email).put("password", password)

    private fun remember(response: JSONObject): Session {
        val user = response.getJSONObject("user")
        require(user.optString("email_confirmed_at").let { it.isNotBlank() && it != "null" }) { "Verify your email first" }
        return Session(response.getString("access_token"), response.getString("refresh_token"),
            user.getString("email"), System.currentTimeMillis() / 1000 + response.getLong("expires_in")).also {
            vault.save(it)
            session = it
        }
    }

    internal suspend fun activeSession(): Session = mutex.withLock {
        val active = checkNotNull(session) { "Sign in first" }
        if (active.expiresAt > System.currentTimeMillis() / 1000 + 60) active
        else remember(call("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", active.refresh)))
    }

    private suspend fun call(path: String, body: JSONObject, token: String? = null, method: String = "POST", singleRow: Boolean = false): JSONObject =
        withContext(Dispatchers.IO) {
            val connection = (URL(BuildConfig.SUPABASE_URL + path).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 12_000
                readTimeout = if (body.optString("action") == "image-generate") 125_000 else 60_000
                instanceFollowRedirects = false
                doOutput = method != "GET"
                setRequestProperty("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                setRequestProperty("Content-Type", "application/json")
                if (singleRow) { setRequestProperty("Accept", "application/vnd.pgrst.object+json"); setRequestProperty("Prefer", "return=representation") }
                token?.let { setRequestProperty("Authorization", "Bearer $it") }
            }
            try {
                if (method != "GET") connection.outputStream.use { it.write(body.toString().encodeToByteArray()) }
                val status = connection.responseCode
                val ok = status in 200..299
                val content = (if (ok) connection.inputStream else connection.errorStream)?.bufferedReader()?.use { reader ->
                    val buffer = CharArray(4096)
                    buildString {
                        while (true) {
                            val count = reader.read(buffer)
                            if (count < 0) break
                            check(length + count <= 512_000) { "The server response was too large" }
                            append(buffer, 0, count)
                        }
                    }
                }.orEmpty()
                val json = runCatching { JSONObject(content) }.getOrElse { JSONObject() }
                if (!ok && singleRow && status in setOf(406, 409)) error("Cloud copy changed. Refresh status and review the latest version.")
                check(ok) {
                    listOf("error_description", "msg", "message", "error")
                        .firstNotNullOfOrNull { json.opt(it)?.let { value -> value as? String } }
                        ?.take(240) ?: "The server returned HTTP $status"
                }
                json
            } finally {
                connection.disconnect()
            }
        }
}

private class SessionVault(context: Context) {
    private val preferences = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val alias = "nexora_session_v1"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun load(): Session? {
        val encoded = preferences.getString("encrypted", null) ?: return null
        return runCatching {
            val data = Base64.decode(encoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data.copyOfRange(0, 12)))
            val json = JSONObject(cipher.doFinal(data, 12, data.size - 12).decodeToString())
            Session(json.getString("access"), json.getString("refresh"), json.getString("email"), json.getLong("expires"))
        }.getOrElse { clear(); null }
    }

    fun save(session: Session) {
        val json = JSONObject().put("access", session.access).put("refresh", session.refresh)
            .put("email", session.email).put("expires", session.expiresAt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(json.toString().encodeToByteArray())
        check(preferences.edit().putString("encrypted", Base64.encodeToString(data, Base64.NO_WRAP)).commit())
    }

    fun clear() {
        preferences.edit().remove("encrypted").commit()
    }
}
