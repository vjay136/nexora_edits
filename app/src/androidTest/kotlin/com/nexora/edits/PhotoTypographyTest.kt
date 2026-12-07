package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.PhotoEdit
import com.nexora.editing.PhotoLayer
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoTypographyTest {
    @Test fun multilineAlignmentAndEachStyleChangePixelsAndSavedPngMatches() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val source=Bitmap.createBitmap(240,180,Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(70,85,94))
        val plain=PhotoLayer("Text",text="STUDIO\nI",scale=.65f)
        val variants=listOf(plain.copy(textAlign="Right"),plain.copy(textAlign="Left"),
            plain.copy(textStyle="Italic"),plain.copy(outline=.1f),plain.copy(shadow=true),
            plain.copy(gradient=true),plain.copy(rotationDegrees=25f),
            plain.copy(underline=true),plain.copy(strike=true),plain.copy(lineSpacing=1.6f),
            plain.copy(highlight=true),plain.copy(textPath="Curved"),plain.copy(textPath="Circular"))
        val base=renderPhoto(source,PhotoEdit(layers=listOf(plain)))
        try {
            for(layer in variants) {
                val styled=renderPhoto(source,PhotoEdit(layers=listOf(layer)))
                try {
                    assertFalse("Text must be visible: $layer",source.sameAs(styled))
                    assertFalse(layer.toString(),base.sameAs(styled))
                } finally {styled.recycle()}
            }
            val curved=renderPhoto(source,PhotoEdit(layers=listOf(plain.copy(textPath="Curved"))))
            val circle=plain.copy(textPath="Circular")
            val ring=renderPhoto(source,PhotoEdit(layers=listOf(circle)))
            try {
                assertFalse(curved.sameAs(ring))
                for (decorated in listOf(circle.copy(underline=true),circle.copy(strike=true),
                    circle.copy(highlight=true),circle.copy(lineSpacing=1.6f))) {
                    val frame=renderPhoto(source,PhotoEdit(layers=listOf(decorated)))
                    try {assertFalse(decorated.toString(),ring.sameAs(frame))} finally {frame.recycle()}
                }
            } finally {curved.recycle();ring.recycle()}
            val file=File.createTempFile("styled-layer",".png",context.cacheDir)
            val layer=plain.copy(textAlign="Right",textStyle="Bold italic",outline=.08f,
                shadow=true,gradient=true,rotationDegrees=-12f,textPath="Circular",underline=true,
                strike=true,lineSpacing=1.25f,highlight=true)
            val project=Project(title="Typography QA",photo=Uri.fromFile(file),adjustments=PhotoEdit(layers=listOf(layer)))
            val store=Projects(context)
            try {
                file.outputStream().use {check(source.compress(Bitmap.CompressFormat.PNG,100,it))}
                store.save(project)
                val restored=store.list().first {it.id==project.id}
                assertEquals(layer,restored.adjustments.layers.single())
                val uri=exportPhoto(context,restored,PhotoFormat.PNG,256,100)
                val preview=renderPhoto(source,project.adjustments)
                try {
                    val actual=decodePhoto(context,uri,256)
                    try {assertTrue(preview.sameAs(actual))} finally {actual.recycle()}
                } finally {context.contentResolver.delete(uri,null,null);preview.recycle()}
            } finally {store.delete(project);file.delete()}
        } finally {base.recycle();source.recycle()}
    }
}
