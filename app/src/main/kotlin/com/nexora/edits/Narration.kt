package com.nexora.edits

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.*
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private suspend fun synthesizeVoice(context:Context,text:String,lang:Locale,rate:Float):AudioTrack=withContext(Dispatchers.Main.immediate){
    val init=CompletableDeferred<Int>()
    val engine=TextToSpeech(context.applicationContext){init.complete(it)}
    val dir=File(context.filesDir,"voiceovers").apply{mkdirs()}
    val file=File.createTempFile("narration-",".wav",dir)
    var saved=false
    try {
        val result=withTimeout(8000){init.await()}
        require(result==TextToSpeech.SUCCESS){"A local speech engine is unavailable."}
        val voice=engine.voices.orEmpty().filter{ it.locale.language==lang.language && !it.isNetworkConnectionRequired &&
            it.features.orEmpty().none {f->f=="notInstalled"} }.maxByOrNull {it.quality}
        require(voice!=null){"Install an offline voice for ${lang.displayLanguage} in Android speech settings."}
        require(engine.setVoice(voice)==TextToSpeech.SUCCESS && engine.setSpeechRate(rate)==TextToSpeech.SUCCESS)
        withTimeout(90000){
            suspendCancellableCoroutine<Unit>{cont->
                val token=UUID.randomUUID().toString()
                engine.setOnUtteranceProgressListener(object:UtteranceProgressListener(){
                    override fun onStart(utteranceId:String?){}
                    override fun onDone(utteranceId:String?){if(utteranceId==token && cont.isActive)cont.resume(Unit)}
                    @Deprecated("Android speech callback")
                    override fun onError(utteranceId:String?){if(utteranceId==token && cont.isActive)cont.resumeWithException(IllegalStateException("Speech synthesis failed"))}
                })
                if(engine.synthesizeToFile(text,Bundle(),file,token)!=TextToSpeech.SUCCESS && cont.isActive)
                    cont.resumeWithException(IllegalStateException("Speech engine rejected the narration"))
            }
        }
        val duration=withContext(Dispatchers.IO){
            val reader=MediaMetadataRetriever()
            try{reader.setDataSource(file.absolutePath);requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull())}
            finally{reader.release()}
        }
        AudioTrack(android.net.Uri.fromFile(file).toString(),"Narration · "+text.take(24),duration).also {saved=true}
    } finally {engine.stop();engine.shutdown();if(!saved)file.delete()}
}

@Composable
internal fun NarrationControls(enabled:Boolean,append:(AudioTrack)->Unit,report:(String)->Unit){
    var open by rememberSaveable{mutableStateOf(false)}
    var script by rememberSaveable{mutableStateOf("")}
    var language by rememberSaveable{mutableStateOf(Locale.getDefault().toLanguageTag())}
    var rate by rememberSaveable{mutableFloatStateOf(1f)}
    var busy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    val context=LocalContext.current
    val latest by rememberUpdatedState(append)
    OutlinedButton({open=!open},enabled=enabled && !busy){Text("Text to speech")}
    if(open){
        OutlinedTextField(script,{script=it.take(2000)},label={Text("Narration script")},enabled=!busy)
        EditorActions {listOf(Locale.getDefault().toLanguageTag(),"en-US","hi-IN","es-ES","fr-FR").distinct().forEach {tag->
            FilterChip(language==tag,{language=tag},{Text(Locale.forLanguageTag(tag).displayLanguage)},enabled=!busy)
        }}
        EditorActions {listOf(.75f,1f,1.25f).forEach {n->FilterChip(rate==n,{rate=n},{Text("${n}×")},enabled=!busy)}}
        Button({
            busy=true
            scope.launch {
                try {latest(synthesizeVoice(context,script.trim(),Locale.forLanguageTag(language),rate));open=false}
                catch(e:TimeoutCancellationException){report("The local speech engine timed out.")}
                catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Narration failed")}finally{busy=false}
            }
        },enabled=enabled && !busy && script.isNotBlank()){Text(if(busy)"Creating narration…" else "Create audio track")}
    }
}
