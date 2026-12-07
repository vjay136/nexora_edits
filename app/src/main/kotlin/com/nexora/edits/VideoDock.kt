@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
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
private fun timecode(ms: Long) = String.format(Locale.ROOT, "%02d:%02d.%03d", ms / 60000, ms / 1000 % 60, ms % 1000)

@Composable
internal fun VideoDock(player: Player, meter: PreviewMeter, clips: List<Clip>, selected: Int,
    select: (Int) -> Unit, playerHeight: Dp, add: () -> Unit, previous: () -> Unit, next: () -> Unit,
    canUndo: Boolean, canRedo: Boolean, batchSelection: Set<Int>, exportLabel: String, exportEnabled: Boolean, trim: (Int, Boolean, Long) -> Unit, reorder: (Int, Int) -> Unit, export: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)) {
        val context = LocalContext.current
        var rendered by remember(player) { mutableStateOf(false) }
        DisposableEffect(player) {
            val listener = object : Player.Listener {
                override fun onRenderedFirstFrame() { rendered = true }
            }
            player.addListener(listener)
            onDispose { player.removeListener(listener) }
        }
        Box(Modifier.fillMaxWidth().height(playerHeight).background(Color.Black).testTag("video-preview")) {
            AndroidView(factory = { PlayerView(it).apply { useController = false } }, update = { it.player = player },
                modifier = Modifier.fillMaxSize())
            val selectedClip = clips.getOrNull(selected)
            if (!rendered && selectedClip != null) {
                val still by produceState<Bitmap?>(null, selectedClip.source, selectedClip.startMs) {
                    value = withContext(Dispatchers.IO) {
                        thumbnailDecoders.withPermit {
                            runCatching {
                                val reader = MediaMetadataRetriever()
                                try {
                                    if (selectedClip.imageMime != null) return@runCatching decodePhoto(context, Uri.parse(selectedClip.source), 720)
                                    reader.setDataSource(context, Uri.parse(selectedClip.source))
                                    reader.getScaledFrameAtTime(selectedClip.startMs * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 720, 720)
                                } finally { reader.release() }
                            }.getOrNull()
                        }
                    }
                }
                still?.let { Image(it.asImageBitmap(), "Source frame", Modifier.fillMaxSize().background(Color.Black),
                    contentScale = ContentScale.Fit) }
            }
        }
        VideoTransport(player, meter, clips)
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(add, enabled = clips.size < 30) { Text("Add clips") }
            IconButton(previous, enabled = canUndo) { Icon(painterResource(R.drawable.studio_undo), "Undo", Modifier.size(20.dp)) }
            IconButton(next, enabled = canRedo) { Icon(painterResource(R.drawable.studio_redo), "Redo", Modifier.size(20.dp)) }
            Spacer(Modifier.weight(1f))
            Button(export, enabled = exportEnabled, modifier = Modifier.semantics { contentDescription = exportLabel },
                contentPadding = PaddingValues(horizontal = 12.dp)) {
                val label = when {
                    exportLabel == "Export MP4" -> "Export"
                    exportLabel.startsWith("Cancel") -> "Cancel"
                    else -> exportLabel
                }
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        var zoom by remember { mutableFloatStateOf(1f) }
        LazyRow(Modifier.fillMaxWidth().height(58.dp).testTag("video-timeline").pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } >= 2) {
                        zoom = (zoom * event.calculateZoom()).coerceIn(.5f, 4f)
                        event.changes.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        },
            contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(clips) { index, clip ->
                ClipTile(clip, index, if (batchSelection.isEmpty()) index == selected else index in batchSelection, zoom, { start, shift -> trim(index, start, shift) }, { delta -> reorder(index, (index + delta).coerceIn(clips.indices)) }) { select(index) }
            }
        }
    }
}

@Composable
internal fun VideoTransport(player: Player, meter: PreviewMeter, clips: List<Clip>) {
    val duration = clips.sumOf { it.lengthMs }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val navigator = remember(player) { FrameNavigator(player, meter) }
    var pendingSeek by remember(player) { mutableStateOf<Job?>(null) }
    var lastSeek by remember(player) { mutableLongStateOf(0L) }
    var resumeAfterScrub by remember(player) { mutableStateOf(false) }
    var frameMessage by remember(player) { mutableStateOf<String?>(null) }
    DisposableEffect(player) { onDispose { navigator.release(); pendingSeek?.cancel() } }
    var position by remember(player) { mutableLongStateOf(0L) }
    var droppedFrames by remember(player) { mutableIntStateOf(0) }
    var previewStatus by remember(player) { mutableStateOf<String?>(null) }
    var playing by remember(player) { mutableStateOf(false) }
    var amplitude by remember(player) { mutableFloatStateOf(0f) }
    var preciseSeek by remember { mutableStateOf(false) }
    var scrub by remember(player) { mutableStateOf<Float?>(null) }
    fun step(forward: Boolean) {
        pendingSeek?.cancel()
        navigator.step(context, clips, forward) { frameMessage = "Frame stepping is unavailable for this source." }
    }
    LaunchedEffect(player) {
        while (true) {
            position = player.currentPosition.coerceAtLeast(0)
            playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            previewStatus = meter.status
            droppedFrames = meter.droppedFrames
            amplitude = if (playing) meter.rms else 0f
            delay(if (playing) 100L else 220L)
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton(enabled = duration > 0, contentPadding = PaddingValues(horizontal = 14.dp), onClick = {
            if (playing) player.pause() else {
                if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
                player.play()
            }
        }) { Text(if (playing) "Pause" else "Play") }
        IconButton({ step(false) }, enabled = duration > 0, modifier = Modifier.size(48.dp)
            .semantics { contentDescription = "Previous frame" }) { Text("‹", style = MaterialTheme.typography.titleLarge) }
        IconButton({ step(true) }, enabled = duration > 0, modifier = Modifier.size(48.dp)
            .semantics { contentDescription = "Next frame" }) { Text("›", style = MaterialTheme.typography.titleLarge) }
        Spacer(Modifier.weight(1f))
        TextButton({ player.pause(); preciseSeek = true }, enabled = duration > 0,
            modifier = Modifier.testTag("video-timecode"), contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text(timecode(scrub?.toLong() ?: position), fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
        Column(Modifier.width(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            repeat(4) { index ->
                val on = amplitude > listOf(.25f, .09f, .03f, .004f)[index]
                Spacer(Modifier.fillMaxWidth().height(3.dp).background(if (on) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant))
                Spacer(Modifier.height(2.dp))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        TimelineScrubber(scrub ?: position.toFloat(), duration, { next ->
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
            modifier = Modifier.weight(1f).padding(horizontal = 4.dp), onFinish = {
                pendingSeek?.cancel()
                scrub?.let { position = it.toLong(); player.seekTo(position) }
                scrub = null
                if (resumeAfterScrub) player.play()
                resumeAfterScrub = false
            })
        Text(timecode(duration), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, maxLines = 1)
    }
    if (preciseSeek) VideoSeekDialog(position, duration, { preciseSeek = false }) { target ->
        pendingSeek?.cancel(); position = target; player.seekTo(target); preciseSeek = false
    }
    if (droppedFrames>0) Text("Preview dropped $droppedFrames frames", Modifier.padding(horizontal=12.dp), style=MaterialTheme.typography.labelSmall)
    previewStatus?.let { Text(it, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.labelSmall) }
    frameMessage?.let { message ->
        AlertDialog(onDismissRequest = { frameMessage = null }, text = { Text(message) },
            confirmButton = { TextButton({ frameMessage = null }) { Text("Done") } })
    }
}

@Composable
private fun TimelineScrubber(value: Float, duration: Long, onDrag: (Float) -> Unit, modifier: Modifier, onFinish: () -> Unit) {
    val drag by rememberUpdatedState(onDrag)
    val finish by rememberUpdatedState(onFinish)
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.outlineVariant
    val range = 0f..duration.coerceAtLeast(1L).toFloat()
    Canvas(modifier.height(48.dp).testTag("video-scrubber").semantics {
        contentDescription = "Timeline playhead"
        progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range)
        setProgress {
            if (duration <= 0) false else { drag(it.coerceIn(range)); finish(); true }
        }
    }.pointerInput(duration) {
        if (duration <= 0) return@pointerInput
        awaitEachGesture {
            val start = awaitFirstDown(requireUnconsumed = false)
            fun seekAt(x: Float) = drag((x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f) * duration)
            start.consume()
            seekAt(start.position.x)
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == start.id } ?: break
                seekAt(change.position.x)
                change.consume()
                if (!change.pressed) break
            }
            finish()
        }
    }) {
        val x = (value / range.endInclusive).coerceIn(0f, 1f) * size.width
        val tickCount = (size.width / 8.dp.toPx()).toInt().coerceAtLeast(1)
        for (tick in 0..tickCount) {
            val tickX = size.width * tick / tickCount
            val length = if (tick % 5 == 0) 7.dp.toPx() else 3.dp.toPx()
            drawLine(inactive, Offset(tickX, center.y - length), Offset(tickX, center.y), 1.dp.toPx())
        }
        drawLine(inactive, Offset(0f, center.y), Offset(size.width, center.y), 2.dp.toPx())
        drawLine(active, Offset(0f, center.y), Offset(x, center.y), 3.dp.toPx())
        drawLine(active, Offset(x, center.y - 11.dp.toPx()), Offset(x, center.y + 8.dp.toPx()), 2.dp.toPx())
        drawCircle(active, 3.dp.toPx(), Offset(x, center.y - 11.dp.toPx()))
    }
}

@Composable
private fun ClipTile(clip: Clip, index: Int, selected: Boolean, zoom: Float, trim: (Boolean, Long) -> Unit, move: (Int) -> Unit, select: () -> Unit) {
    val context = LocalContext.current
    val cacheKey = "${clip.source}#${clip.startMs}:${clip.endMs}"
    val frame by produceState<Bitmap?>(initialValue = thumbnailCache.get(cacheKey), cacheKey) {
        value = thumbnailCache.get(cacheKey) ?: withContext(Dispatchers.IO) {
            thumbnailDecoders.withPermit {
                runCatching {
                    MediaMetadataRetriever().let { reader ->
                        try {
                            if (clip.imageMime != null) return@runCatching decodePhoto(context, Uri.parse(clip.source), 160)
                            reader.setDataSource(context, Uri.parse(clip.source))
                            val strip = Bitmap.createBitmap(216, 72, Bitmap.Config.ARGB_8888)
                            val canvas = android.graphics.Canvas(strip)
                            val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
                            try {
                                for (slot in 0 until 3) {
                                    val time = clip.startMs + (clip.endMs - clip.startMs - 1) * slot / 2
                                    val sample = requireNotNull(reader.getScaledFrameAtTime(time * 1000,
                                        MediaMetadataRetriever.OPTION_CLOSEST, 128, 128))
                                    try {
                                        val edge = minOf(sample.width, sample.height)
                                        val x = (sample.width - edge) / 2
                                        val y = (sample.height - edge) / 2
                                        canvas.drawBitmap(sample, android.graphics.Rect(x,y,x+edge,y+edge),
                                            android.graphics.Rect(slot*72,0,(slot+1)*72,72), paint)
                                    } finally { sample.recycle() }
                                }
                                strip
                            } catch (e: Exception) { strip.recycle(); throw e }
                        } finally { reader.release() }
                    }
                }.getOrNull()?.also { thumbnailCache.put(cacheKey, it) }
            }
        }
    }
    val shape = RoundedCornerShape(7.dp)
    val currentMove by rememberUpdatedState(move)
    val currentTrim by rememberUpdatedState(trim)
    val tileWidth = ((76 + clip.lengthMs / 200).coerceIn(84L, 165L) * zoom).dp
    Box(Modifier.height(55.dp).width(tileWidth).testTag("video-clip-$index")
        .pointerInput(index, zoom) {
            var dx = 0f
            detectDragGesturesAfterLongPress(onDragStart = { dx = 0f }, onDragEnd = {
                val delta = (dx / size.width.coerceAtLeast(1)).roundToInt()
                if (delta != 0) currentMove(delta)
            }) { change, amount -> dx += amount.x; change.consume() }
        }
        .clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
        .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, shape)
        .clickable(onClick = select).padding(3.dp)) {
        frame?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = if (clip.imageMime == null) ContentScale.FillBounds else ContentScale.Crop) }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .8f)))))
        Canvas(Modifier.fillMaxWidth().height(7.dp)) {
            clip.style.markers.filter { it in clip.startMs until clip.endMs }.forEach {
                val x = (it - clip.startMs).toFloat() / (clip.endMs - clip.startMs) * size.width
                drawLine(Color.Yellow, Offset(x, 0f), Offset(x, size.height), 2.dp.toPx())
            }
        }
        if (clip.children.isNotEmpty()) Text(clip.groupType, Modifier.align(Alignment.TopCenter), color = Color.White,
            style = MaterialTheme.typography.labelSmall)
        Text("Clip ${index + 1}", Modifier.align(Alignment.BottomStart).padding(4.dp),
            color = Color.White, style = MaterialTheme.typography.labelMedium)
        if (selected) {
            for (left in listOf(true, false)) {
                val align = if (left) Alignment.CenterStart else Alignment.CenterEnd
                Box(Modifier.align(align).width(14.dp).fillMaxHeight()
                    .pointerInput(clip, zoom) {
                        var distance = 0f
                        detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                            val changeMs = (distance / tileWidth.toPx() * (clip.endMs - clip.startMs)).toLong()
                            if (changeMs != 0L) currentTrim(left, changeMs)
                        }) { change, amount -> distance += amount; change.consume() }
                    }, contentAlignment = align) {
                    Spacer(Modifier.width(3.dp).height(16.dp).background(Color.White, RoundedCornerShape(2.dp)))
                }
            }
        }
    }
}
