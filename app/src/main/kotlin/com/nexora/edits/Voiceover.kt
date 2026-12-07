package com.nexora.edits

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.File

private class VoiceTake(val recorder: MediaRecorder, val file: File, val start: Long) {
    fun discard() { runCatching {recorder.stop()};recorder.release();file.delete() }
}

@Composable
internal fun VoiceoverControls(enabled: Boolean, pausePlayback: ()->Unit, append: (AudioTrack)->Unit, report: (String)->Unit) {
    val context=LocalContext.current
    var take by remember {mutableStateOf<VoiceTake?>(null)}
    val latestAppend by rememberUpdatedState(append)
    val latestEnabled by rememberUpdatedState(enabled)
    fun begin() {
        if(take!=null || !latestEnabled) return
        pausePlayback()
        val directory=File(context.filesDir,"voiceovers").apply {mkdirs()}
        val file=File.createTempFile("voice-", ".m4a",directory)
        val recorder=MediaRecorder()
        try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(44100)
            recorder.setAudioEncodingBitRate(96000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare();recorder.start()
            take=VoiceTake(recorder,file,SystemClock.elapsedRealtime())
        } catch(e: Exception){recorder.release();file.delete();report(e.message ?: "Microphone unavailable")}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if(it) begin() else report("Microphone permission is required to record a voiceover.")
    }
    DisposableEffect(Unit) {
        val owner=context as? androidx.lifecycle.LifecycleOwner
        val observer=object:androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner){take?.discard();take=null}
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose {owner?.lifecycle?.removeObserver(observer);take?.discard();take=null}
    }
    val active=take
    if(active==null) {
        OutlinedButton({
            if(context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) begin()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        },enabled=enabled){Text("Record voiceover")}
    } else {
        var seconds by remember(active){mutableLongStateOf(0L)}
        LaunchedEffect(active){while(true){seconds=(SystemClock.elapsedRealtime()-active.start)/1000;kotlinx.coroutines.delay(250)}}
        Text("Recording · ${seconds}s")
        EditorActions {
            Button({
                take=null
                try {
                    try {active.recorder.stop()} finally {active.recorder.release()}
                    val reader=MediaMetadataRetriever()
                    val duration=try{reader.setDataSource(active.file.absolutePath);requireNotNull(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull())}
                        finally {reader.release()}
                    latestAppend(AudioTrack(Uri.fromFile(active.file).toString(),"Voiceover",duration))
                } catch(e:Exception){active.file.delete();report("Could not save the voiceover. Record a longer take and try again.")}
            }){Text("Use recording")}
            TextButton({take=null;active.discard()}){Text("Discard recording")}
        }
    }
}
