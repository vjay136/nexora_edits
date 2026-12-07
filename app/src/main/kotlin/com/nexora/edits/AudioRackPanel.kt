@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.*
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import com.nexora.editing.*
import org.json.JSONObject
import java.nio.ByteBuffer
import kotlin.math.roundToInt

internal fun AudioRack.encode()=JSONObject().put("bass",bassDb.toDouble()).put("treble",trebleDb.toDouble()).put("threshold",thresholdDb.toDouble())
    .put("ratio",ratio.toDouble()).put("echo",echoMs).put("mix",echoMix.toDouble()).put("ceiling",ceilingDb.toDouble())
    .put("room",roomMix.toDouble()).put("gate",gateDb.toDouble()).put("pitch",pitchSemitones.toDouble())
internal fun readRack(o:JSONObject?):AudioRack {
    if(o==null)return AudioRack()
    fun n(key:String,default:Double=0.0)=o.optDouble(key,default).toFloat()
    return AudioRack(n("bass"),n("treble"),n("threshold"),n("ratio",1.0),o.optInt("echo"),n("mix"),n("ceiling"),
        n("room"),n("gate",-90.0),n("pitch"))
}
internal class RackProcessor(private val rack:AudioRack):BaseAudioProcessor(){
    private lateinit var strip:AudioChannelStrip
    private lateinit var frame:FloatArray
    override fun onConfigure(inputAudioFormat:AudioProcessor.AudioFormat):AudioProcessor.AudioFormat {
        if(inputAudioFormat.encoding!=C.ENCODING_PCM_16BIT)throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }
    override fun onFlush(){
        if(inputAudioFormat.channelCount<=0)return
        strip=AudioChannelStrip(rack,inputAudioFormat.sampleRate,inputAudioFormat.channelCount)
        frame=FloatArray(inputAudioFormat.channelCount)
    }
    override fun queueInput(inputBuffer:ByteBuffer){
        val out=replaceOutputBuffer(inputBuffer.remaining())
        while(inputBuffer.remaining()>=2*frame.size){
            for(ch in frame.indices)frame[ch]=inputBuffer.short/32768f
            strip.process(frame)
            for(sample in frame)out.putShort((sample*32768f).roundToInt().coerceIn(-32768,32767).toShort())
        }
        out.flip()
    }
}

@Composable
internal fun AudioRackPanel(value:AudioRack,save:(AudioRack)->Unit){
    var open by remember {mutableStateOf(false)}
    OutlinedButton({open=!open},modifier=Modifier.fillMaxWidth()){
        Icon(painterResource(R.drawable.studio_audio), null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(if(open)"Close effects" else "Audio effects")
    }
    if(open){
        var page by remember { mutableStateOf("Tone") }
        VideoActions {
            listOf("Tone", "Dynamics", "Space").forEach { name ->
                FilterChip(page == name, { page = name }, { Text(name) })
            }
        }
        if (page == "Tone") {
        LayerSlider("Pitch (semitones)",value.pitchSemitones,-12f..12f){save(value.copy(pitchSemitones=it))}
        LayerSlider("Bass (dB)",value.bassDb,-12f..12f){save(value.copy(bassDb=it))}
        LayerSlider("Treble (dB)",value.trebleDb,-12f..12f){save(value.copy(trebleDb=it))}
        }
        if (page == "Dynamics") {
        LayerSlider("Noise gate (dBFS)",value.gateDb,-90f..-18f){save(value.copy(gateDb=it))}
        LayerSlider("Peak ceiling (dBFS)",value.ceilingDb,-18f..0f){save(value.copy(ceilingDb=it))}
        LayerSlider("Compressor threshold (dB)",value.thresholdDb,-48f..0f){save(value.copy(thresholdDb=it))}
        LayerSlider("Compression ratio",value.ratio,1f..12f){save(value.copy(ratio=it))}
        }
        if (page == "Space") {
        LayerSlider("Echo delay (ms)",value.echoMs.toFloat(),0f..1000f){save(value.copy(echoMs=it.roundToInt()))}
        LayerSlider("Echo mix",value.echoMix,0f..0.8f){save(value.copy(echoMix=it))}
        LayerSlider("Room reverb",value.roomMix,0f..0.8f){save(value.copy(roomMix=it))}
        }
        TextButton({save(value.copy(bassDb=-3f,trebleDb=3f,thresholdDb=-12f,ratio=3f,gateDb=-48f,ceilingDb=-1f))}){
            Text("Speech clarity preset")
        }

        TextButton({save(AudioRack())},enabled=value!=AudioRack()){Text("Reset audio effects")}
    }
}
