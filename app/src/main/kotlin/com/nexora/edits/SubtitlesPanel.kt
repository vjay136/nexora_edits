@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.graphics.Color
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.BackgroundColorSpan
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.OverlaySettings
import androidx.media3.effect.*
import com.nexora.editing.*
import kotlinx.coroutines.*

internal fun Clip.captionEffect():OverlayEffect {
    val cues=style.subtitles
    val texts=cues.associateWith {cue->SpannableString(cue.text).apply {
        setSpan(ForegroundColorSpan(Color.WHITE),0,length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(BackgroundColorSpan(0xc0000000.toInt()),0,length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }}
    val blank=SpannableString(" ")
    val position=StaticOverlaySettings.Builder().setBackgroundFrameAnchor(0f,-.82f).setOverlayFrameAnchor(0f,-1f).build()
    return OverlayEffect(listOf(object:TextOverlay(){
        override fun getText(presentationTimeUs:Long):SpannableString {
            val t=startMs+presentationTimeUs/1000
            return cues.lastOrNull {t>=it.start && t<it.end}?.let {texts[it]} ?: blank
        }
        override fun getOverlaySettings(presentationTimeUs:Long):OverlaySettings=position
    }))
}

@Composable
internal fun SubtitlesPanel(clip:Clip,cursor:()->Long,change:(List<Subtitle>)->Unit,report:(String)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val cues=clip.style.subtitles
    var text by remember {mutableStateOf("")}
    var selected by remember(clip.source){mutableStateOf<Subtitle?>(null)}
    val load=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            try{
                val parsed=withContext(Dispatchers.IO){
                    requireNotNull(context.contentResolver.openInputStream(uri)).bufferedReader().use {reader->
                        val buf=CharArray(4096)
                        val raw=buildString {while(true){val n=reader.read(buf);if(n<0)break;require(length+n<=512000);append(buf,0,n)}}
                        SubRip.read(raw)
                    }
                }
                require(parsed.all {it.start<clip.durationMs}){"A caption starts after the end of this source."}
                change(parsed.map {it.copy(end=minOf(it.end,clip.durationMs))});selected=null
            }catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Invalid subtitle file")}
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/x-subrip")){uri->
        if(uri!=null)scope.launch {
            try{withContext(Dispatchers.IO){requireNotNull(context.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use {it.write(SubRip.write(cues))}}}
            catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Unable to save subtitles")}
        }
    }
    Text("Source captions · ${cues.size}",style=MaterialTheme.typography.titleMedium)
    EditorActions {OutlinedButton({load.launch(arrayOf("*/*"))}){Text("Import SRT")};TextButton({save.launch("captions.srt")},enabled=cues.isNotEmpty()){Text("Save SRT")}}
    key(clip.source,clip.startMs,clip.endMs){CaptionAssistant(clip,cursor,change,report)}
    OutlinedTextField(text,{text=it.take(500)},label={Text("Caption text")})
    EditorActions {
        Button({
            val start=clip.sourceTime(cursor()).coerceAtMost(clip.endMs-1)
            val cue=selected?.copy(text=text) ?: Subtitle(start,minOf(clip.endMs,start+2000),text)
            change((cues.filter {it!=selected}+cue).sortedBy {it.start});selected=null;text=""
        },enabled=text.isNotBlank() && (selected!=null || cues.size<1200)){Text(if(selected==null)"Add at playhead" else "Save caption")}
        if(selected!=null)TextButton({change(cues.filter {it!=selected});selected=null;text=""}){Text("Remove caption")}
    }
    EditorActions {cues.forEach {cue->FilterChip(selected==cue,{selected=cue;text=cue.text},{Text("${cue.start} ms · ${cue.text.take(18)}")})}}
}
