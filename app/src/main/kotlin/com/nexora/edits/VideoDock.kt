@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import com.nexora.editing.Clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.Locale

private val thumbnailCache = LruCache<String, Bitmap>(40)
private val thumbnailDecoders = Semaphore(2)
private fun timecode(ms: Long) = String.format(Locale.ROOT, "%02d:%02d.%01d", ms / 60000, ms / 1000 % 60, ms / 100 % 10)

@Composable
internal fun VideoDock(player: Player, meter: PreviewMeter, clips: List<Clip>, selected: Int,
    select: (Int) -> Unit, playerHeight: Dp, add: () -> Unit, previous: () -> Unit, next: () -> Unit,
    canUndo: Boolean, canRedo: Boolean, exportLabel: String, exportEnabled: Boolean, export: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        AndroidView(factory = { PlayerView(it).apply { useController = false } }, update = { it.player = player },
            modifier = Modifier.fillMaxWidth().height(playerHeight).background(Color.Black).testTag("video-preview"))
        VideoTransport(player, meter, clips)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(add, enabled = clips.size < 30) { Text("Add clips") }
            TextButton(previous, enabled = canUndo) { Text("Undo") }
            TextButton(next, enabled = canRedo) { Text("Redo") }
            Spacer(Modifier.weight(1f))
            FilledTonalButton(export, enabled = exportEnabled, contentPadding = PaddingValues(horizontal = 12.dp)) {
                Text(exportLabel)
            }
        }
        LazyRow(Modifier.fillMaxWidth().height(58.dp).testTag("video-timeline"),
            contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(clips) { index, clip ->
                ClipTile(clip, index, index == selected) { select(index) }
            }
        }
    }
}

@Composable
internal fun VideoTransport(player: Player, meter: PreviewMeter, clips: List<Clip>) {
    val duration = clips.sumOf { it.lengthMs }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var stepJob by remember(player) { mutableStateOf<Job?>(null) }
    var pendingSeek by remember(player) { mutableStateOf<Job?>(null) }
    var lastSeek by remember(player) { mutableLongStateOf(0L) }
    var resumeAfterScrub by remember(player) { mutableStateOf(false) }
    var frameMessage by remember(player) { mutableStateOf<String?>(null) }
    DisposableEffect(player) { onDispose { stepJob?.cancel(); pendingSeek?.cancel() } }
    var position by remember(player) { mutableLongStateOf(0L) }
    var previewStatus by remember(player) { mutableStateOf<String?>(null) }
    var playing by remember(player) { mutableStateOf(false) }
    var amplitude by remember(player) { mutableFloatStateOf(0f) }
    var scrub by remember(player) { mutableStateOf<Float?>(null) }
    fun step(forward: Boolean) {
        player.pause()
        val origin = player.currentPosition
        stepJob?.cancel()
        stepJob = scope.launch {
            try {
                val target = withContext(Dispatchers.IO) { adjacentFrame(context, clips, origin, forward) }
                if (target != null) {
                    player.seekTo(target)
                    position = target
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                frameMessage = "Frame stepping is unavailable for this source."
            }
        }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            previewStatus = meter.status
            amplitude = if (playing) meter.rms else 0f
            delay(if (playing) 100L else 220L)
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = duration > 0, onClick = {
            if (playing) player.pause() else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                player.play()
            }
        }) { Text(if (playing) "Pause" else "Play") }
        IconButton({ step(false) }, enabled = duration > 0, modifier = Modifier.width(34.dp)
            .semantics { contentDescription = "Previous frame" }) { Text("‹") }
        Text(timecode(scrub?.toLong() ?: position), fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.labelSmall)
        Slider(scrub ?: position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()), { next ->
            if (scrub == null) {
                resumeAfterScrub = player.playWhenReady && player.playbackState != Player.STATE_ENDED
                player.pause()
            }
            scrub = next
            val now = SystemClock.elapsedRealtime()
            if (now - lastSeek >= 75L) {
                pendingSeek?.cancel()
                player.seekTo(next.toLong())
                lastSeek = now
            } else if (pendingSeek?.isActive != true) {
                pendingSeek = scope.launch {
                    delay((75L - (SystemClock.elapsedRealtime() - lastSeek)).coerceAtLeast(0))
                    scrub?.let { player.seekTo(it.toLong()); lastSeek = SystemClock.elapsedRealtime() }
                }
            }
        },
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp).testTag("video-scrubber"), enabled = duration > 0,
            valueRange = 0f..duration.coerceAtLeast(1L).toFloat(), onValueChangeFinished = {
                pendingSeek?.cancel()
                scrub?.let { position = it.toLong(); player.seekTo(position) }
                scrub = null
                if (resumeAfterScrub) player.play()
                resumeAfterScrub = false
            })
        IconButton({ step(true) }, enabled = duration > 0, modifier = Modifier.width(34.dp)
            .semantics { contentDescription = "Next frame" }) { Text("›") }
        Text(timecode(duration), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.width(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            repeat(4) { index ->
                val on = amplitude > listOf(.25f, .09f, .03f, .004f)[index]
                Spacer(Modifier.fillMaxWidth().height(3.dp).background(if (on) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant))
                Spacer(Modifier.height(2.dp))
            }
        }
    }
    previewStatus?.let { Text(it, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelSmall) }
    frameMessage?.let { message ->
        AlertDialog(onDismissRequest = { frameMessage = null }, text = { Text(message) },
            confirmButton = { TextButton({ frameMessage = null }) { Text("Done") } })
    }
}

@Composable
private fun ClipTile(clip: Clip, index: Int, selected: Boolean, select: () -> Unit) {
    val context = LocalContext.current
    val cacheKey = "${clip.source}#${clip.startMs}"
    val frame by produceState<Bitmap?>(initialValue = thumbnailCache.get(cacheKey), cacheKey) {
        value = thumbnailCache.get(cacheKey) ?: withContext(Dispatchers.IO) {
            thumbnailDecoders.withPermit {
                runCatching {
                    MediaMetadataRetriever().let { reader ->
                        try {
                            reader.setDataSource(context, Uri.parse(clip.source))
                            reader.getScaledFrameAtTime(clip.startMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 160, 90)
                        } finally { reader.release() }
                    }
                }.getOrNull()?.also { thumbnailCache.put(cacheKey, it) }
            }
        }
    }
    val shape = RoundedCornerShape(7.dp)
    Box(Modifier.height(55.dp).width((76 + clip.lengthMs / 200).coerceIn(84L, 165L).toInt().dp)
        .clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
        .clickable(onClick = select).padding(3.dp)) {
        frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .8f)))))
        Text("Clip ${index + 1}", Modifier.align(Alignment.BottomStart).padding(4.dp),
            color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}
