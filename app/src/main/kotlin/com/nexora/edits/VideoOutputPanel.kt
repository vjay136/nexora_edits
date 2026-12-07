package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun VideoOutputPanel(value: VideoOutput, duration: Long, cancel: () -> Unit, start: (VideoOutput) -> Unit) {
    var draft by remember { mutableStateOf(value) }
    val encoders = remember { availableEncoders() }
    var custom by remember { mutableStateOf(draft.bitrate?.div(1000)?.toString().orEmpty()) }
    val rate = custom.toIntOrNull()
    val ranges = remember(draft.mime) {
        android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder && it.supportedTypes.any { type -> type.equals(draft.mime, true) } }
            .mapNotNull { runCatching { it.getCapabilitiesForType(draft.mime).videoCapabilities?.bitrateRange }.getOrNull() }
    }
    val aac = remember {
        val mime = android.media.MediaFormat.MIMETYPE_AUDIO_AAC
        android.media.MediaCodecList(android.media.MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder && it.supportedTypes.any { type -> type.equals(mime,true) } }
            .mapNotNull { runCatching { it.getCapabilitiesForType(mime).audioCapabilities }.getOrNull() }
    }
    fun supportsAudio(kbps: Int?, hz: Int?) = (kbps == null && hz == null) || aac.any { caps ->
        (kbps == null || caps.bitrateRange.contains(kbps)) && (hz == null || caps.isSampleRateSupported(hz))
    }
    val valid = custom.isBlank() || rate != null && rate in 128..120000 && ranges.any { it.contains(rate * 1000) }
    AlertDialog(onDismissRequest = cancel, title = { Text("Video export") }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("MP4 · AAC audio · ${"%.2f".format(duration / 1000.0)} s")
            Text("Quality preset")
            WrapActions {
                listOf(Triple("Small",480,1200),Triple("Balanced",720,3500),Triple("High detail",1080,8000)).forEach { (label,height,kbps)->
                    FilterChip(draft.height==height && rate==kbps,{draft=draft.copy(height=height,fpsLimit=30);custom=kbps.toString()},
                        {Text(label)},enabled=ranges.any {it.contains(kbps*1000)})
                }
            }
            Text("Video codec")
            VideoActions { encoders.forEach { (name, mime) ->
                FilterChip(draft.mime == mime, { draft = draft.copy(mime = mime) }, { Text(name) })
            } }
            Text("Output height")
            VideoActions { listOf(null, 480, 720, 1080, 1440, 2160).forEach { size ->
                FilterChip(draft.height == size, { draft = draft.copy(height = size) }, { Text(size?.let { "${it}p" } ?: "Source") })
            } }
            Text("Maximum frame rate")
            VideoActions { listOf(null, 24, 25, 30, 50, 60).forEach { fps ->
                FilterChip(draft.fpsLimit == fps, { draft = draft.copy(fpsLimit = fps) }, { Text(fps?.toString() ?: "Source") })
            } }
            OutlinedTextField(custom, { custom = it.filter(Char::isDigit).take(6) }, label = { Text("Video bitrate · kbps") },
                placeholder = { Text("Automatic") }, isError = !valid, singleLine = true)
            if (!valid) Text("Choose a bitrate supported by this encoder" +
                (ranges.joinToString(" or ") { "${(it.lower+999)/1000}–${it.upper/1000} kbps" }.takeIf { it.isNotEmpty() }?.let { " ($it)." } ?: "."))
            Text("AAC target bitrate")
            WrapActions {
                listOf(null,64000,96000,128000,192000,256000,320000).forEach { bits ->
                    FilterChip(draft.audioBitrate == bits, { draft = draft.copy(audioBitrate = bits) },
                        { Text(bits?.let { "${it/1000} kbps" } ?: "Automatic") },
                        enabled = bits == null || supportsAudio(bits,draft.audioSampleRate))
                }
            }
            Text("Audio sample rate")
            WrapActions {
                listOf(null,32000,44100,48000).forEach { hz ->
                    FilterChip(draft.audioSampleRate == hz, { draft = draft.copy(audioSampleRate = hz) },
                        { Text(hz?.let { "$it Hz" } ?: "Automatic") },
                        enabled = hz == null || supportsAudio(draft.audioBitrate,hz))
                }
            }
            if (valid && rate != null) {
                val videoMiB = rate.toDouble() * duration / (8 * 1024 * 1024)
                Text("Estimated video size · ${"%.1f".format(videoMiB)} MiB before audio and MP4 overhead")
            }
        }
    }, confirmButton = { Button({ start(draft.copy(bitrate = rate?.times(1000))) }, enabled = valid && supportsAudio(draft.audioBitrate,draft.audioSampleRate) && draft.mime in encoders.values) {
        Text("Render MP4")
    } }, dismissButton = { TextButton(cancel) { Text("Cancel") } })
}
