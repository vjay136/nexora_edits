package com.nexora.edits

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nexora.editing.Clip
import com.nexora.editing.Subtitle
import kotlinx.coroutines.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

internal suspend fun captionAudio(context:Context,source:String,start:Long,end:Long):ByteArray=withContext(Dispatchers.IO) {
    require(start>=0 && end>start && end<=Long.MAX_VALUE/1000 && end-start<=15_000L)
    val rate=16_000
    val count=((end-start)*rate/1000).toInt()
    val sums=FloatArray(count)
    val counts=IntArray(count)
    decodeAudioSamples(context,source,start,end,1) { us,mono,_ ->
        val index=(us*rate/1_000_000).toInt()
        sums[index]+=mono
        counts[index]++
    }
    check(counts.any { it>0 }) { "This selection contains no decodable audio." }
    val bytes=ByteBuffer.allocate(44+2*count).order(ByteOrder.LITTLE_ENDIAN)
    fun tag(value:String){ bytes.put(value.toByteArray(Charsets.US_ASCII)) }
    tag("RIFF");bytes.putInt(bytes.capacity()-8);tag("WAVE");tag("fmt ");bytes.putInt(16)
    bytes.putShort(1);bytes.putShort(1);bytes.putInt(rate);bytes.putInt(rate*2);bytes.putShort(2);bytes.putShort(16)
    tag("data");bytes.putInt(2*count)
    var previous=0f
    var missing=0
    for(i in 0 until count) {
        if(counts[i]>0){previous=sums[i]/counts[i];missing=0}else{missing++}
        // Fill sub-sample gaps for input rates below 16 kHz. Longer gaps are timeline silence.
        val value=if(missing<=2)previous else 0f
        bytes.putShort((value.coerceIn(-1f,1f)*32767).roundToInt().toShort())
    }
    bytes.array()
}

internal fun replaceCaptionRange(existing:List<Subtitle>,start:Long,end:Long,replacement:List<Subtitle>,
    observed:List<Subtitle> = existing):List<Subtitle> {
    fun overlaps(cue:Subtitle) = cue.start<end && cue.end>start
    require(existing.filter(::overlaps)==observed.filter(::overlaps)) {
        "Captions in this selection changed. Transcribe again to review the latest edit."
    }
    require(replacement.all { it.start>=start && it.end<=end })
    val result=buildList {
        for(cue in existing) {
            if(cue.end<=start || cue.start>=end) add(cue)
            else {
                if(cue.start<start) add(cue.copy(end=start))
                if(cue.end>end) add(cue.copy(start=end))
            }
        }
        addAll(replacement)
    }.sortedBy { it.start }
    require(result.size<=1200) { "This project supports up to 1,200 captions per clip." }
    return result
}

@Composable
internal fun CaptionAssistant(clip:Clip,cursor:()->Long,change:(List<Subtitle>)->Unit,report:(String)->Unit) {
    val context=LocalContext.current
    val cloud=remember(context){Cloud(context)}
    val scope=rememberCoroutineScope()
    val cues by rememberUpdatedState(clip.style.subtitles)
    val applyChange by rememberUpdatedState(change)
    var observed by remember {mutableStateOf(emptyList<Subtitle>())}
    var start by remember {mutableLongStateOf(0)}
    var end by remember {mutableLongStateOf(0)}
    var confirm by remember {mutableStateOf(false)}
    var busy by remember {mutableStateOf(false)}
    var proposed by remember {mutableStateOf<List<Subtitle>?>(null)}
    OutlinedButton(enabled=clip.hasAudio && !busy,onClick={
        if(cloud.session==null)report("Sign in to transcribe audio.")
        else {
            start=clip.sourceTime(cursor()).coerceIn(clip.startMs,clip.endMs-1)
            end=minOf(clip.endMs,start+15_000)
            confirm=true
        }
    }) {Text(if(busy)"Transcribing audio…" else "Transcribe from playhead")}
    if(confirm)AlertDialog(onDismissRequest={confirm=false},title={Text("Transcribe selected audio?")},
        text={Text("Send ${(end-start)/1000f} seconds of source audio to the configured Gemini provider. You can review the captions before applying them.")},
        confirmButton={TextButton(onClick={
            confirm=false;busy=true;observed=cues.toList()
            scope.launch {
                try {
                    val audio=captionAudio(context,clip.source,start,end)
                    val rows=cloud.transcribe(audio)
                    val verified=List(rows.length()){i->
                        val row=rows.getJSONObject(i)
                        Subtitle(start+row.getLong("startMs"),start+row.getLong("endMs"),row.getString("text"))
                    }
                    require(verified.size<=60 && verified.all {it.start>=start && it.end<=end})
                    if(verified.isEmpty())report("No speech detected in this selection.") else proposed=verified
                } catch(e:CancellationException){throw e}
                catch(e:Exception){report(e.message ?: "Unable to transcribe audio")}
                finally{busy=false}
            }
        }){Text("Send audio")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
    proposed?.let { selected ->
        AlertDialog(onDismissRequest={proposed=null},title={Text("Review captions")},
            text={Column(Modifier.verticalScroll(rememberScrollState())) {
                selected.forEach {Text("${it.start}–${it.end} ms · ${it.text}")}
            }},confirmButton={TextButton(onClick={
                try{applyChange(replaceCaptionRange(cues,start,end,selected,observed))}
                catch(e:IllegalArgumentException){report(e.message ?: "Unable to apply captions")}
                finally{proposed=null}
            }){Text("Replace captions in selection")}},dismissButton={TextButton(onClick={proposed=null}){Text("Discard")}})
    }
}
