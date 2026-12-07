package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.ColorBand
import com.nexora.editing.PhotoEdit
import com.nexora.editing.PhotoGrade
import com.nexora.editing.ToneCurve
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PhotoGradeExportTest {
    @Test fun eyedropperReadsRenderedAlphaAndIgnoresLetterboxBars() {
        val source=Bitmap.createBitmap(4,2,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(12,45,98))
        source.setPixel(2,1,Color.argb(150,70,110,50))
        val rendered=renderPhoto(source,PhotoEdit(brightness=.1f))
        try {
            assertNull(samplePhotoPreview(rendered,4f,10f,200,200))
            val sample=requireNotNull(samplePhotoPreview(rendered,125f,125f,200,200))
            assertEquals(2,sample.x)
            assertEquals(1,sample.y)
            assertEquals(rendered.getPixel(2,1),sample.color)
            assertNotEquals(source.getPixel(2,1),sample.color)
            assertEquals(150,Color.alpha(sample.color))
        } finally {rendered.recycle();source.recycle()}
    }
    @Test fun gradeSurvivesProjectRestoreAndPngAndWebpMatchPreviewWithTransparency() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val input=File.createTempFile("pro-grade-", ".png", context.cacheDir)
        val bitmap=Bitmap.createBitmap(80,48,Bitmap.Config.ARGB_8888)
        for(y in 0 until bitmap.height) for(x in 0 until bitmap.width) {
            bitmap.setPixel(x,y,if(x < 12) Color.TRANSPARENT else Color.rgb(50+x,40+y,85))
        }
        input.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
        bitmap.recycle()
        val original=input.readBytes()
        val grade=PhotoGrade(exposure=.35f,tint=.25f,vibrance=.3f,shadows=.2f,highlights=-.1f,red=ToneCurve(mid=142),
            bands=List(6){i->if(i==5)ColorBand(hue=12f,saturation=-.15f) else ColorBand()},
            primaries=com.nexora.editing.PrimaryGrade(lift=.03f,gamma=1.15f,gain=.92f,offset=.02f,
                low=com.nexora.editing.WheelTint(215f,.3f),mid=com.nexora.editing.WheelTint(62f,.15f),
                high=com.nexora.editing.WheelTint(30f,.2f)))
        val cube=File.createTempFile("swap-", ".cube", context.cacheDir)
        cube.writeText(buildString {
            appendLine("LUT_3D_SIZE 2")
            for (b in 0..1) for(g in 0..1) for(r in 0..1) appendLine("$b $g $r")
        })
        val (id,name)=try { PhotoLut.importFile(context,Uri.fromFile(cube)) } finally { cube.delete() }
        val project=Project(title="Pro grade QA",photo=Uri.fromFile(input),
            adjustments=PhotoEdit(grade=grade,lutId=id,lutName=name,lutStrength=.75f,
                raster=com.nexora.editing.PhotoRaster(denoise=.4f,sharpen=.25f,sepia=.3f,posterize=.15f,
                    key="Green",tolerance=.1f,feather=.2f,grain=.3f,fade=.15f)))
        val store=Projects(context)
        try {
            store.save(project)
            assertEquals(project.adjustments,store.list().first{it.id==project.id}.adjustments)
            assertEquals(PhotoGrade(),decodeGrade(null))
            val source=decodePhoto(context,project.photo!!,64)
            val preview=renderPhoto(source,project.adjustments,context)
            source.recycle()
            try {
                for(format in listOf(PhotoFormat.PNG, PhotoFormat.WEBP)) {
                    val uri=exportPhoto(context,project,format,64,100)
                    try {
                        assertEquals(format.mime,context.contentResolver.getType(uri))
                        val actual=decodePhoto(context,uri,128)
                        try {
                            assertEquals(64,actual.width)
                            assertEquals(preview.height,actual.height)
                            assertEquals(0,Color.alpha(actual.getPixel(2,2)))
                            val expected=preview.getPixel(40,15)
                            val observed=actual.getPixel(40,15)
                            assertTrue(abs(Color.red(expected)-Color.red(observed))<=1)
                            assertTrue(abs(Color.green(expected)-Color.green(observed))<=1)
                            assertTrue(abs(Color.blue(expected)-Color.blue(observed))<=1)
                        } finally { actual.recycle() }
                    } finally { context.contentResolver.delete(uri,null,null) }
                }
            } finally { preview.recycle() }
            assertArrayEquals(original,input.readBytes())
        } finally { store.delete(project);input.delete() }
    }
}
