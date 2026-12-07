package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoLayerMaskTest {
    private val bounds=PhotoLayer("Rectangle",scale=.75f,color=Color.RED)
    private val brush=RetouchStroke(BrushMode.Erase,.075f,1f,listOf(BrushPoint(.4f,.5f)))
    private val mask=LayerMaskStroke(brush,.5f,.5f,.75f,0f,1f)

    @Test fun clippingUsesUnderlyingLayerSilhouetteIncludingItsPaintedMask() {
        val source=Bitmap.createBitmap(160,160,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLUE)
        val parent=PhotoLayer("Circle",scale=.5f,color=Color.GREEN,mask=listOf(mask.copy(scale=.5f)))
        val clipped=renderPhoto(source,PhotoEdit(layers=listOf(parent,bounds.copy(clipToBelow=true))))
        try {
            assertEquals(Color.RED,clipped.getPixel(88,80))
            assertEquals(Color.BLUE,clipped.getPixel(64,80))
            assertEquals(Color.BLUE,clipped.getPixel(25,80))
        } finally {source.recycle();clipped.recycle()}
    }

    @Test fun maskFollowsLayerPositionRotationAndScaleWithoutChangingTheBase() {
        val source=Bitmap.createBitmap(160,160,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLUE)
        val layer=bounds.copy(mask=listOf(mask))
        val visible=renderPhoto(source,PhotoEdit(layers=listOf(layer)))
        val moved=renderPhoto(source,PhotoEdit(layers=listOf(layer.copy(x=.6f,scale=.6f,rotationDegrees=90f))))
        val restore=mask.copy(stroke=brush.copy(mode=BrushMode.Restore,strength=.5f))
        val mixed=renderPhoto(source,PhotoEdit(layers=listOf(layer.copy(mask=listOf(mask,restore)))))
        try {
            assertEquals(Color.BLUE,visible.getPixel(64,80))
            assertEquals(Color.RED,visible.getPixel(88,80))
            assertEquals(Color.BLUE,moved.getPixel(96,67))
            assertEquals(Color.RED,moved.getPixel(72,80))
            val blend=mixed.getPixel(64,80)
            assertTrue(Color.red(blend) in 120..135 && Color.blue(blend) in 120..135)
            assertEquals(Color.BLUE,source.getPixel(88,80))
        } finally {visible.recycle();moved.recycle();mixed.recycle();source.recycle()}
    }

    @Test fun maskedOverlayReopensAndExportsWithUnderlyingLayersIntact() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File.createTempFile("layer-mask",".png",context.cacheDir)
        val source=Bitmap.createBitmap(160,160,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.BLACK)
        val project=Project(title="Layer mask QA",photo=Uri.fromFile(file),adjustments=PhotoEdit(layers=listOf(
            bounds.copy(color=Color.GREEN),bounds.copy(mask=listOf(mask)))))
        val store=Projects(context)
        try {
            file.outputStream().use {check(source.compress(Bitmap.CompressFormat.PNG,100,it))}
            store.save(project)
            val restored=store.list().first {it.id==project.id}
            assertEquals(project.adjustments.layers,restored.adjustments.layers)
            val uri=exportPhoto(context,restored,PhotoFormat.PNG,256,100)
            try {
                val actual=decodePhoto(context,uri,256)
                val preview=renderPhoto(source,project.adjustments)
                try {
                    assertEquals(Color.GREEN,actual.getPixel(64,80))
                    assertEquals(Color.RED,actual.getPixel(88,80))
                    assertTrue(preview.sameAs(actual))
                } finally {actual.recycle();preview.recycle()}
            } finally {context.contentResolver.delete(uri,null,null)}
        } finally {store.delete(project);source.recycle();file.delete()}
    }
}
