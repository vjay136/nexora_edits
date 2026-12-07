package com.nexora.edits

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import java.nio.ByteOrder
import kotlin.math.abs

internal suspend fun readWaveform(context: Context,source: String,startMs: Long,endMs: Long): FloatArray = withContext(Dispatchers.IO) {
    val bins=FloatArray(96)
    val span=minOf(30_000L,endMs-startMs).coerceAtLeast(1)*1000
    decodeAudioSamples(context,source,startMs,startMs+span/1000,4) { offset,_,peak ->
        val bin=(offset*bins.size/span).toInt()
        bins[bin]=maxOf(bins[bin],peak)
    }
    bins
}

internal fun interface PcmConsumer { fun sample(offsetUs:Long,mono:Float,peak:Float) }

internal suspend fun decodeAudioSamples(context: Context,source: String,startMs: Long,endMs: Long,frameStep:Int,
    consumer:PcmConsumer) = withContext(Dispatchers.IO) {
    val extractor=MediaExtractor()
    var codec: MediaCodec?=null
    try {
        extractor.setDataSource(context,Uri.parse(source),null)
        val index=(0 until extractor.trackCount).first {extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/")==true}
        val format=extractor.getTrackFormat(index)
        extractor.selectTrack(index)
        val lower=startMs*1000
        val upper=endMs*1000
        extractor.seekTo(lower,MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        val decoder=MediaCodec.createDecoderByType(requireNotNull(format.getString(MediaFormat.KEY_MIME)))
        codec=decoder
        decoder.configure(format,null,null,0);decoder.start()
        val info=MediaCodec.BufferInfo()
        var channels=format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var rate=format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var floating=false
        var inputEnded=false
        var deadline=SystemClock.elapsedRealtime()+5000
        while(true) {
            ensureActive()
            check(SystemClock.elapsedRealtime()<deadline) {"Audio decoder timed out"}
            if(!inputEnded) {
                val input=decoder.dequeueInputBuffer(8_000)
                if(input>=0){
                    val pts=extractor.sampleTime
                    val buffer=requireNotNull(decoder.getInputBuffer(input))
                    val size=if(pts in 0 until upper) extractor.readSampleData(buffer,0) else -1
                    if(size<0){decoder.queueInputBuffer(input,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputEnded=true}
                    else{decoder.queueInputBuffer(input,0,size,pts,0);extractor.advance()}
                }
            }
            val output=decoder.dequeueOutputBuffer(info,8_000)
            if(output==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){
                val result=decoder.outputFormat
                channels=result.getInteger(MediaFormat.KEY_CHANNEL_COUNT);rate=result.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                val encoding=if(result.containsKey(MediaFormat.KEY_PCM_ENCODING)) result.getInteger(MediaFormat.KEY_PCM_ENCODING) else AudioFormat.ENCODING_PCM_16BIT
                require(encoding in listOf(AudioFormat.ENCODING_PCM_16BIT,AudioFormat.ENCODING_PCM_FLOAT))
                floating=encoding==AudioFormat.ENCODING_PCM_FLOAT
            } else if(output>=0){
                deadline=SystemClock.elapsedRealtime()+5000
                val pcm=decoder.getOutputBuffer(output)?.order(ByteOrder.nativeOrder())
                val stride=channels*(if(floating) 4 else 2)
                if(pcm!=null && stride>0) {
                    for(frame in 0 until info.size/stride step frameStep){
                        val t=info.presentationTimeUs+frame*1_000_000L/rate
                        if(t !in lower until upper)continue
                        var sum=0f;var peak=0f
                        for(ch in 0 until channels){
                            val pos=info.offset+frame*stride+ch*(stride/channels)
                            val value=if(floating) pcm.getFloat(pos) else pcm.getShort(pos).toFloat()/32768f
                            sum+=value;peak=maxOf(peak,abs(value))
                        }
                        consumer.sample(t-lower,(sum/channels).coerceIn(-1f,1f),peak.coerceIn(0f,1f))
                    }
                }
                decoder.releaseOutputBuffer(output,false)
                if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0)break
            }
        }
    } finally {codec?.release();extractor.release()}
}

@Composable
internal fun AudioWaveform(track: AudioTrack) {
    val context=LocalContext.current
    val bins by produceState<FloatArray?>(null,track.source,track.startMs,track.endMs) {
        value=null
        try {value=readWaveform(context,track.source,track.startMs,track.endMs)}
        catch(e:CancellationException){throw e}catch(_:Exception){value=floatArrayOf()}
    }
    val values=bins
    if(values==null) Text("Reading waveform…",style=MaterialTheme.typography.labelSmall)
    else if(values.isEmpty()) Text("Waveform unavailable for this audio format.",style=MaterialTheme.typography.labelSmall)
    else {
        val color=MaterialTheme.colorScheme.secondary
        Text("Waveform · first ${minOf(30_000L,track.endMs-track.startMs)/1000f} s",style=MaterialTheme.typography.labelSmall)
        Canvas(Modifier.fillMaxWidth().height(38.dp)) {
            val step=size.width/values.size
            values.forEachIndexed {i,v -> val h=maxOf(.6f,v*size.height*.5f)
                drawLine(color,Offset((i+.5f)*step,size.height*.5f-h),Offset((i+.5f)*step,size.height*.5f+h),step*.76f)
            }
        }
    }
}
