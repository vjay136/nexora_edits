package com.nexora.edits

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class CloudBackupTest {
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
