package com.nexora.edits

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.Subtitle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CaptionAssistantTest {
    @Test fun selectedClipAudioBecomesBoundedMonoWav()=runBlocking {
        val instrument=InstrumentationRegistry.getInstrumentation()
        val context=instrument.targetContext
        val file=File.createTempFile("caption-audio",".mp4",context.cacheDir)
        try {
            instrument.context.assets.open("timeline.mp4").use {src->file.outputStream().use {src.copyTo(it)}}
            val wav=captionAudio(context,Uri.fromFile(file).toString(),250,1250)
            val bytes=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("RIFF",String(wav,0,4,Charsets.US_ASCII))
            assertEquals(32044,wav.size)
            assertEquals(1,bytes.getShort(22).toInt())
            assertEquals(16000,bytes.getInt(24))
            assertTrue((44 until wav.size-1 step 2).any { kotlin.math.abs(bytes.getShort(it).toInt())>100 })
            assertTrue(runCatching {captionAudio(context,Uri.fromFile(file).toString(),0,16_000)}.isFailure)
            assertTrue(runCatching {captionAudio(context,Uri.fromFile(file).toString(),-1,1)}.isFailure)
            assertTrue(runCatching {captionAudio(context,Uri.fromFile(file).toString(),Long.MAX_VALUE-1,Long.MAX_VALUE)}.isFailure)
        } finally {file.delete()}
        Unit
    }
    @Test fun applyingTranscriptPreservesExistingCuesOutsideReviewedRange() {
        val original=listOf(Subtitle(100,1000,"Old"))
        val added=Subtitle(330,600,"Speech")
        assertEquals(listOf(Subtitle(100,300,"Old"),added,Subtitle(700,1000,"Old")),
            replaceCaptionRange(original,300,700,listOf(added)))
        assertTrue(runCatching {replaceCaptionRange(original,300,700,listOf(added.copy(start=0)))}.isFailure)
        val edited=original.map {it.copy(text="Manual edit")}
        assertTrue(runCatching {replaceCaptionRange(edited,300,700,listOf(added),original)}.isFailure)
        val outside=Subtitle(1500,1800,"New subtitle")
        assertTrue(outside in replaceCaptionRange(original+outside,300,700,listOf(added),original))
    }
}
