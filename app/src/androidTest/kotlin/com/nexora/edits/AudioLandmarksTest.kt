package com.nexora.edits

import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.Clip
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

class AudioLandmarksTest {
    @Test fun decodedBurstsCreateSourceTimedMarkersAndQuietIntervals() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val rate=16000
        val length=rate*2
        val pcm=ByteBuffer.allocate(44+length*2).order(ByteOrder.LITTLE_ENDIAN)
        fun tag(s:String){pcm.put(s.toByteArray(Charsets.US_ASCII))}
        tag("RIFF");pcm.putInt(pcm.capacity()-8);tag("WAVE");tag("fmt ");pcm.putInt(16);pcm.putShort(1);pcm.putShort(1)
        pcm.putInt(rate);pcm.putInt(rate*2);pcm.putShort(2);pcm.putShort(16);tag("data");pcm.putInt(2*length)
        repeat(length){i ->
            val ms=i*1000/rate
            val amount=if(ms in 500 until 680 || ms in 1200 until 1380) 20000 else 0
            pcm.putShort((sin(i*2*PI*400/rate)*amount).roundToInt().toShort())
        }
        val file=File.createTempFile("landmarks",".wav",context.cacheDir)
        try {
            file.writeBytes(pcm.array())
            val result=findAudioLandmarks(context,Clip(Uri.fromFile(file).toString(),2000),100)
            assertEquals(2,result.onsets.size)
            assertTrue(result.onsets[0] in 480L..520L)
            assertTrue(result.onsets[1] in 1180L..1220L)
            assertTrue(result.quiet.any {900L in it})
        } finally {file.delete()}
    }
}
