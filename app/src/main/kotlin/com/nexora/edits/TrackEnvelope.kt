@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import androidx.compose.runtime.*
import androidx.compose.material3.*
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer

internal class TrackEnvelope(private val length:Long,private val attack:Long,private val release:Long):BaseAudioProcessor(){
    private var frame=0L
    override fun onConfigure(inputAudioFormat:AudioProcessor.AudioFormat):AudioProcessor.AudioFormat {
        if(inputAudioFormat.encoding!=C.ENCODING_PCM_16BIT)throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }
    override fun onFlush(){frame=0}
    override fun queueInput(inputBuffer:ByteBuffer){
        val output=replaceOutputBuffer(inputBuffer.remaining())
        val channels=inputAudioFormat.channelCount
        while(inputBuffer.remaining()>=2*channels){
            val ms=1000.0*frame/inputAudioFormat.sampleRate
            val a=if(attack>0)ms/attack else 1.0
            val r=if(release>0)(length-ms)/release else 1.0
            val gain=minOf(a,r,1.0).coerceAtLeast(0.0)
            repeat(channels){output.putShort((inputBuffer.short*gain).toInt().toShort())}
            frame++
        }
        output.flip()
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
