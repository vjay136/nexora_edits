package com.nexora.edits

import android.content.Context
import android.net.Uri
import android.util.Base64
import org.json.JSONObject
import java.util.UUID

internal data class CloudStamp(val revision: Long?, val updatedAt: String)
internal data class CloudHead(val id: String, val title: String, val stamp: CloudStamp)
internal data class CloudIndex(val owner: String, val revisions: Boolean, val heads: Map<String, CloudHead>)
internal data class CloudVersion(val revision: Long, val title: String, val createdAt: String)

internal class CloudProjects(
    context: Context,
    private val session: suspend () -> Session,
    private val request: suspend (String, JSONObject, String?, String, Boolean) -> JSONObject,
) {
    private val bookmarks = context.getSharedPreferences("cloud_revision_bookmarks", Context.MODE_PRIVATE)
    private val base = "/rest/v1"
    private fun key(owner: String, id: String) = "${BuildConfig.SUPABASE_URL}/$owner/$id"

    // The token subject namespaces local bookmarks. Server policies perform all authorization.
    private fun owner(active: Session): String {
        val payload = active.access.split('.').getOrNull(1) ?: error("Sign in again")
        return UUID.fromString(JSONObject(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP).decodeToString())
            .getString("sub")).toString()
    }

    internal suspend fun active(expectedOwner: String): Session = session().also {
        check(owner(it) == expectedOwner) { "The signed-in account changed. Refresh status." }
    }

    private fun stamp(row: JSONObject) = CloudStamp(
        if (row.has("revision") && !row.isNull("revision")) row.getLong("revision") else null,
        row.getString("updated_at"),
    )

    fun baseline(owner: String, id: String): CloudStamp? =
        bookmarks.getString(key(owner,id),null)?.let { stamp(JSONObject(it)) }

    fun accept(id: String, value: CloudStamp, owner: String) {
        val json = JSONObject().put("revision",value.revision).put("updated_at",value.updatedAt)
        check(bookmarks.edit().putString(key(owner,id),json.toString()).commit()) { "Could not record the saved revision" }
    }

    suspend fun status(): CloudIndex {
        val active = session()
        val result = request("$base/rpc/studio_sync_status",JSONObject(),active.access,"POST",false)
        val rows = result.getJSONArray("projects")
        val heads = buildMap {
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val id = UUID.fromString(row.getString("id")).toString()
                put(id,CloudHead(id,row.optString("title").ifBlank { "Cloud project" },stamp(row)))
            }
        }
        return CloudIndex(owner(active),result.optBoolean("revisions"),heads)
    }

    suspend fun save(project: Project, document: JSONObject, index: CloudIndex, replaceObserved: Boolean) {
        val active = active(index.owner)
        val id = UUID.fromString(project.id).toString()
        val observed = index.heads[id]?.stamp
        val expected = if (replaceObserved) observed else baseline(index.owner,id)
        val kind = when { project.motion != null -> "motion"; project.photo != null -> "photo"; else -> "video" }
        require(document.toString().encodeToByteArray().size <= 262144) { "Project exceeds cloud metadata limit" }
        val row = if (index.revisions) {
            val revision = expected?.revision ?: when {
                expected == null -> 0L
                observed != null && expected.updatedAt == observed.updatedAt -> requireNotNull(observed.revision)
                else -> error("Cloud copy changed. Refresh and review before replacing.")
            }
            request("$base/rpc/save_studio_project_revision",JSONObject().put("project_id",id).put("project_title",project.title)
                .put("project_kind",kind).put("edit_document",document).put("expected_revision",revision), active.access,"POST",false)
        } else {
            require(kind != "motion") { "Cloud motion projects require the project-history database update." }
            val body = JSONObject().put("title",project.title).put("kind",kind).put("document",document)
            // A plain insert rejects an existing id. A conditional PATCH cannot overwrite a newer row.
            val url = if (expected == null) "$base/projects?select=updated_at" else
                "$base/projects?id=eq.$id&updated_at=eq.${Uri.encode(expected.updatedAt)}&select=updated_at"
            if (expected == null) body.put("id",id)
            request(url,body,active.access,if (expected == null) "POST" else "PATCH",true)
        }
        accept(id,stamp(row),index.owner)
    }

    suspend fun history(head: CloudHead, index: CloudIndex, before: Long?): List<CloudVersion> {
        val body = JSONObject().put("project_id",head.id).put("before_revision",before ?: JSONObject.NULL)
        val rows = request("$base/rpc/studio_project_history",body,active(index.owner).access,"POST",false).getJSONArray("versions")
        return List(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            CloudVersion(row.getLong("revision"),if (row.isNull("title")) head.title else row.getString("title"),row.getString("created_at"))
        }
    }

    suspend fun download(head: CloudHead, revision: Long?, index: CloudIndex): JSONObject {
        val id = UUID.fromString(head.id)
        val version = revision ?: head.stamp.revision
        val path = if (version != null)
            "$base/project_versions?project_id=eq.$id&revision=eq.$version&select=document" else
            "$base/projects?id=eq.$id&updated_at=eq.${Uri.encode(head.stamp.updatedAt)}&select=document"
        return request(path,JSONObject(),active(index.owner).access,"GET",true).getJSONObject("document")
    }

    suspend fun selectRevision(head: CloudHead, revision: Long?, index: CloudIndex): CloudStamp {
        val token = active(index.owner).access
        if (revision == null || revision == head.stamp.revision) return head.stamp
        return stamp(request("$base/rpc/restore_studio_project_revision",JSONObject().put("project_id",head.id)
            .put("restore_revision",revision).put("expected_revision",requireNotNull(head.stamp.revision)),
            token,"POST",false))
    }
}
