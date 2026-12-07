@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.test.platform.app.InstrumentationRegistry
import com.nexora.editing.AudioRack
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class AudioEditingTest {
    @Test fun extractedWaveRetainsTrimSpeedGainAndDetachedAlignment()=runBlocking {
        val instrument=InstrumentationRegistry.getInstrumentation()
        val context=instrument.targetContext
        val input=File.createTempFile("detach-",".mp4",context.cacheDir)
        val wave=File.createTempFile("edited-audio-",".wav",context.cacheDir)
        try {
            instrument.context.assets.open("timeline.mp4").use {src->input.outputStream().use {src.copyTo(it)}}
            val original=readClip(context,Uri.fromFile(input))
            val clip=original.copy(startMs=200,endMs=1700,style=original.style.copy(speed=1.5f,gain=.5f))
            val duration=extractClipWave(context,clip,wave)
            assertEquals(1000.0,duration.toDouble(),90.0)
            val wav=wave.readBytes()
            val header=ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("RIFF",String(wav,0,4,Charsets.US_ASCII))
            assertEquals(wav.size-44,header.getInt(40));assertEquals(16,header.getShort(34).toInt())
            assertTrue(header.getInt(24)>=8000 && header.getShort(22).toInt()>=1)
            val peak=(44 until wav.size-1 step 2).maxOf{abs(header.getShort(it).toInt())}/32768f
            val sourcePeak=readWaveform(context,original.source,200,1700).maxOrNull()!!
            assertTrue("Edited/source peaks $peak/$sourcePeak",peak/sourcePeak in .4f..0.65f)
            val prefix=original.copy(startMs=0,endMs=200,mute=true)
            val project=Project(title="Detach",clips=listOf(prefix,clip))
            val result=attachDetachedAudio(project,1,clip,Uri.fromFile(wave),duration)
            assertTrue(result.clips[1].mute);assertFalse(project.clips[1].mute)
            assertEquals(200L,result.audioTracks.single().offsetMs)
            assertTrue(runCatching {attachDetachedAudio(result,1,clip,Uri.fromFile(wave),duration)}.isFailure)
            val track=result.audioTracks.single().copy(rack=AudioRack(roomMix=.2f,gateDb=-50f,pitchSemitones=3f),
                gainKeys=listOf(AudioGainKey(20,.4f),AudioGainKey(400,.9f)),fadeInMs=50,fadeOutMs=40)
            val persisted=result.copy(audioTracks=listOf(track))
            val projects=Projects(context)
            assertEquals(persisted,projects.decodeLocal(projects.document(persisted)))
            val left=track.copy(endMs=300,fadeOutMs=0)
            val right=track.copy(startMs=300,offsetMs=track.offsetMs+300,fadeInMs=0)
            assertEquals(track,mergeAudioSlices(left,right))
            assertNull(mergeAudioSlices(left,right.copy(offsetMs=5000)))
            assertNull(mergeAudioSlices(left,right.copy(volume=.4f)))
            assertNull(mergeAudioSlices(left,right.copy(durationMs=right.durationMs+1000,endMs=right.durationMs+1000)))
        } finally {wave.delete();input.delete()}
        Unit
    }
    @Test fun sampledVolumeAutomationUsesSourceTimeAndClampsPcm() {
        val proc=TrackEnvelope(100,0,0,100,listOf(AudioGainKey(100,0f),AudioGainKey(200,2f)))
        proc.configure(AudioProcessor.AudioFormat(1000,1,C.ENCODING_PCM_16BIT));proc.flush()
        val input=ByteBuffer.allocateDirect(202).order(ByteOrder.nativeOrder())
        repeat(101){input.putShort(20000)};input.flip();proc.queueInput(input)
        val out=proc.output.order(ByteOrder.nativeOrder())
        assertEquals(0,out.getShort(0).toInt())
        assertEquals(20000,out.getShort(100).toInt())
        assertEquals(32767,out.getShort(200).toInt())
        proc.reset()
    }
}
