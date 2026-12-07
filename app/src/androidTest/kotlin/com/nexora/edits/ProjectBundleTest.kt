package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.PhotoEdit
import com.nexora.editing.PhotoLayer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream

@RunWith(AndroidJUnit4::class)
class ProjectBundleTest {
    @Test fun bundleRestoresIndependentEditableMediaAndDeduplicatesSources()=runBlocking {
        val ctx=InstrumentationRegistry.getInstrumentation().targetContext
        val src=File.createTempFile("portable",".png",ctx.cacheDir)
        val b=Bitmap.createBitmap(20,16,Bitmap.Config.ARGB_8888)
        b.eraseColor(Color.MAGENTA)
        src.outputStream().use {b.compress(Bitmap.CompressFormat.PNG,100,it)}
        b.recycle()
        val uri=Uri.fromFile(src)
        val project=Project(title="Transfer",photo=uri,adjustments=PhotoEdit(layers=listOf(PhotoLayer("Image",source=uri.toString()))))
        val payload=ByteArrayOutputStream().also {ProjectBundle.write(ctx,project,it)}.toByteArray()
        val names=mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(payload)).use {zip->
            while(true){val entry=zip.nextEntry ?: break;names+=entry.name
                if(entry.name=="manifest.json")assertFalse(zip.readBytes().decodeToString().contains(src.absolutePath))}
        }
        assertEquals(listOf("manifest.json","media/0"),names)
        src.delete()
        val restored=ProjectBundle.restore(ctx,ByteArrayInputStream(payload))
        try{
            assertNotEquals(project.id,restored.id)
            assertEquals(restored.photo.toString(),restored.adjustments.layers.first().source)
            val image=decodePhoto(ctx,requireNotNull(restored.photo),100)
            assertEquals(Color.MAGENTA,image.getPixel(10,10));image.recycle()
        }finally{File(ctx.filesDir,"restored-media/"+restored.id).deleteRecursively()}
    }
}
