package com.nexora.edits

import android.graphics.*
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoRetouchTest {
    private val clone = RetouchStroke(BrushMode.Clone,.09f,1f,listOf(BrushPoint(.75f,.5f)), BrushPoint(.25f,.5f))
    private val dodge = RetouchStroke(BrushMode.Dodge,.08f,1f,listOf(BrushPoint(.2f,.7f),BrushPoint(.8f,.7f)))

    @Test fun cloneDodgeAndBurnUseNormalizedSourceCoordinatesAcrossResolutions() {
        for(scale in listOf(1,3)) {
            val bitmap=Bitmap.createBitmap(100*scale,100*scale,Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.DKGRAY)
            Canvas(bitmap).drawRect(0f,0f,50f*scale,60f*scale,Paint().apply {color=Color.RED})
            val strokes=listOf(clone,dodge,dodge.copy(mode=BrushMode.Burn,points=listOf(BrushPoint(.5f,.3f))))
            val result=renderRetouch(bitmap,strokes)
            try {
                assertEquals(Color.RED,result.getPixel(75*scale,50*scale))
                assertEquals(Color.DKGRAY,bitmap.getPixel(75*scale,50*scale))
                assertTrue(Color.red(result.getPixel(50*scale,70*scale))>Color.red(Color.DKGRAY))
                assertTrue(Color.red(result.getPixel(51*scale,30*scale))<Color.red(Color.DKGRAY))
                assertEquals(Color.DKGRAY,result.getPixel(90*scale,90*scale))
            } finally {bitmap.recycle();result.recycle()}
        }
    }

    @Test fun strokesSurviveProjectRestoreAndLosslessExportAfterGeometryChanges() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val input=File.createTempFile("retouch-source",".png",context.cacheDir)
        val bitmap=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.DKGRAY)
        Canvas(bitmap).drawRect(0f,0f,60f,80f,Paint().apply{color=Color.RED})
        input.outputStream().use {check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}
        val original=input.readBytes()
        val edit=PhotoEdit(retouch=listOf(clone,dodge),rotation=90,flipped=true,crop=.85f)
        val project=Project(title="Retouch QA",photo=Uri.fromFile(input),adjustments=edit)
        val store=Projects(context)
        try {
            store.save(project)
            val restored=store.list().first {it.id==project.id}
            assertEquals(edit,restored.adjustments)
            assertTrue(decodeRetouch(null).isEmpty())
            val expected=renderPhoto(bitmap,edit)
            val uri=exportPhoto(context,restored,PhotoFormat.PNG,256,100)
            try {
                val actual=decodePhoto(context,uri,256)
                try {assertTrue(expected.sameAs(actual))} finally {actual.recycle()}
            } finally {expected.recycle();context.contentResolver.delete(uri,null,null)}
            assertArrayEquals(original,input.readBytes())
        } finally {bitmap.recycle();store.delete(project);input.delete()}
    }
}
