package com.nexora.edits

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private fun inspectMedia(context:Context,source:String):String {
    val uri=Uri.parse(source)
    val lines=mutableListOf<String>()
    val res=context.contentResolver
    val file=if(uri.scheme=="file")uri.path?.let {java.io.File(it)} else null
    if(file!=null)lines+=file.name+" · "+android.text.format.Formatter.formatShortFileSize(context,file.length())
    else res.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE),null,null,null)?.use {r->
        if(r.moveToFirst())lines+=r.getString(0)+(if(!r.isNull(1))" · "+android.text.format.Formatter.formatShortFileSize(context,r.getLong(1)) else "")
    }
    val mime=res.getType(uri).orEmpty()
    val info=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    if(!mime.startsWith("video/") && !mime.startsWith("audio/")){
        runCatching {res.openInputStream(uri)?.use {BitmapFactory.decodeStream(it,null,info)}}
        if(info.outWidth>0){lines+="${info.outMimeType} · ${info.outWidth} × ${info.outHeight}";return lines.joinToString("\n")}
    }
    val extractor=MediaExtractor()
    try{
        extractor.setDataSource(context,uri,null)
        for(i in 0 until extractor.trackCount){
            val f=extractor.getTrackFormat(i)
            val data=mutableListOf(f.getString(MediaFormat.KEY_MIME) ?: "Track ${i+1}")
            if(f.containsKey(MediaFormat.KEY_WIDTH) && f.containsKey(MediaFormat.KEY_HEIGHT))data+="${f.getInteger(MediaFormat.KEY_WIDTH)} × ${f.getInteger(MediaFormat.KEY_HEIGHT)}"
            if(f.containsKey(MediaFormat.KEY_FRAME_RATE))data+=runCatching {"${f.getInteger(MediaFormat.KEY_FRAME_RATE)} fps"}.getOrElse{"${f.getFloat(MediaFormat.KEY_FRAME_RATE)} fps"}
            if(f.containsKey(MediaFormat.KEY_SAMPLE_RATE))data+="${f.getInteger(MediaFormat.KEY_SAMPLE_RATE)} Hz"
            if(f.containsKey(MediaFormat.KEY_CHANNEL_COUNT))data+="${f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)} ch"
            if(f.containsKey(MediaFormat.KEY_DURATION))data+="%.2f s".format(f.getLong(MediaFormat.KEY_DURATION)/1e6)
            lines+=data.joinToString(" · ")
        }
    }finally{extractor.release()}
    return lines.joinToString("\n")
}

@Composable
internal fun MediaDetails(project:Project,close:()->Unit){
    val context=LocalContext.current
    val sources=remember(project){buildSet{
        project.photo?.let {add(it.toString())};project.clips.forEach {add(it.source)};project.audioTracks.forEach {add(it.source)}
        project.overlays.forEach {add(it.source)};project.motion?.layers?.filter{it.source.isNotEmpty()}?.forEach {add(it.source)}
        project.adjustments.layers.filter {it.source.isNotEmpty()}.forEach {add(it.source)}
    }}
    val info by produceState<List<String>?>(null,sources){
        value=withContext(Dispatchers.IO){sources.map {src->runCatching {inspectMedia(context,src)}.getOrDefault("Source unavailable · "+Uri.parse(src).lastPathSegment)}}
    }
    AlertDialog(onDismissRequest=close,title={Text("Media details")},text={
        Column(Modifier.heightIn(max=450.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            val rows=info
            if(rows==null)Text("Reading source metadata…") else if(rows.isEmpty())Text("This project has no imported media.")
            else rows.forEach {Text(it)}
        }
    },confirmButton={TextButton(close){Text("Done")}})
}
