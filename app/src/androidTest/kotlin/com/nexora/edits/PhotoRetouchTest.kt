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
    private val erase = RetouchStroke(BrushMode.Erase,.15f,1f,listOf(BrushPoint(.3f,.5f),BrushPoint(.7f,.5f)))
    private val restore = erase.copy(mode=BrushMode.Restore,radius=.06f,points=listOf(BrushPoint(.5f,.5f)))

    @Test fun selectiveBlurSoftensOnlyThePaintedEdge() {
        val source=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLACK)
        Canvas(source).drawRect(60f,0f,120f,80f,Paint().apply {color=Color.WHITE})
        val softened=renderRetouch(source,listOf(restore.copy(mode=BrushMode.Blur,radius=.19f)))
        try {
            assertTrue(Color.red(softened.getPixel(60,40)) in 105..180)
            assertEquals(Color.WHITE,softened.getPixel(60,4))
            assertEquals(Color.BLACK,softened.getPixel(59,4))
            assertEquals(Color.WHITE,source.getPixel(60,40))
        } finally {source.recycle();softened.recycle()}
    }

    @Test fun portraitBrushesRenderInsideTheirStrokesAndSurviveSerialization() {
        val samples=listOf(
            Triple(BrushMode.RedEye,Color.rgb(225,28,38),Color.rgb(225,28,38)),
            Triple(BrushMode.Whiten,Color.rgb(192,183,143),Color.rgb(192,183,143)),
            Triple(BrushMode.SmoothSkin,Color.rgb(130,89,68),Color.rgb(150,102,74)),
            Triple(BrushMode.EyeDetail,Color.rgb(58,84,80),Color.rgb(65,104,94)))
        for((mode,background,target) in samples) {
            val input=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888)
            input.eraseColor(background)
            input.setPixel(60,40,target)
            val strokes=listOf(restore.copy(mode=mode,radius=.16f,strength=1f))
            val restored=decodeRetouch(encodeRetouch(strokes))
            assertEquals(strokes,restored)
            val output=renderPhoto(input,PhotoEdit(retouch=restored))
            try {
                assertNotEquals(mode.name,target,output.getPixel(60,40))
                assertEquals(background,output.getPixel(3,3))
                assertEquals(target,input.getPixel(60,40))
            } finally {input.recycle();output.recycle()}
        }
    }

    @Test fun healTransfersLocalDonorTextureIntoDestinationColor() {
        val source=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888)
        val skin=Color.rgb(155,104,84)
        source.eraseColor(skin)
        val canvas=Canvas(source)
        val paint=Paint()
        paint.color=Color.rgb(75,85,95)
        canvas.drawRect(0f,0f,60f,80f,paint)
        paint.color=Color.rgb(95,105,115)
        canvas.drawCircle(30f,40f,3f,paint)
        paint.color=Color.BLACK
        canvas.drawCircle(90f,40f,3f,paint)
        val healed=renderRetouch(source,listOf(clone.copy(mode=BrushMode.Heal,radius=.15f)))
        try {
            val pixel=healed.getPixel(90,40)
            assertTrue(Color.red(pixel) in 173..177)
            assertTrue(Color.green(pixel) in 122..126)
            assertTrue(Color.blue(pixel) in 102..106)
            assertEquals(Color.BLACK,source.getPixel(90,40))
        } finally {source.recycle();healed.recycle()}
    }

    @Test fun maskStrengthAndRestorePreserveOriginalAlphaAndUnderlyingColorEdits() {
        val opaque=Bitmap.createBitmap(100,100,Bitmap.Config.ARGB_8888)
        opaque.eraseColor(Color.WHITE)
        opaque.setHasAlpha(false)
        val cutout=renderRetouch(opaque,listOf(erase))
        try {
            assertEquals(0,Color.alpha(cutout.getPixel(50,50)))
            assertEquals(Color.WHITE,cutout.getPixel(0,0))
        } finally {cutout.recycle();opaque.recycle()}
        val input=Bitmap.createBitmap(180,120,Bitmap.Config.ARGB_8888)
        val translucent=Color.argb(180,200,30,40)
        input.eraseColor(translucent)
        val gray=erase.copy(mode=BrushMode.Desaturate)
        val partial=renderRetouch(input,listOf(erase.copy(strength=.5f)))
        val result=renderRetouch(input,listOf(erase,gray,restore))
        try {
            assertEquals("Half-strength Erase on alpha 180",90.0,Color.alpha(partial.getPixel(90,60)).toDouble(),3.0)
            assertEquals(0, Color.alpha(result.getPixel(60,60)))
            val recovered=result.getPixel(90,60)
            assertEquals("Restore reveals original alpha",180.0,Color.alpha(recovered).toDouble(),2.0)
            assertTrue(kotlin.math.abs(Color.red(recovered)-Color.green(recovered))<5)
            assertEquals(input.getPixel(20,20),result.getPixel(20,20))
            assertTrue(Color.red(input.getPixel(90,60))>190)
        } finally {partial.recycle();result.recycle();input.recycle()}
    }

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
        val edit=PhotoEdit(retouch=listOf(clone,dodge,erase,restore),rotation=90,flipped=true,crop=.85f)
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
