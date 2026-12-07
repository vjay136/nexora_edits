package com.nexora.edits

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import android.net.Uri
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import org.json.JSONArray

class CloudBackupTest {
    @Test fun privateBundleTransfersSourceBytesAndRestoresAnIndependentDraft()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val owner=UUID.randomUUID().toString()
        val claims=Base64.encodeToString(JSONObject().put("sub",owner).toString().toByteArray(),Base64.URL_SAFE or Base64.NO_WRAP)
        val session=Session("e30.$claims.sig","unused","qa@example.org",Long.MAX_VALUE)
        val projects=CloudProjects(context,{session}) {_,_,_,_,_->error("Unexpected metadata RPC")}
        var stored:ByteArray?=null
        var name=""
        val backups=CloudBackups(context,projects){path->
            object:HttpURLConnection(URL("https://example.invalid")){
                val sent=ByteArrayOutputStream()
                var response=byteArrayOf()
                override fun connect() {}
                override fun usingProxy()=false
                override fun disconnect() {}
                override fun getOutputStream()=sent
                override fun getResponseCode():Int {
                    assertEquals("Bearer ${session.access}",getRequestProperty("Authorization"))
                    when {
                        path=="list/project-assets" -> {
                            assertEquals("$owner/backups",JSONObject(sent.toString("UTF-8")).getString("prefix"))
                            val rows=JSONArray()
                            stored?.let {rows.put(JSONObject().put("name",name).put("created_at","2026-12-07")
                                .put("metadata",JSONObject().put("size",it.size)))}
                            response=rows.toString().toByteArray()
                        }
                        requestMethod=="POST" -> {
                            assertTrue(path.startsWith("project-assets/$owner/backups/"))
                            assertEquals("application/zip",getRequestProperty("Content-Type"))
                            name=path.substringAfterLast('/');stored=sent.toByteArray()
                        }
                        requestMethod=="GET" -> {
                            assertEquals("authenticated/project-assets/$owner/backups/$name",path)
                            response=requireNotNull(stored)
                        }
                        requestMethod=="DELETE" -> { assertEquals("project-assets/$owner/backups/$name",path);stored=null }
                        else->error("Unexpected backup request")
                    }
                    return 200
                }
                override fun getInputStream()=ByteArrayInputStream(response)
            }
        }
        val source=File.createTempFile("backup-source-",".png",context.cacheDir)
        var restored:Project?=null
        try{
            val contents=byteArrayOf(1,2,3,4,5)
            source.writeBytes(contents)
            val draft=Project(title="Backup test",photo=Uri.fromFile(source))
            backups.upload(owner,draft)
            val item=backups.list(owner).items.single()
            assertEquals(draft.title,item.title)
            val copy=backups.restore(owner,item);restored=copy
            assertNotEquals(draft.id,copy.id)
            val bytes=context.contentResolver.openInputStream(requireNotNull(copy.photo))!!.use { it.readBytes() }
            assertArrayEquals(contents,bytes)
            backups.delete(owner,item);assertTrue(backups.list(owner).items.isEmpty())
        }finally{
            source.delete()
            restored?.let {File(context.filesDir,"restored-media/${UUID.fromString(it.id)}").deleteRecursively()}
        }
        Unit
    }
    @Test fun boundedArchiveAndSafeBackupFilenames() {
        val output=ByteArrayOutputStream()
        val zip=LimitedBundleOutput(output,4)
        zip.write(byteArrayOf(1,2,3));zip.write(4)
        assertTrue(runCatching {zip.write(5)}.isFailure)
        assertEquals(4,output.size())
        val name=newBackupName("Draft / अभ्यास")
        assertEquals("Draft / अभ्यास",backupTitle(name))
        assertNull(backupTitle("../"+name))
        assertNull(backupTitle("0000_bad.zip"))
    }
    @Test fun compareNestedSettingsWithoutChangingDocuments() {
        val before=JSONObject("""{"title":"Before","clips":[{"trim":2}],"color":1}""")
        val after=JSONObject("""{"clips":[{"trim":4},{"trim":8}],"title":"After","color":1.0}""")
        val diff=compareDocuments(before,after)
        assertEquals(listOf("clips[0].trim","clips[1]","title"),diff.changes.map{it.field})
        assertEquals("Before",diff.changes.last().before)
        assertEquals("After",diff.changes.last().after)
        assertFalse(diff.truncated)
        assertTrue(compareDocuments(before,after,1).truncated)
        assertTrue(compareDocuments(before,JSONObject(before.toString())).changes.isEmpty())
    }
}
