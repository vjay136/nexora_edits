package com.nexora.edits

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

private const val MAX_MANIFEST = 2 * 1024 * 1024L
private const val MAX_MEDIA = 2L * 1024 * 1024 * 1024
private const val MAX_FILES = 512

private fun Project.mapSources(remap: (String) -> String): Project {
    fun optional(value: String) = if (value.isBlank()) value else remap(value)
    fun remapClip(clip: com.nexora.editing.Clip): com.nexora.editing.Clip =
        clip.copy(source = remap(clip.source), children = clip.children.map(::remapClip))
    return copy(photo = photo?.let { Uri.parse(remap(it.toString())) },
        clips = clips.map(::remapClip),
        audioTracks = audioTracks.map { it.copy(source = remap(it.source)) },
        overlays = overlays.map { it.copy(source = remap(it.source)) },
        motion = motion?.copy(layers = motion.layers.map { it.copy(source = optional(it.source)) }),
        adjustments = adjustments.copy(layers = adjustments.layers.map {
            it.copy(source = optional(it.source), font = optional(it.font))
        }))
}

private suspend fun copyBounded(input: InputStream, output: OutputStream, limit: Long): Long {
    val buffer=ByteArray(65536)
    var bytes=0L
    while(true){
        currentCoroutineContext().ensureActive()
        val count=input.read(buffer)
        if(count<0)return bytes
        bytes+=count
        require(bytes<=limit){"The project exceeds the available transfer size."}
        output.write(buffer,0,count)
    }
}

internal object ProjectBundle {
    suspend fun write(context:Context, project:Project, destination:OutputStream) {
        val sources=linkedMapOf<String,String>()
        val portable=project.mapSources { reference -> sources.getOrPut(reference) {"media/${sources.size}"} }
        require(sources.size<=MAX_FILES)
        val manifest=JSONObject().put("version",1).put("document",Projects(context).document(portable))
            .put("mediaCount",sources.size).toString().toByteArray()
        require(manifest.size<=MAX_MANIFEST)
        ZipOutputStream(destination.buffered()).use {zip->
            zip.setLevel(1)
            zip.putNextEntry(ZipEntry("manifest.json"));zip.write(manifest);zip.closeEntry()
            var remaining=MAX_MEDIA
            for((source,path) in sources){
                zip.putNextEntry(ZipEntry(path))
                requireNotNull(context.contentResolver.openInputStream(Uri.parse(source))).use {remaining-=copyBounded(it,zip,remaining)}
                zip.closeEntry()
            }
            val lut=project.adjustments.lutId
            if(lut.isNotEmpty()){
                require(lut.matches(Regex("[0-9a-f]{64}")))
                zip.putNextEntry(ZipEntry("grade.cube"))
                File(context.filesDir,"photo-luts/$lut.cube").inputStream().use {copyBounded(it,zip,8L*1024*1024)}
                zip.closeEntry()
            }
        }
    }

    suspend fun restore(context:Context,input:InputStream):Project {
        val id=UUID.randomUUID().toString()
        val folder=File(context.filesDir,"restored-media/$id")
        check(folder.mkdirs())
        try {
            return ZipInputStream(input.buffered()).use {zip->
                require(zip.nextEntry?.name=="manifest.json"){"Choose a Nexora project bundle"}
                val bytes=ByteArrayOutputStream()
                copyBounded(zip,bytes,MAX_MANIFEST)
                val manifest=JSONObject(bytes.toString("UTF-8"))
                require(manifest.getInt("version")==1){"Unsupported project bundle version"}
                val count=manifest.getInt("mediaCount")
                require(count in 0..MAX_FILES)
                val project=Projects(context).decodeLocal(manifest.getJSONObject("document"))
                val required=mutableSetOf<String>()
                val restored=project.mapSources {ref->
                    require(ref.matches(Regex("media/(0|[1-9][0-9]{0,2})")) && ref.substringAfter('/').toInt()<count){"Invalid bundled media reference"}
                    required+=ref
                    FileProvider.getUriForFile(context,context.packageName+".captures",File(folder,ref.substringAfter('/'))).toString()
                }.copy(id=id,title=project.title.take(70)+" (restored)")
                require(required.size==count)
                var remaining=minOf(MAX_MEDIA,(folder.usableSpace-32L*1024*1024).coerceAtLeast(0))
                repeat(count){n->
                    require(zip.nextEntry?.name=="media/$n"){"Missing project media"}
                    File(folder,n.toString()).outputStream().use {remaining-=copyBounded(zip,it,remaining)}
                }
                if(project.adjustments.lutId.isNotEmpty()){
                    require(zip.nextEntry?.name=="grade.cube")
                    val lut=File(folder,"grade.cube")
                    lut.outputStream().use {copyBounded(zip,it,minOf(remaining,8L*1024*1024))}
                    require(PhotoLut.importFile(context,Uri.fromFile(lut)).first==project.adjustments.lutId){"LUT checksum mismatch"}
                    lut.delete()
                }
                require(zip.nextEntry==null){"Unexpected bundle entry"}
                restored
            }
        } catch(e:Throwable){folder.deleteRecursively();throw e}
    }
}
