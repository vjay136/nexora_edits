package com.nexora.edits

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nexora.editing.Clip
import kotlinx.coroutines.*
import kotlin.math.*

internal data class AudioLandmarks(val onsets:List<Long>,val quiet:List<LongRange>)

internal suspend fun findAudioLandmarks(context:Context,clip:Clip,start:Long):AudioLandmarks {
    val duration=minOf(60_000L,clip.endMs-start)
    require(start>=clip.startMs && duration>0)
    val levels=DoubleArray(((duration+19)/20).toInt())
    val counts=IntArray(levels.size)
    decodeAudioSamples(context,clip.source,start,start+duration,4) { us,_,peak ->
        val bin=(us/20000).toInt()
        levels[bin]+=(peak*peak).toDouble()
        counts[bin]++
    }
    require(counts.any {it>0}) { "No audio samples in the selection" }
    for(i in levels.indices) levels[i]=sqrt(levels[i]/counts[i].coerceAtLeast(1))
    val beats=mutableListOf<Long>()
    val quiet=mutableListOf<LongRange>()
    var quietStart=-1
    var average=levels.first()
    for(i in levels.indices) {
        val level=levels[i]
        val time=start+i*20L
        if(i>0 && level>.035 && level>average*1.7+.015 && level>levels[i-1]*1.18 && time-(beats.lastOrNull() ?: -1000L)>=160) beats+=time
        average=.86*average+.14*level
        if(level<.012 && quietStart<0) quietStart=i
        if(quietStart>=0 && (level>=.012 || i==levels.lastIndex)) {
            val until=if(level>=.012)time else start+duration
            val from=start+quietStart*20L
            if(until-from>=300) quiet+=from until until
            quietStart=-1
        }
    }
    return AudioLandmarks(beats,quiet)
}

@Composable
internal fun AudioLandmarkPanel(clip:Clip,cursor:()->Long,capacity:Int,mark:(List<Long>)->Unit,split:(List<Long>)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var result by remember(clip){mutableStateOf<AudioLandmarks?>(null)}
    var error by remember(clip){mutableStateOf<String?>(null)}
    var job by remember(clip){mutableStateOf<Job?>(null)}
    DisposableEffect(clip){onDispose {job?.cancel()}}
    OutlinedButton(enabled=clip.hasAudio,onClick={
        if(job!=null){job?.cancel();job=null}
        else {
            val start=clip.sourceTime(cursor()).coerceIn(clip.startMs,clip.endMs-1)
            job=scope.launch {
                try {error=null;result=findAudioLandmarks(context,clip,start)}
                catch(e:CancellationException){throw e}
                catch(e:Exception){error=e.message ?: "Could not analyze audio"}
                finally {job=null}
            }
        }
    }) {Text(if(job==null)"Find beats and silence" else "Cancel analysis")}
    error?.let { Text(it) }
    result?.let { landmarks ->
        Text("${landmarks.onsets.size} beat candidates · ${landmarks.quiet.size} quiet intervals in up to 60 seconds")
        val cuts=landmarks.onsets.filter {it>=clip.startMs+100 && it<=clip.endMs-100}
        WrapActions {
            val beats=(clip.style.markers+landmarks.onsets).distinct().sorted()
            OutlinedButton(enabled=landmarks.onsets.isNotEmpty() && beats.size<=128,onClick={mark(beats)}){Text("Mark beats")}
            val bounds=(clip.style.markers+landmarks.quiet.flatMap {listOf(it.first,it.last+1)}).distinct().sorted()
            OutlinedButton(enabled=landmarks.quiet.isNotEmpty() && bounds.size<=128,onClick={mark(bounds)}){Text("Mark silence")}
            OutlinedButton(enabled=cuts.isNotEmpty() && cuts.size<=capacity,onClick={split(cuts)}){Text("Split on beats")}
        }
    }
}
