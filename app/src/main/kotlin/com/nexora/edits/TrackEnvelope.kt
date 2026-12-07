@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

internal data class AudioGainKey(val sourceMs:Long,val gain:Float)

internal class TrackEnvelope(private val length:Long,private val attack:Long,private val release:Long,
    private val startMs:Long=0,private val keys:List<AudioGainKey> = emptyList()):BaseAudioProcessor(){
    private var frame=0L
    private var segment=0
    override fun onConfigure(inputAudioFormat:AudioProcessor.AudioFormat):AudioProcessor.AudioFormat {
        if(inputAudioFormat.encoding!=C.ENCODING_PCM_16BIT)throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }
    override fun onFlush(){frame=0;segment=0}
    private fun automation(time:Double):Double {
        if(keys.isEmpty())return 1.0
        while(segment<keys.lastIndex && keys[segment+1].sourceMs<=time)segment++
        val a=keys[segment];val b=keys.getOrNull(segment+1)
        if(b==null || time<=a.sourceMs)return a.gain.toDouble()
        return a.gain+(b.gain-a.gain)*(time-a.sourceMs)/(b.sourceMs-a.sourceMs)
    }
    override fun queueInput(inputBuffer:ByteBuffer){
        val output=replaceOutputBuffer(inputBuffer.remaining())
        val channels=inputAudioFormat.channelCount
        while(inputBuffer.remaining()>=2*channels){
            val ms=1000.0*frame/inputAudioFormat.sampleRate
            val a=if(attack>0)ms/attack else 1.0
            val r=if(release>0)(length-ms)/release else 1.0
            val gain=minOf(a,r,1.0).coerceAtLeast(0.0)*automation(startMs+ms)
            repeat(channels){output.putShort((inputBuffer.short*gain).toInt().coerceIn(-32768,32767).toShort())}
            frame++
        }
        output.flip()
    }
}

@Composable
internal fun TrackAutomation(track:AudioTrack,playhead:()->Long,change:(AudioTrack)->Unit,report:(String)->Unit){
    var open by remember{mutableStateOf(false)}
    var level by remember{mutableFloatStateOf(1f)}
    TextButton(onClick={open=!open}){Text(if(open)"Close volume automation" else "Volume automation")}
    if(!open)return
    LayerSlider("Keyframe gain",level,0f..2f){level=it}
    TextButton(onClick={
        val at=track.startMs+(playhead()-track.offsetMs)
        if(at !in track.startMs until track.endMs)report("Place the playhead inside the audio track.")
        else if(track.gainKeys.size==64 && track.gainKeys.none{it.sourceMs==at})report("This track has 64 gain keys.")
        else change(track.copy(gainKeys=(track.gainKeys.filter{it.sourceMs!=at}+AudioGainKey(at,level)).sortedBy{it.sourceMs}))
    }){Text("Set gain at playhead")}
    track.gainKeys.filter{it.sourceMs in track.startMs until track.endMs}.forEach{key->
        TextButton(onClick={change(track.copy(gainKeys=track.gainKeys-key))}){
            Text("Remove ${(key.gain*100).toInt()}% key at ${key.sourceMs-track.startMs+track.offsetMs} ms")
        }
    }
}

@Composable
internal fun AudioTimingControls(track:AudioTrack,timeline:Long,change:(AudioTrack)->Unit){
    var open by remember {mutableStateOf(false)}
    TextButton({open=!open}){Text(if(open)"Close timing" else "Edit track timing")}
    if(open){
        fun range(low:Long,high:Long)=low.toFloat()..maxOf(low+1,high).toFloat()
        LayerSlider("Timeline offset (ms)",track.offsetMs.toFloat(),range(0,timeline-1)){change(track.copy(offsetMs=it.toLong()))}
        LayerSlider("Trim end (ms)",track.endMs.toFloat(),range(track.startMs+1,track.durationMs)){change(track.copy(endMs=it.toLong().coerceIn(track.startMs+1,track.durationMs)))}
        val maxFade=(track.endMs-track.startMs).coerceAtLeast(1)
        LayerSlider("Fade in (ms)",track.fadeInMs.coerceAtMost(maxFade).toFloat(),range(0,maxFade)){change(track.copy(fadeInMs=it.toLong()))}
        LayerSlider("Fade out (ms)",track.fadeOutMs.coerceAtMost(maxFade).toFloat(),range(0,maxFade)){change(track.copy(fadeOutMs=it.toLong()))}
    }
}
