@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.transformer.*
import androidx.media3.transformer.Composition
import com.nexora.editing.Clip
import kotlinx.coroutines.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Writes the PCM after the same source-gain and time-remap processors used for timeline playback. */
private class WavRecorder(private val file:RandomAccessFile):BaseAudioProcessor(){
    var rate=0
    var channels=0
    var bytes=0L
    override fun onConfigure(format:AudioProcessor.AudioFormat):AudioProcessor.AudioFormat {
        if(format.encoding!=C.ENCODING_PCM_16BIT || format.channelCount !in 1..8)throw AudioProcessor.UnhandledAudioFormatException(format)
        check(bytes==0L || rate==format.sampleRate && channels==format.channelCount){"Audio format changed within the clip."}
        rate=format.sampleRate;channels=format.channelCount
        return format
    }
    override fun queueInput(inputBuffer:ByteBuffer) {
        val length=inputBuffer.remaining()
        if(length==0)return
        require(bytes+length<=0xffff_ffffL-36){"The clip exceeds the WAV format size limit."}
        val pcm=inputBuffer.duplicate()
        while(pcm.hasRemaining())file.channel.write(pcm)
        bytes+=length
        val out=replaceOutputBuffer(length);out.put(inputBuffer);out.flip()
    }
    fun finish():Long{
        require(bytes>0 && channels>0 && rate>0){"No readable audio samples in the clip."}
        val header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt((bytes+36).toInt()).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(channels.toShort()).putInt(rate).putInt(rate*channels*2)
            .putShort((channels*2).toShort()).putShort(16).put("data".toByteArray()).putInt(bytes.toInt())
        file.seek(0);file.write(header.array())
        return ((bytes*1000)/(2L*rate*channels)).coerceAtLeast(1)
    }
}

internal suspend fun extractClipWave(context:Context,clip:Clip,destination:File):Long=withContext(Dispatchers.IO) {
    require(clip.hasAudio && clip.imageMime==null){"This clip has no audio track."}
    val temp=File.createTempFile("audio-transfer-",".m4a",context.cacheDir)
    var complete=false
    try {
        val duration=RandomAccessFile(destination,"rw").use {out->
            out.setLength(0);out.seek(44)
            val recorder=WavRecorder(out)
            withContext(Dispatchers.Main.immediate){
                var transformer:Transformer?=null
                try {
                    suspendCancellableCoroutine<Unit>{continuation->
                        val effects=clip.remappedEffects(audioRemoved=false).audioProcessors.toList()+recorder
                        val item=EditedMediaItem.Builder(clip.mediaItem()).setDurationUs(clip.durationMs*1000)
                            .setRemoveVideo(true).setEffects(Effects(effects,emptyList())).build()
                        val engine=Transformer.Builder(context).setAudioMimeType(MimeTypes.AUDIO_AAC)
                            .addListener(object:Transformer.Listener{
                                override fun onCompleted(composition:Composition,exportResult:ExportResult){
                                    if(continuation.isActive)continuation.resume(Unit)
                                }
                                override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){
                                    if(continuation.isActive)continuation.resumeWithException(exportException)
                                }
                            }).build()
                        transformer=engine
                        engine.start(item,temp.absolutePath)
                    }
                }finally {transformer?.cancel()}
            }
            recorder.finish()
        }
        complete=true;duration
    }finally{temp.delete();if(!complete)destination.delete()}
}

internal fun mergeAudioSlices(left:AudioTrack,right:AudioTrack):AudioTrack? {
    if(left.source!=right.source || left.durationMs!=right.durationMs || left.endMs!=right.startMs || left.offsetMs+(left.endMs-left.startMs)!=right.offsetMs ||
        left.fadeOutMs!=0L || right.fadeInMs!=0L)return null
    val expected=left.copy(startMs=right.startMs,endMs=right.endMs,offsetMs=right.offsetMs,fadeInMs=0,fadeOutMs=right.fadeOutMs)
    if(expected!=right)return null
    return left.copy(endMs=right.endMs,fadeOutMs=right.fadeOutMs)
}

internal fun attachDetachedAudio(project:Project,index:Int,original:Clip,source:Uri,duration:Long):Project {
    require(project.clips.getOrNull(index)==original && !original.mute && original.hasAudio && project.audioTracks.size<4){
        "The clip or audio tracks changed. Detach again from the current timeline."
    }
    val offset=project.clips.take(index).sumOf{it.lengthMs}
    val track=AudioTrack(source.toString(),"Clip ${index+1} audio",duration,offsetMs=offset)
    return project.copy(clips=project.clips.mapIndexed {i,clip->if(i==index)clip.copy(mute=true) else clip},audioTracks=project.audioTracks+track)
}

@Composable
internal fun ClipAudioActions(project:Project,index:Int,current:()->Project,commit:(Project)->Unit,report:(String)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val clip=project.clips[index]
    val getProject by rememberUpdatedState(current)
    val commitNow by rememberUpdatedState(commit)
    var busy by remember {mutableStateOf(false)}
    var job by remember {mutableStateOf<Job?>(null)}
    var selected by remember {mutableStateOf<Clip?>(null)}
    var replacing by remember {mutableStateOf<Clip?>(null)}
    val replacement=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        val source=replacing;replacing=null
        if(uri!=null && source!=null){
            busy=true
            job=scope.launch {
                try {
                    val imported=withContext(Dispatchers.IO){importAudio(context,uri)}
                    val live=getProject()
                    require(live.id==project.id && live.clips.getOrNull(index)==source && live.audioTracks.size<4){"The selected clip changed."}
                    val track=imported.copy(endMs=minOf(imported.durationMs,source.lengthMs),offsetMs=live.clips.take(index).sumOf{it.lengthMs})
                    commitNow(live.copy(clips=live.clips.mapIndexed{i,c->if(i==index)c.copy(mute=true)else c},audioTracks=live.audioTracks+track))
                    report("Replacement audio added")
                }catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Could not replace clip audio")}
                finally{busy=false}
            }
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")){uri->
        val source=selected;selected=null
        if(uri!=null && source!=null){
            busy=true
            job=scope.launch {
                var pending:File?=null
                try{
                    val temp=File.createTempFile("clip-wave-",".wav",context.cacheDir).also{pending=it}
                    extractClipWave(context,source,temp)
                    withContext(Dispatchers.IO){
                        requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).use{out->
                            temp.inputStream().use {input->
                                val buffer=ByteArray(65536)
                                while(true){ensureActive();val n=input.read(buffer);if(n<0)break;out.write(buffer,0,n)}
                            }
                        }
                    }
                    report("WAV saved")
                }catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Audio extraction failed")}
                finally{pending?.delete();busy=false}
            }
        }
    }
    VideoActions{
        OutlinedButton(enabled=!busy && clip.hasAudio && !clip.mute && project.audioTracks.size<4,onClick={
            busy=true
            job=scope.launch{
                var pending:File?=null
                try{
                    val dir=File(context.filesDir,"detached-audio").apply{mkdirs()}
                    val wav=File.createTempFile("track-",".wav",dir).also{pending=it}
                    val duration=extractClipWave(context,clip,wav)
                    val live=getProject()
                    require(live.id==project.id){"The active project changed."}
                    commitNow(attachDetachedAudio(live,index,clip,Uri.fromFile(wav),duration))
                    pending=null;report("Clip audio detached")
                }catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Unable to detach audio")}
                finally{pending?.delete();busy=false}
            }
        }){Text("Detach clip audio")}
        TextButton(enabled=!busy && clip.hasAudio,onClick={selected=clip;picker.launch("clip-${index+1}.wav")}){Text("Export clip WAV")}
        TextButton(enabled=!busy && project.audioTracks.size<4,onClick={replacing=clip;replacement.launch(arrayOf("audio/*","video/*"))}){Text("Replace clip audio")}
        if(busy)TextButton(onClick={job?.cancel()}){Text("Cancel extraction")}
    }
}
