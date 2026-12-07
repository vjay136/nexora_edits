@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nexora.edits

import android.app.Activity
import android.media.AudioManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import android.net.Uri
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.media3.transformer.Composition
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.nexora.editing.CutTransition
import com.nexora.editing.TransitionEdge
import com.nexora.editing.Clip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private val videoTools = linkedMapOf("Cut" to R.drawable.studio_cut, "Color" to R.drawable.studio_adjust, "Motion" to R.drawable.studio_transform,
    "Titles" to R.drawable.studio_text, "Audio" to R.drawable.studio_audio, "Overlay" to R.drawable.studio_layers, "AI" to R.drawable.studio_ai, "Timing" to R.drawable.studio_histogram,
    "Transitions" to R.drawable.studio_compare, "Markers" to R.drawable.studio_cut, "Sequence" to R.drawable.studio_layers, "Frame" to R.drawable.studio_transform, "Effects" to R.drawable.studio_retouch)

@Composable
internal fun VideoStudio(project: Project, canUndo: Boolean, canRedo: Boolean, modifier: Modifier,
    commit: (Project) -> Unit, undo: () -> Unit, redo: () -> Unit, add: () -> Unit,
    exported: (Uri) -> Unit, report: (String) -> Unit) {
    val context = LocalContext.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var selection by remember { mutableIntStateOf(0) }
    val latestProject by rememberUpdatedState(project)
    var groupJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var capturingStill by remember { mutableStateOf(false) }
    val clips = project.clips
    val index = selection.coerceIn(0, (clips.size - 1).coerceAtLeast(0))
    val clip = clips.getOrNull(index)
    val tracks = project.audioTracks
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching { commit(project.copy(audioTracks = tracks + importAudio(context, uri))) }
            .onFailure { report(it.message ?: "Could not add audio") }
    }
    val overlays = project.overlays
    var replaceLayer by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(-1) }
    val overlayPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val mime = context.contentResolver.getType(uri)
            val imageMime = mime?.takeIf { it.startsWith("image/") }
            if (imageMime != null) {
                require(imageMime in listOf("image/png", "image/jpeg", "image/webp")) { "Choose a PNG, JPEG or WebP image." }
                val bounds = android.graphics.BitmapFactory.Options().also { it.inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
                require(bounds.outWidth > 0 && bounds.outHeight > 0) { "This image cannot be decoded." }
            }
            val source = uri.toString()
            val duration = if (imageMime == null) readClip(context, uri).durationMs else clips.sumOf { it.lengthMs }
            val next = overlays.toMutableList()
            if (replaceLayer in next.indices) {
                next[replaceLayer] = next[replaceLayer].copy(source = source, durationMs = duration, imageMime = imageMime)
            } else {
                require(next.size < 4) { "Four overlay layers are already in use." }
                next.add(0, VideoOverlay(source, duration, imageMime = imageMime, left = next.size % 2 == 1,
                    bottom = next.size >= 2, name = "Overlay ${next.size + 1}"))
            }
            videoComposition(clips, tracks, next)
            commit(project.copy(overlays = next))
        }.onFailure { report(it.message ?: "Could not add video overlay") }
    }
    val meter = remember(clips, tracks, overlays) { PreviewMeter() }
    val player = remember(clips, tracks, overlays) { previewPlayer(context, project, meter) }
    var resumePosition by remember { mutableLongStateOf(0L) }
    var resumePlaying by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf("Cut") }
    val clipOffset = clips.take(index).sumOf { it.lengthMs }
    var transformer by remember { mutableStateOf<Transformer?>(null) }
    var output by remember { mutableStateOf<File?>(null) }
    var outputDialog by remember { mutableStateOf(false) }
    var clipboard by remember { mutableStateOf<Clip?>(null) }
    var batchSelection by remember(clips) { mutableStateOf(setOf<Int>()) }
    var multiSelect by remember { mutableStateOf(false) }
    var snap by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    LaunchedEffect(transformer) {
        progress = -1
        val engine = transformer ?: return@LaunchedEffect
        val holder = androidx.media3.transformer.ProgressHolder()
        while (true) {
            if (engine.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) progress = holder.progress
            kotlinx.coroutines.delay(300)
        }
    }
    var publishing by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { transformer?.cancel(); if (!publishing) output?.delete() }
    }
    DisposableEffect(player) {
        val activity = context as? Activity
        val previousStream = activity?.volumeControlStream
        activity?.volumeControlStream = AudioManager.STREAM_MUSIC
        val lifecycle = (context as? LifecycleOwner)?.lifecycle
        val observer = object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { player.pause() }
        }
        lifecycle?.addObserver(observer)
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { report(error.message ?: "Preview failed") }
        })
        if (clips.isNotEmpty()) runCatching {
            player.prepare()
            player.seekTo(resumePosition.coerceIn(0, (clips.sumOf { it.lengthMs } - 1).coerceAtLeast(0)))
            player.playWhenReady = resumePlaying
        }.onFailure { report(it.message ?: "Preview failed") }
        onDispose {
            lifecycle?.removeObserver(observer)
            if (previousStream != null) activity?.volumeControlStream = previousStream
            resumePosition = player.currentPosition.coerceAtLeast(0)
            resumePlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            player.release()
        }
    }
    fun update(next: List<Clip>) { commit(project.copy(clips = next)) }
    fun replace(next: Clip) = update(clips.toMutableList().apply { set(index, next) })
    val replacement = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && clip != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val media = readClip(context, uri)
            val start = clip.startMs.coerceAtMost(media.durationMs - 1)
            val end = clip.endMs.coerceIn(start + 1, media.durationMs)
            replace(clip.copy(source = media.source, durationMs = media.durationMs, startMs = start, endMs = end,
                hasAudio = media.hasAudio, imageMime = media.imageMime, style = clip.style.copy(motion = clip.style.motion.filter { it.timeMs < media.durationMs },
                    markers = clip.style.markers.filter { it < media.durationMs })))
        }.onFailure { report(it.message ?: "Could not replace the clip") }
    }
    fun move(to: Int) {
        update(clips.toMutableList().apply { add(to, removeAt(index)) })
        selection = to
    }
    fun group(from: Int, count: Int, focusIndex: Int, create: suspend () -> List<Clip>) {
        if (groupJob != null) return
        player.pause()
        groupJob = scope.launch {
            try {
                val generated = create()
                if (latestProject.id != project.id || latestProject.clips != clips) {
                    Uri.parse(generated[focusIndex].source).path?.let { File(it).delete() }
                    report("The timeline changed. Apply the sequence again.")
                } else {
                    commit(latestProject.copy(clips = clips.take(from) + generated + clips.drop(from + count)))
                    selection = from + focusIndex
                    multiSelect = false
                }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { report(e.message ?: "Could not render the sequence") }
            finally { groupJob = null }
        }
    }
    fun export(settings: VideoOutput) {
        player.pause()
        val file = File(context.cacheDir, "render-${UUID.randomUUID()}.mp4")
        output = file
        try {
            val engine = timelineEncoder(context, clips, settings)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        transformer = null
                        publishing = true
                        scope.launch {
                            try { exported(withContext(Dispatchers.IO) { publishVideo(context, project.title, file) }) }
                            catch (e: Exception) { report(e.message ?: "Could not save video") }
                            finally { file.delete(); output = null; publishing = false }
                        }
                    }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        transformer = null
                        file.delete()
                        output = null
                        report(exportException.message ?: "Video export failed")
                    }
                }).build()
            transformer = engine
            engine.start(videoComposition(clips, tracks, overlays, output = settings), file.absolutePath)
        } catch (e: Exception) {
            transformer?.cancel()
            transformer = null
            file.delete()
            output = null
            report(e.message ?: "Video export failed")
        }
    }
    if (outputDialog) VideoOutputPanel(project, clips.sumOf { it.lengthMs }, { outputDialog = false }) {
        if (it != project.videoOutput) commit(project.copy(videoOutput = it))
        outputDialog = false
        export(it)
    }
    val dock: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { height ->
        VideoDock(player, meter, clips, index, { target ->
            selection = target
            if (multiSelect) batchSelection = if (target in batchSelection) batchSelection - target else batchSelection + target
            player.seekTo(clips.take(target).sumOf { it.lengthMs })
        }, height, add, undo, redo, canUndo, canRedo, if (multiSelect) batchSelection else emptySet(),
            when { publishing -> "Saving…"; transformer != null -> if (progress < 0) "Cancel export" else "Cancel · $progress%"; else -> "Export MP4" },
            clips.isNotEmpty() && !publishing, { target, start, delta ->
                val item = clips[target]
                val raw = (if (start) item.startMs else item.endMs) + delta
                val time = if (snap) item.style.closestMarker(raw, 150) else raw
                val revised = if (start) item.copy(startMs = time.coerceIn(0, item.endMs - 1))
                    else item.copy(endMs = time.coerceIn(item.startMs + 1, item.durationMs))
                update(clips.toMutableList().apply { set(target, revised) })
            }, { from, to ->
                if (from != to) {
                    update(clips.toMutableList().apply { add(to, removeAt(from)) })
                    selection = to
                }
            }) {
                if (transformer == null) outputDialog = true else {
                    transformer?.cancel()
                    transformer = null
                    output?.delete()
                    output = null
                }
            }
    }
    val inspector: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize()) {
            VideoToolPicker(videoTools, tool) { focus.clearFocus(); tool = it }
            key(tool) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (tool == "Cut" && clip != null) {
                    Text("Clip ${index + 1} · trim", style = MaterialTheme.typography.titleMedium)
                    if (clip.endMs > 1) VideoValueSlider("Trim start · ms", clip.startMs.toFloat(), 0f..(clip.endMs - 1).toFloat()) {
                        replace(clip.copy(startMs = it.toLong().coerceIn(0, clip.endMs - 1)))
                    }
                    if (clip.durationMs > clip.startMs + 1) VideoValueSlider("Trim end · ms", clip.endMs.toFloat(),
                        (clip.startMs + 1).toFloat()..clip.durationMs.toFloat()) {
                        replace(clip.copy(endMs = it.toLong().coerceIn(clip.startMs + 1, clip.durationMs)))
                    }
                    VideoTrimActions(clip, { player.currentPosition - clipOffset }, ::replace, report)
                    VideoActions {
                        TextButton({
                            val cursor = player.currentPosition - clipOffset
                            val offset = if (snap) clip.timelineOffset(clip.style.closestMarker(clip.sourceTime(cursor), 150)) else cursor
                            if (offset !in 1 until clip.lengthMs || clip.sourceTime(offset) !in (clip.startMs + 1) until clip.endMs) report("Seek inside the selected clip first")
                            else {
                                val (left, right) = clip.split(offset)
                                update(clips.toMutableList().apply { set(index, left); add(index + 1, right) })
                            }
                        }, enabled = clips.size < 30) { Text("Split at playhead") }
                        TextButton({ update(clips.toMutableList().apply { add(index + 1, clip) }) }, enabled = clips.size < 30) { Text("Duplicate") }
                        TextButton({ update(clips.toMutableList().apply { removeAt(index) }) }) { Text("Remove clip") }
                    }
                    val joined = clips.getOrNull(index + 1)?.let(clip::joinFollowing)
                    if (joined != null) TextButton({
                        update(clips.toMutableList().apply { set(index, joined); removeAt(index + 1) })
                    }) { Text("Join adjacent source segments") }
                    VideoActions {
                        TextButton({ move(index - 1) }, enabled = index > 0) { Text("Move earlier") }
                        TextButton({ move(index + 1) }, enabled = index < clips.lastIndex) { Text("Move later") }
                        TextButton({ replace(clip.copy(rotation = (clip.rotation + 90) % 360)) }) { Text("Rotate clip 90°") }

                    }
                }
                if (tool == "Transitions" && index >= clips.lastIndex) {
                    Text("Add a following clip to edit the transition.", style = MaterialTheme.typography.bodyMedium)
                }
                if (tool == "Transitions" && clip != null && index < clips.lastIndex) {
                    val following = clips[index + 1]
                    val edge = clip.style.exit
                    val maxOverlap = (minOf(clip.lengthMs, following.lengthMs) - 1).coerceAtMost(5000)
                    if (maxOverlap >= 50 && clip.canNest() && following.canNest()) {
                        var overlap by remember(clip, following) { mutableFloatStateOf(minOf(400, maxOverlap).toFloat()) }
                        var mode by remember(clip, following) { mutableStateOf(OverlapMode.DISSOLVE) }
                        var smooth by remember(clip, following) { mutableStateOf(false) }
                        VideoActions { OverlapMode.entries.forEach {
                            FilterChip(mode == it, { mode = it }, { Text(it.label) })
                        } }
                        FilterChip(smooth, { smooth = !smooth }, { Text("Ease overlap in and out") })
                        Text("Overlap · ${overlap.toInt()} ms", style = MaterialTheme.typography.labelLarge)
                        if (maxOverlap > 50) Slider(overlap, { overlap = it }, valueRange = 50f..maxOverlap.toFloat())
                        OutlinedButton({
                            group(index, 2, 1) { makeDissolve(context, clip, following, overlap.toLong(), mode, smooth) }
                        }, enabled = groupJob == null && clips.size < 30) { Text(if (mode == OverlapMode.DISSOLVE) "Overlap cross-dissolve" else "Apply ${mode.label.lowercase()}") }
                    }
                    fun setEdge(next: TransitionEdge) {
                        update(clips.toMutableList().apply {
                            set(index, clip.copy(style = clip.style.copy(exit = next)))
                            set(index + 1, following.copy(style = following.style.copy(entrance = next)))
                        })
                    }
                    Text("Transition into clip ${index + 2}", style = MaterialTheme.typography.titleMedium)
                    VideoActions { CutTransition.entries.forEach { kind ->
                        val name = when (kind) {
                            CutTransition.NONE -> "Hard cut"
                            CutTransition.DIP_BLACK -> "Dip to black"
                            CutTransition.SLIDE_LEFT -> "Slide left"
                            CutTransition.SLIDE_RIGHT -> "Slide right"
                            CutTransition.ZOOM -> "Zoom through"
                        }
                        FilterChip(edge.kind == kind, { setEdge(edge.copy(kind = kind)) }, { Text(name) })
                    } }
                    if (edge.kind != CutTransition.NONE) {
                        val max = minOf(5000L, clip.lengthMs, following.lengthMs).coerceAtLeast(2).toFloat()
                        VideoValueSlider("Duration each side · ms", edge.durationMs.toFloat().coerceIn(1f, max), 1f..max) {
                            setEdge(edge.copy(durationMs = it.toLong().coerceAtLeast(1)))
                        }
                        TextButton({ player.seekTo(clipOffset + (clip.lengthMs - edge.durationMs - 250).coerceAtLeast(0)); player.play() }) { Text("Preview transition") }
                    }
                }
                if(tool=="AI" && clip!=null) key(index,clip){ClipAssistant(clip,::replace)}
                if (tool == "Motion" && clip != null) {
                    MotionPanel(clip, { (player.currentPosition - clipOffset).coerceIn(0, clip.lengthMs) },
                        { player.seekTo(clipOffset + it) }, { replace(clip.copy(style = it)) })
                }
                if (tool == "Sequence" || tool == "Transitions") {
                    if (groupJob != null) TextButton({ groupJob?.cancel() }) { Text("Cancel sequence render") }
                }
                if (tool == "Sequence") {
                    if (clips.size < 2 && clip?.children.isNullOrEmpty()) {
                        Text("Add a second clip to group a sequence.")
                    }
                    if (clip != null && clip.children.isNotEmpty()) {
                        Text("${clip.groupType} · ${clip.children.size} source segments")
                        if (clip.groupType == "Sequence") {
                            var editingChildren by remember(clip) { mutableStateOf(false) }
                            TextButton({ editingChildren = true }, enabled = groupJob == null) { Text("Edit nested sequence") }
                            if (editingChildren) VideoChildrenPanel(clip, { editingChildren = false }) { children ->
                                editingChildren = false
                                group(index, 1, 0) {
                                    val nested = renderGroup(context, children)
                                    val start = clip.startMs.coerceAtMost(nested.durationMs - 1)
                                    val end = if (clip.endMs == clip.durationMs) nested.durationMs else clip.endMs.coerceIn(start + 1, nested.durationMs)
                                    listOf(clip.copy(source = nested.source, durationMs = nested.durationMs, startMs = start, endMs = end,
                                        children = children, hasAudio = nested.hasAudio))
                                }
                            }
                        }
                        TextButton({ update(clips.take(index) + clip.children + clips.drop(index + 1)) },
                            enabled = clips.size - 1 + clip.children.size <= 30) { Text("Restore child clips") }
                    }
                    if (clips.size > 1) {
                        VideoActions {
                            FilterChip(multiSelect, {
                                multiSelect = !multiSelect
                                batchSelection = if (multiSelect) setOf(index) else emptySet()
                            }, { Text("Select multiple") })
                            if (multiSelect) {
                                val ordered = batchSelection.sorted()
                                val contiguous = ordered.size >= 2 && ordered.last() - ordered.first() == ordered.size - 1
                                TextButton({
                                    val selected = ordered.map(clips::get)
                                    group(ordered.first(), ordered.size, 0) { listOf(renderGroup(context, selected)) }
                                }, enabled = groupJob == null && contiguous && ordered.all { clips[it].canNest() }) { Text("Nest selected clips") }
                                TextButton({
                                    update(clips.filterIndexed { i, _ -> i !in batchSelection })
                                    multiSelect = false
                                }, enabled = batchSelection.isNotEmpty()) { Text("Delete selected (${batchSelection.size})") }
                                TextButton({
                                    val copied = clips.filterIndexed { i, _ -> i in batchSelection }
                                    val at = (batchSelection.maxOrNull() ?: index) + 1
                                    update(clips.toMutableList().apply { addAll(at, copied) })
                                    multiSelect = false
                                }, enabled = batchSelection.isNotEmpty() && clips.size + batchSelection.size <= 30) { Text("Duplicate selected") }
                            }
                        }
                    }
                }
                if (tool == "Cut") {
                    VideoActions {
                        TextButton({ clipboard = clip }, enabled = clip != null) { Text("Copy clip") }
                        TextButton({ clipboard = clip; update(clips.filterIndexed { i, _ -> i != index }) }, enabled = clip != null) { Text("Cut clip") }
                        TextButton({ clipboard?.let { copied ->
                            val at = if (clips.isEmpty()) 0 else index + 1
                            update(clips.toMutableList().apply { add(at, copied) })
                            selection = at
                        } }, enabled = clipboard != null && clips.size < 30) { Text("Paste clip") }
                    }
                    if (clip != null) {
                        TextButton({ replacement.launch(timelineMediaTypes) }) { Text("Replace clip source") }
                        if (clip.imageMime != null) {
                            var seconds by remember(clip.startMs, clip.endMs) { mutableStateOf(((clip.endMs - clip.startMs) / 1000.0).toString()) }
                            val ms = seconds.toDoubleOrNull()?.takeIf { it in .033..600.0 }?.times(1000)?.toLong()
                            OutlinedTextField(seconds, { seconds = it.take(8) }, label = { Text("Still duration · seconds") }, singleLine = true)
                            TextButton({
                                focus.clearFocus()
                                ms?.let { length ->
                                    val end = clip.startMs + length
                                    replace(clip.copy(durationMs = maxOf(clip.durationMs, end), endMs = end))
                                }
                            }, enabled = ms != null && ms != clip.endMs - clip.startMs) { Text("Set still duration") }
                        } else {
                            TextButton({
                                val local = (player.currentPosition - clipOffset).coerceIn(0, clip.lengthMs)
                                player.pause()
                                capturingStill = true
                                scope.launch {
                                    try {
                                        val (file, still) = withContext(Dispatchers.IO) { freezeFrame(context, clip, local) }
                                        if (latestProject.id != project.id || latestProject.clips != clips) {
                                            file.delete()
                                            report("The timeline changed. Capture the frame again.")
                                        } else {
                                            val pieces = insertFreeze(clip, local, still)
                                            commit(latestProject.copy(clips = clips.take(index) + pieces + clips.drop(index + 1)))
                                            selection = index + pieces.indexOf(still)
                                        }
                                    } catch (failure: Exception) { report(failure.message ?: "Could not freeze the frame") }
                                    finally { capturingStill = false }
                                }
                            }, enabled = !capturingStill && clips.size <= 28) { Text(if (capturingStill) "Capturing frame…" else "Freeze source frame") }
                        }
                        VideoActions {
                            FilterChip(clip.style.flipX, { replace(clip.copy(style = clip.style.copy(flipX = !clip.style.flipX))) }, { Text("Mirror horizontally") })
                            FilterChip(clip.style.flipY, { replace(clip.copy(style = clip.style.copy(flipY = !clip.style.flipY))) }, { Text("Mirror vertically") })
                        }
                    }
                }
                if (tool == "Frame" && clip != null) VideoFramingPanel(clip.style.frame) { replace(clip.copy(style = clip.style.copy(frame = it))) }
                if (tool == "Timing" && clip != null) {
                        Text("Reverse playback", style = MaterialTheme.typography.titleMedium)
                        Text("Up to 8 seconds, 24 fps and a 720 px long edge. Source audio plays backward.",
                            style = MaterialTheme.typography.bodySmall)
                        if (groupJob == null) OutlinedButton({
                            group(index, 1, 0) { listOf(reverseClip(context, clip)) }
                        }, enabled = clip.lengthMs in 40..MAX_REVERSE_MS && clip.canNest()) { Text("Reverse clip") }
                        else TextButton({ groupJob?.cancel() }) { Text("Cancel render") }
                        VideoValueSlider("Base playback speed", clip.style.speed, .1f..10f) { replace(clip.copy(style = clip.style.copy(speed = it))) }
                        VideoSpeedPanel(clip, { (player.currentPosition - clipOffset).coerceIn(0, clip.lengthMs) },
                            { player.seekTo(clipOffset + it) }, ::replace)
                }
                if (tool == "Markers" && clip != null) {
                        key(index,clip.source) { AudioLandmarkPanel(clip,{player.currentPosition-clipOffset},30-clips.size,
                            {marks -> replace(clip.copy(style=clip.style.copy(markers=marks)))},
                            {cuts -> val parts=(listOf(clip.startMs)+cuts+clip.endMs).zipWithNext { a,b -> clip.copy(startMs=a,endMs=b) }
                                update(clips.take(index)+parts+clips.drop(index+1)) }) }
                        VideoActions {
                            TextButton({
                                val time = clip.sourceTime(player.currentPosition - clipOffset)
                                replace(clip.copy(style = clip.style.copy(markers = (clip.style.markers + time).distinct().sorted())))
                            }, enabled = clip.style.markers.size < 128) { Text("Add marker") }
                            FilterChip(snap, { snap = !snap }, { Text("Snap split to marker") })
                        }
                        VideoActions {
                            clip.style.markers.filter { it in clip.startMs..clip.endMs }.forEach { time ->
                                InputChip(false, { player.seekTo(clipOffset + clip.timelineOffset(time)) }, { Text("${time} ms") })
                                TextButton({ replace(clip.copy(style = clip.style.copy(markers = clip.style.markers - time))) }) { Text("Remove ${time} ms") }
                            }
                        }
                }
                if (tool == "Titles" && clip != null) {
                    var title by remember(index, clip.title) { mutableStateOf(clip.title) }
                    OutlinedTextField(title, { title = it.take(80) }, label = { Text("Clip title overlay") }, singleLine = true)
                    VideoActions {
                        TextButton({ focus.clearFocus(); replace(clip.copy(title = title)) }, enabled = title != clip.title) { Text("Save title") }
                    }
                    if (clip.title.isNotBlank()) {
                        Text("Title animation")
                        VideoActions {
                            listOf("Still", "Typewriter", "Fade", "Slide", "Zoom").forEach { animation ->
                                FilterChip(clip.titleAnimation == animation, { replace(clip.copy(titleAnimation = animation)) }, { Text(animation) })
                            }
                        }
                        if (clip.titleAnimation != "Still") {
                            var intro by remember(clip) { mutableFloatStateOf(clip.introMs.toFloat()) }
                            Text("Entrance duration  ${intro.toInt()} ms")
                            Slider(intro, { intro = it }, valueRange = 100f..3000f,
                                onValueChangeFinished = { replace(clip.copy(introMs = intro.toLong())) })
                        }
                    }
                }
                if(tool=="Titles" && clip!=null)key(index,clip.source){SubtitlesPanel(clip,{(player.currentPosition-clipOffset).coerceIn(0,clip.lengthMs)},{replace(clip.copy(style=clip.style.copy(subtitles=it)))},report)}
                if(tool in listOf("Effects", "Color") && clip!=null)ClipEffectStack(clip,clip.style.effects, initiallyOpen = tool == "Effects"){replace(clip.copy(style=clip.style.copy(effects=it)))}
                if (tool == "Color" && clip != null) {
                        key(index,clip.source){ VideoLutPanel(clip.style,{lut,name,strength ->
                            replace(clip.copy(style=clip.style.copy(lut=lut,lutName=name,lutStrength=strength)))
                        },report) }
                        FilterChip(clip.saturation == 0f, { replace(clip.copy(saturation = if (clip.saturation == 0f) 1f else 0f)) }, { Text("Monochrome") })
                    VideoActions { listOf("Original", "Negative", "Soft focus", "Warm", "Cool").forEach { look ->
                        FilterChip(clip.style.look == look, { replace(clip.copy(style = clip.style.copy(look = look))) }, { Text(look) })
                    } }
                    var brightness by remember(clip) { mutableFloatStateOf(clip.brightness) }
                    var contrast by remember(clip) { mutableFloatStateOf(clip.contrast) }
                    Text("Clip brightness  ${"%.2f".format(brightness)}")
                    Slider(brightness, { brightness = it }, valueRange = -.9f..0.9f,
                        onValueChangeFinished = { replace(clip.copy(brightness = brightness)) })
                    Text("Clip contrast  ${"%.2f".format(contrast)}")
                    Slider(contrast, { contrast = it }, valueRange = -.9f..0.9f,
                        onValueChangeFinished = { replace(clip.copy(contrast = contrast)) })
                }
                if (tool == "Overlay") {
                    VideoLayersPanel(overlays, clips.sumOf { it.lengthMs }, { requested, image ->
                        replaceLayer = requested
                        overlayPicker.launch(if (image) arrayOf("image/jpeg", "image/png", "image/webp") else arrayOf("video/*"))
                    }, { commit(project.copy(overlays = it)) })
                }
                if (tool == "Audio") {
                    if (clip != null) {
                        Text("Clip ${index + 1} audio")
                        key(index,clip.source){ClipAudioActions(project,index,{latestProject},commit,report)}
                        if (clip.hasAudio) VideoValueSlider("Source gain", clip.style.gain, 0f..2f) { replace(clip.copy(style = clip.style.copy(gain = it))) }
                        if (clip.hasAudio) FilterChip(clip.mute, { replace(clip.copy(mute = !clip.mute)) }, { Text("Mute audio") })
                        else Text("This source has no audio track.")
                    }
                    Heading("Audio tracks")
                    NarrationControls(clips.isNotEmpty() && tracks.size < 4,{track -> commit(project.copy(audioTracks=tracks+track))},report)
                    VoiceoverControls(clips.isNotEmpty() && tracks.size < 4, {player.pause()},
                        {track -> commit(project.copy(audioTracks=tracks+track))},report)
                    tracks.forEachIndexed { trackIndex, track ->
                        Text(track.title, style = MaterialTheme.typography.titleMedium)
                        AudioWaveform(track)
                        var gain by remember(track) { mutableFloatStateOf(track.volume) }
                        var start by remember(track) { mutableFloatStateOf(track.startMs.toFloat()) }
                        fun updateTrack(updated: AudioTrack) {
                            commit(project.copy(audioTracks = tracks.toMutableList().apply { set(trackIndex, updated) }))
                        }
                        Text("Track volume  ${(gain * 100).toInt()}%")
                        VideoActions {
                            FilterChip(track.muted,{updateTrack(track.copy(muted=!track.muted))},{Text("Mute track")})
                            FilterChip(track.solo,{updateTrack(track.copy(solo=!track.solo))},{Text("Solo track")})
                        }
                        var pan by remember(track){mutableFloatStateOf(track.pan)}
                        Text("Pan  ${(pan*100).toInt()}")
                        Slider(pan,{pan=it},valueRange=-1f..1f,onValueChangeFinished={updateTrack(track.copy(pan=pan))})
                        Slider(gain, { gain = it }, onValueChangeFinished = { updateTrack(track.copy(volume = gain)) })
                        Text("Start from  ${"%.2f".format(start / 1000f)} s")
                        Slider(start, { start = it }, valueRange = 0f..maxOf(1f, (track.endMs - 1).toFloat()),
                            onValueChangeFinished = { updateTrack(track.copy(startMs = start.toLong().coerceIn(0, track.endMs - 1))) })
                        TrackAutomation(track,{player.currentPosition},::updateTrack,report)
                        AudioRackPanel(track.rack){updateTrack(track.copy(rack=it))}
                        AudioTimingControls(track, clips.sumOf {it.lengthMs}, ::updateTrack)
                        TextButton({
                            val split=player.currentPosition-track.offsetMs
                            if(split !in 1 until (track.endMs-track.startMs))report("Move the playhead into this track before splitting.")
                            else {
                                val cut=track.startMs+split
                                val updated=tracks.toMutableList()
                                updated[trackIndex]=track.copy(endMs=cut,fadeOutMs=0)
                                updated.add(trackIndex+1,track.copy(startMs=cut,offsetMs=track.offsetMs+split,fadeInMs=0))
                                commit(project.copy(audioTracks=updated))
                            }
                        },enabled=tracks.size<4){Text("Split audio at playhead")}
                        val nextTrack=tracks.getOrNull(trackIndex+1)
                        val joined=nextTrack?.let {mergeAudioSlices(track,it)}
                        if(joined!=null)TextButton(onClick={
                            val updated=tracks.toMutableList().apply{set(trackIndex,joined);removeAt(trackIndex+1)}
                            commit(project.copy(audioTracks=updated))
                        }){Text("Merge adjacent audio slices")}
                        TextButton({ commit(project.copy(audioTracks = tracks.toMutableList().apply { removeAt(trackIndex) })) }) {
                            Text("Remove audio track ${trackIndex + 1}")
                        }
                    }
                    OutlinedButton({ audioPicker.launch(arrayOf("audio/*", "video/*")) }, enabled = tracks.size < 4 && clips.isNotEmpty()) {
                        Text("Add audio track")
                    }
                }
            }
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize().imePadding()) {
        val availableWidth = maxWidth
        val availableHeight = maxHeight
        if (availableWidth >= 600.dp && availableWidth > availableHeight * 1.35f) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1.15f)) { dock((availableHeight - 192.dp).coerceIn(54.dp, 370.dp)) }
                Box(Modifier.weight(1f)) { inspector() }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                dock(minOf(availableWidth * .5625f, availableHeight * .30f).coerceIn(64.dp, 320.dp))
                Surface(modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.surface) { inspector() }
            }
        }
    }
}
