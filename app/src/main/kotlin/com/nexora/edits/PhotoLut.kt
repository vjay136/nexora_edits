package com.nexora.edits

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.LruCache
import com.nexora.editing.CubeLut
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

internal object PhotoLut {
    private val cache = LruCache<String,CubeLut>(2)
    private val identifier = Regex("[a-f0-9]{64}")
    private fun directory(context: Context) = File(context.filesDir,"photo-luts")

    fun load(context: Context, id: String): CubeLut {
        require(identifier.matches(id)) { "Invalid LUT reference" }
        cache.get(id)?.let { return it }
        val file = File(directory(context),"$id.cube")
        require(file.isFile) { "This LUT is missing on this device. Import the original .cube file." }
        return file.reader(Charsets.UTF_8).use { CubeLut.parse(it) }.also { cache.put(id,it) }
    }

    fun importFile(context: Context, uri: Uri): Pair<String,String> {
        val folder = directory(context).apply { mkdirs() }
        val temp = File.createTempFile("import-", ".tmp",folder)
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(32768)
                    var total = 0
                    while (true) {
                        val count=input.read(buffer)
                        if(count<0) break
                        total+=count
                        require(total<=8*1024*1024) { "Choose a .cube file under 8 MiB" }
                        output.write(buffer,0,count)
                        digest.update(buffer,0,count)
                    }
                }
            }
            val id=digest.digest().joinToString("") { "%02x".format(it) }
            val parsed=temp.reader(Charsets.UTF_8).use { CubeLut.parse(it) }
            val destination=File(folder,"$id.cube")
            if(!destination.exists()) Files.move(temp.toPath(),destination.toPath(),StandardCopyOption.ATOMIC_MOVE)
            cache.put(id,parsed)
            val name=if (uri.scheme != "content") null else context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use {
                if(it.moveToFirst()) it.getString(0) else null
            }
            return id to (name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported LUT").take(100)
        } finally { temp.delete() }
    }
}
