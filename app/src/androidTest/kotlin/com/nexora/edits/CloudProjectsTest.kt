package com.nexora.edits

import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class CloudProjectsTest {
    @Test fun restoreRequiresSourcesAssociatedWithThisProject() {
        val store = Projects(InstrumentationRegistry.getInstrumentation().targetContext)
        val motion = com.nexora.editing.MotionScene(layers = listOf(
            com.nexora.editing.MotionLayer("asset","Image",source="content://qa/motion")))
        val draft = Project(title="Local")
        val incoming = draft.copy(motion=motion,adjustments=draft.adjustments.copy(lutId="saved-lut"),
            overlays=listOf(VideoOverlay("content://qa/video",1000)))
        val other = incoming.copy(id=UUID.randomUUID().toString())
        val document = store.document(incoming)
        assertTrue(runCatching { store.fromCloud(document,draft.id,listOf(draft,other)) }.isFailure)
        assertTrue(runCatching { store.fromCloud(document,draft.id,listOf(incoming.copy(motion=null))) }.isFailure)
        assertTrue(runCatching { store.fromCloud(document,draft.id,listOf(incoming.copy(overlays=emptyList()))) }.isFailure)
        assertTrue(runCatching { store.fromCloud(document,draft.id,listOf(incoming.copy(adjustments=draft.adjustments))) }.isFailure)
        assertEquals(incoming,store.fromCloud(document,draft.id,listOf(incoming)))
    }

    private fun session(id: UUID): Session {
        val payload = Base64.encodeToString(JSONObject().put("sub",id.toString()).toString().toByteArray(),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
        return Session("e30.$payload.sig","unused","qa@example.org",Long.MAX_VALUE)
    }

    @Test fun guardedSavesUseAccountScopedBookmarksAndReviewedHead() = runBlocking {
        val first = UUID.randomUUID()
        val second = UUID.randomUUID()
        var user = session(first)
        val project = Project(title="Draft")
        var observed = 7L
        var expected = -1L
        val cloud = CloudProjects(InstrumentationRegistry.getInstrumentation().targetContext,{ user }) { path,body,_,_,_ ->
            val row = JSONObject().put("id",project.id).put("revision",observed).put("updated_at","stamp-$observed")
            if (path.endsWith("/studio_sync_status")) JSONObject().put("revisions",true).put("projects",JSONArray().put(row))
            else {
                expected = body.getLong("expected_revision")
                check(expected == observed) { "revision changed" }
                observed++
                row.put("revision",observed).put("updated_at","stamp-$observed")
            }
        }
        var status = cloud.status()
        assertNull(cloud.baseline(status.owner,project.id))
        assertTrue(runCatching { cloud.save(project,JSONObject(),status,false) }.isFailure)
        assertEquals(0L,expected)
        cloud.save(project,JSONObject(),status,true)
        assertEquals(7L,expected)
        status = cloud.status()
        observed++
        assertTrue(runCatching { cloud.save(project,JSONObject(),status,true) }.isFailure)
        assertEquals(8L,expected)
        user = session(second)
        assertTrue(runCatching { cloud.save(project,JSONObject(),status,false) }.isFailure)
        assertNull(cloud.baseline(cloud.status().owner,project.id))
    }

    @Test fun legacyInsertAndPatchHaveDistinctConflictGuards() = runBlocking {
        val user = session(UUID.randomUUID())
        val project = Project(title="Legacy")
        val date = "2026-12-07T08:00:00+00:00"
        var method = ""
        var path = ""
        val cloud = CloudProjects(InstrumentationRegistry.getInstrumentation().targetContext,{ user }) { url,body,_,verb,one ->
            if (url.endsWith("/studio_sync_status")) JSONObject().put("projects",JSONArray())
            else {
                method = verb
                path = url
                assertTrue(one)
                if (verb == "POST") assertEquals(project.id,body.getString("id"))
                JSONObject().put("updated_at",date)
            }
        }
        val status = cloud.status()
        assertFalse(status.revisions)
        cloud.save(project,JSONObject(),status,false)
        assertEquals("POST",method)
        assertFalse(path.contains("on_conflict"))
        cloud.save(project,JSONObject(),status,false)
        assertEquals("PATCH",method)
        assertTrue(path.contains("id=eq.${project.id}&updated_at=eq."))
        assertTrue(path.contains("%2B"))
    }
}
