package com.nexora.edits

import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nexora.editing.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import java.util.UUID
import kotlin.math.roundToInt

@Composable
internal fun MotionStudio(project: Project, commit: (Project)->Unit, canUndo: Boolean, canRedo: Boolean, undo: ()->Unit, redo: ()->Unit,
    exported: (android.net.Uri)->Unit, report: (String)->Unit) {
    val scene = requireNotNull(project.motion)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selection by rememberSaveable { mutableStateOf(scene.layers.lastOrNull()?.id) }
    val layer = scene.layers.find { it.id == selection } ?: scene.layers.lastOrNull()
    var time by rememberSaveable { mutableIntStateOf(0) }
    val cursor = time.coerceIn(0,scene.duration)
    var running by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("Layers") }
    var drawMode by remember {mutableStateOf("")}
    val traced=remember {mutableStateListOf<BrushPoint>()}
    var pending by remember(layer,cursor) { mutableStateOf<Pose?>(null) }
    val pose = pending ?: layer?.at(cursor) ?: Pose()
    val display = if (pending == null || layer == null) scene else scene.copy(layers=scene.layers.map { if(it.id==layer.id) it.key(cursor,pose) else it })
    fun save(value: MotionScene) = commit(project.copy(motion=value))
    fun update(value: MotionLayer) { save(scene.copy(layers=scene.layers.map { if(it.id==value.id) value else it })) }
    fun applyPose(value: Pose) { layer?.let { update(it.key(cursor,value)) }; pending=null }
    val sources=scene.layers.filter {it.kind=="Image" || it.kind=="GIF"}.map {it.source to it.kind}.distinct()
    var assets by remember {mutableStateOf<Map<String,MotionMedia>>(emptyMap())}
    LaunchedEffect(sources){
        val keep=assets.filterKeys {id->sources.any {it.first==id}}.toMutableMap()
        for((source,kind) in sources) if(source !in keep){
            try {keep[source]=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){loadMotionMedia(context,source,kind)}}
            catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Unable to open layer media")}
        }
        assets=keep
    }
    val newest by rememberUpdatedState(scene)
    var pickKind by rememberSaveable {mutableStateOf("Image")}
    val pick=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null) scope.launch {
            try {
                val kind=pickKind
                val item=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
                    context.contentResolver.takePersistableUriPermission(uri,android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    loadMotionMedia(context,uri.toString(),kind)
                }
                val next=MotionLayer(UUID.randomUUID().toString(),kind,source=uri.toString())
                assets=assets+(next.source to item);save(newest.copy(layers=newest.layers+next));selection=next.id
            } catch(e:CancellationException){throw e}catch(e:Exception){report(e.message ?: "Unable to import media")}
        }
    }
    var outputJob by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var fps by rememberSaveable { mutableIntStateOf(studioPrefs(context).getInt("motionFps",15)) }
    var loop by rememberSaveable { mutableStateOf(studioPrefs(context).getBoolean("motionLoop",true)) }
    LaunchedEffect(running,scene.duration,scene.pingPong) {
        if (running) {
            val start = SystemClock.elapsedRealtime() - (if(cursor==scene.duration) 0 else cursor)
            while (running) {
                val elapsed=(SystemClock.elapsedRealtime()-start).toInt()
                time=scene.timeAtPlayback(elapsed)
                if(elapsed>=scene.playbackDuration) running=false else delay(16)
            }
        }
    }
    val inspector: @Composable (Modifier)->Unit = { modifier ->
        Column(modifier.background(creativePanel)) {
            var menu by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().padding(horizontal=12.dp)) {
                CreativeTab("Tools · $tab ▾",true,{menu=true},Modifier.fillMaxWidth(),R.drawable.studio_layers)
                DropdownMenu(menu,{menu=false}) { listOf("Layers","Animate","Canvas","Export").forEach { name ->
                    DropdownMenuItem({Text(name)},{tab=name;menu=false;drawMode="";traced.clear()})
                } }
            }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement=Arrangement.spacedBy(6.dp)) {
                when(tab) {
                    "Layers" -> {
                        OutlinedButton({running=false;drawMode=if(drawMode=="Drawing") "" else "Drawing";traced.clear()}) {
                            Text(if(drawMode=="Drawing") "Cancel drawing" else "Draw a stroke")
                        }
                        if(drawMode=="Drawing") Text("Draw on the preview to add a layer.")
                        WrapActions { listOf("Text","Circle","Rectangle","Star","Heart","Arrow","Frame").forEach { kind ->
                            OutlinedButton({ val next=MotionLayer(UUID.randomUUID().toString(),kind,if(kind=="Text") "Title" else "")
                                save(scene.copy(layers=scene.layers+next));selection=next.id }) { Text("Add "+kind) }
                        } }
                        WrapActions {listOf("Image","GIF").forEach {kind->
                            OutlinedButton({pickKind=kind;pick.launch(arrayOf(if(kind=="GIF") "image/gif" else "image/*"))}){Text("Import $kind")}
                        }}
                        scene.layers.asReversed().forEachIndexed { i,row ->
                            FilterChip(layer?.id==row.id,{selection=row.id},{Text("${scene.layers.size-i} · ${row.text.ifBlank { row.kind }}")})
                        }
                        if(layer!=null) {
                            TextButton({update(layer.copy(visible=!layer.visible))}) { Text(if(layer.visible) "Hide layer" else "Show layer") }
                            if(scene.layers.size>1){
                                Text("Parent layer")
                                WrapActions {
                                    FilterChip(layer.parentId.isEmpty(),{update(layer.copy(parentId=""))},{Text("Canvas")})
                                    scene.layers.filter { it.id!=layer.id && layer !in scene.ancestors(it) }.forEach { parent ->
                                        FilterChip(layer.parentId==parent.id,{update(layer.copy(parentId=parent.id))},{Text("${scene.layers.indexOf(parent)+1} · ${parent.text.ifBlank { parent.kind }}")})
                                    }
                                }
                            }
                            if(layer.kind=="Drawing"){
                                FilterChip(layer.trace,{update(layer.copy(trace=!layer.trace))},{Text("Animate handwriting")})
                                var thickness by remember(layer){mutableFloatStateOf(layer.strokeWidth)}
                                MotionValue("Stroke width",thickness,.002f..0.2f,{thickness=it},{update(layer.copy(strokeWidth=thickness))})
                                if(layer.trace){
                                    var duration by remember(layer){mutableFloatStateOf(layer.titleDuration.toFloat())}
                                    MotionValue("Draw duration (ms)",duration,50f..30000f,{duration=it},{update(layer.copy(titleDuration=duration.roundToInt()))})
                                }
                            }
                            if(layer.kind=="Text") {
                                var text by remember(layer.id,layer.text){ mutableStateOf(layer.text) }
                                OutlinedTextField(text,{text=it.take(500)},Modifier.fillMaxWidth(),label={Text("Layer text")})
                                Button({update(layer.copy(text=text))},enabled=text!=layer.text){Text("Apply text")}
                                var choosing by remember {mutableStateOf(false)}
                                Box {
                                    OutlinedButton({choosing=true}){Text("Text animation · ${layer.titleEffect}")}
                                    DropdownMenu(choosing,{choosing=false}) { titleEffects.forEach { mode ->
                                        DropdownMenuItem({Text(mode)},{update(layer.copy(titleEffect=mode));choosing=false})
                                    } }
                                }
                                if(layer.titleEffect!="Still"){
                                    var delay by remember(layer) {mutableFloatStateOf(layer.titleDelay.toFloat())}
                                    var duration by remember(layer) {mutableFloatStateOf(layer.titleDuration.toFloat())}
                                    MotionValue("Start delay (ms)",delay,0f..scene.duration.toFloat(),{delay=it},{update(layer.copy(titleDelay=delay.roundToInt()))})
                                    MotionValue("Entrance duration (ms)",duration,50f..30000f,{duration=it},{update(layer.copy(titleDuration=duration.roundToInt()))})
                                }
                            }
                            if(layer.kind!="Image" && layer.kind!="GIF") ColorPickerButton(layer.color){update(layer.copy(color=it))}
                            WrapActions { listOf("Lilac" to 0xffc6b7ff,"Mint" to 0xff77dbb5,"Gold" to 0xffffc86b,"White" to 0xffffffff).forEach { (name,color) ->
                                FilterChip(layer.color==color.toInt(),{update(layer.copy(color=color.toInt()))},{Text(name)})
                            } }
                            WrapActions {
                                TextButton({save(scene.copy(layers=scene.layers.filter { it.id!=layer.id }+layer))}, enabled=scene.layers.last()!=layer){ Text("Bring to front") }
                                TextButton({val copy=layer.copy(id=UUID.randomUUID().toString());save(scene.copy(layers=scene.layers+copy));selection=copy.id}){Text("Duplicate")}
                                TextButton({save(scene.copy(layers=scene.layers.filter { it.id!=layer.id }.map { if(it.parentId==layer.id) it.copy(parentId=layer.parentId) else it }))}){Text("Remove")}
                            }
                        }
                    }
                    "Animate" -> if(layer==null) Text("Add a layer to animate it.") else {
                        if(layer.parentId.isEmpty() && cursor<scene.duration) {
                            OutlinedButton({running=false;drawMode=if(drawMode=="Path") "" else "Path";traced.clear()}){Text(if(drawMode=="Path")"Cancel path" else "Draw motion path")}
                            if(drawMode=="Path")Text("Draw on the preview. The path replaces keyframes from the playhead to the end.")
                        }
                        Text("Keyframes · ${layer.kind}")
                        MotionKeyGraph(layer,scene.duration,cursor){running=false;time=it}
                        WrapActions { layer.keys.forEach { key -> FilterChip(cursor==key.timeMs,{running=false;time=key.timeMs},{Text("${key.timeMs} ms")}) } }
                        WrapActions {
                            Button({applyPose(pose)},enabled=layer.keys.none {it.timeMs==cursor}){Text("Add keyframe")}
                            TextButton({update(layer.copy(keys=layer.keys.filter {it.timeMs!=cursor}))},enabled=layer.keys.size>1 && layer.keys.any { it.timeMs==cursor }){Text("Remove keyframe")}
                        }
                        var pickedKey by remember(layer.id) { mutableStateOf<MotionKey?>(null) }
                        val currentKey=layer.keys.find { it.timeMs==cursor }
                        WrapActions {
                            TextButton({ pickedKey=currentKey },enabled=currentKey!=null){Text("Copy keyframe")}
                            val copied=pickedKey
                            if(copied!=null && copied in layer.keys){
                                TextButton({update(layer.key(cursor,copied.pose,copied.easing));pickedKey=null},enabled=currentKey==null){Text("Paste at playhead")}
                                TextButton({update(layer.key(cursor,copied.pose,copied.easing).let { placed -> placed.copy(keys=placed.keys.filter { it.timeMs!=copied.timeMs }) });pickedKey=null},enabled=currentKey==null){Text("Move to playhead")}
                            }
                        }
                        val currentEase=layer.keys.lastOrNull { it.timeMs<=cursor }?.easing ?: Easing.Linear
                        WrapActions { Easing.entries.forEach { e -> FilterChip(currentEase==e,{update(layer.key(cursor,pose,e))},{Text(e.name)}) } }
                        MotionValue("Position X",pose.x,0f..1f,{pending=pose.copy(x=it)},{applyPose(pose)})
                        MotionValue("Position Y",pose.y,0f..1f,{pending=pose.copy(y=it)},{applyPose(pose)})
                        MotionValue("Scale",pose.scale,.1f..3f,{pending=pose.copy(scale=it)},{applyPose(pose)})
                        MotionValue("Scale X",pose.stretchX,.1f..3f,{pending=pose.copy(stretchX=it)},{applyPose(pose)})
                        MotionValue("Scale Y",pose.stretchY,.1f..3f,{pending=pose.copy(stretchY=it)},{applyPose(pose)})
                        MotionValue("Anchor X",pose.anchorX,-1f..1f,{pending=pose.copy(anchorX=it)},{applyPose(pose)})
                        MotionValue("Anchor Y",pose.anchorY,-1f..1f,{pending=pose.copy(anchorY=it)},{applyPose(pose)})
                        Text("Layer mask")
                        WrapActions { listOf("None","Circle","Box").forEach { mode ->
                            FilterChip(layer.mask==mode,{update(layer.copy(mask=mode))},{ Text(mode) })
                        } }
                        if(layer.mask!="None") {
                            MotionValue("Mask X",pose.maskX,-1f..1f,{pending=pose.copy(maskX=it)},{applyPose(pose)})
                            MotionValue("Mask Y",pose.maskY,-1f..1f,{pending=pose.copy(maskY=it)},{applyPose(pose)})
                            MotionValue("Mask size",pose.maskSize,.01f..1f,{pending=pose.copy(maskSize=it)},{applyPose(pose)})
                        }
                        MotionValue("Rotation",pose.angle,-360f..360f,{pending=pose.copy(angle=it)},{applyPose(pose)})
                        MotionValue("Opacity",pose.alpha,0f..1f,{pending=pose.copy(alpha=it)},{applyPose(pose)})
                    }
                    "Canvas" -> {
                        Text("Duration")
                        WrapActions { listOf(1000,2000,3000,5000,10000).forEach { d ->
                            FilterChip(scene.duration==d,{running=false;time=cursor.coerceAtMost(d);save(scene.copy(duration=d))},{Text("${d/1000} s")},
                                enabled=scene.layers.all {it.keys.last().timeMs<=d})
                        } }
                        FilterChip(scene.pingPong,{running=false;save(scene.copy(pingPong=!scene.pingPong))},{Text("Ping-pong playback")})
                        var dimensions by remember {mutableStateOf(false)}
                        Text("Dimensions")
                        WrapActions { listOf(384 to 384,512 to 288,288 to 512,640 to 360).forEach { (w,h) ->
                            FilterChip(scene.width==w && scene.height==h,{save(scene.copy(width=w,height=h))},{Text("$w × $h")})
                        } }
                        OutlinedButton({dimensions=true}){Text("Custom canvas")}
                        if(dimensions){
                            var width by remember {mutableStateOf(scene.width.toString())}
                            var height by remember {mutableStateOf(scene.height.toString())}
                            val w=width.toIntOrNull();val h=height.toIntOrNull()
                            AlertDialog(onDismissRequest={dimensions=false},title={Text("Canvas dimensions")},text={
                                Column {
                                    OutlinedTextField(width,{width=it.filter(Char::isDigit).take(4)},Modifier.fillMaxWidth(),label={Text("Width in pixels")},singleLine=true)
                                    OutlinedTextField(height,{height=it.filter(Char::isDigit).take(4)},Modifier.fillMaxWidth(),label={Text("Height in pixels")},singleLine=true)
                                    Text("16–1024 pixels per side")
                                }
                            },confirmButton={TextButton(enabled=w!=null && w in 16..1024 && h!=null && h in 16..1024,onClick={
                                save(scene.copy(width=w!!,height=h!!));dimensions=false
                            }){Text("Apply")}},dismissButton={TextButton({dimensions=false}){Text("Cancel")}})
                        }
                        WrapActions { listOf("Ink" to 0xff171824,"Paper" to 0xfff1e8dd,"Forest" to 0xff19473b).forEach { (name,color) ->
                            FilterChip(scene.background==color.toInt(),{save(scene.copy(background=color.toInt()))},{Text(name)})
                        } }
                    }
                    "Export" -> {
                        Text("Animated GIF · ${scene.width} × ${scene.height}")
                        WrapActions { listOf(6,12,15,24).forEach { n -> FilterChip(fps==n,{fps=n},{Text("$n fps")}) } }
                        FilterChip(scene.optimizeGif,{save(scene.copy(optimizeGif=!scene.optimizeGif))},{Text("Compress unchanged regions")})
                        FilterChip(scene.preservePalette,{save(scene.copy(preservePalette=!scene.preservePalette))},{Text("Preserve layer colors")})
                        FilterChip(loop,{loop=!loop},{Text("Loop animation")})
                        if(outputJob!=null) { LinearProgressIndicator(progress={progress});TextButton({outputJob?.cancel()}){Text("Cancel export")} }
                        else Button({progress=0f; outputJob=scope.launch {
                            try { exported(exportMotion(context,project,fps,loop){progress=it}) }
                            catch(e: CancellationException){throw e} catch(e: Exception){report(e.message ?: "Animation export failed")}
                            finally { outputJob=null }
                        } }, enabled=scene.layers.isNotEmpty()) {Text("Save GIF to gallery")}
                    }
                }
            }
        }
    }
    val monitor: @Composable (Modifier)->Unit = { modifier ->
        Column(modifier.background(creativePanel), horizontalAlignment=Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).fillMaxWidth().background(CreativeInk),contentAlignment=Alignment.Center) {
                val apply by rememberUpdatedState(::applyPose)
                val current by rememberUpdatedState(pose)
                Canvas(Modifier.aspectRatio(scene.width.toFloat()/scene.height).semantics {contentDescription="Motion preview"}
                    .pointerInput(scene,layer?.id,cursor,running,drawMode) {
                        if(drawMode.isNotEmpty()) {
                            fun point(x:Float,y:Float)=BrushPoint((x/size.width).coerceIn(0f,1f),(y/size.height).coerceIn(0f,1f))
                            detectDragGestures(onDragStart={traced.clear();traced.add(point(it.x,it.y))},onDragCancel={traced.clear()},onDragEnd={
                                val points=traced.toList()
                                if(points.isNotEmpty() && drawMode=="Drawing"){
                                    val next=MotionLayer(UUID.randomUUID().toString(),"Drawing",stroke=points)
                                    save(scene.copy(layers=scene.layers+next));selection=next.id
                                } else if(drawMode=="Path" && layer!=null && points.size>1 && scene.duration>cursor) update(layer.follow(points,cursor,scene.duration))
                                traced.clear();drawMode=""
                            }) { change,_ -> change.consume();if(traced.size<1024)traced.add(point(change.position.x,change.position.y)) }
                            return@pointerInput
                        }
                        if(layer==null || running) return@pointerInput
                        var drag=current
                        detectDragGestures(onDragStart={drag=current},onDragEnd={apply(drag)},onDragCancel={pending=null}) { change,delta ->
                            change.consume()
                            val parents=scene.ancestors(layer).map { it.at(cursor) }
                            var dx=delta.x.toDouble()
                            var dy=delta.y.toDouble()
                            for(parent in parents) {
                                val angle=Math.toRadians(-parent.angle.toDouble())
                                val x=(dx*kotlin.math.cos(angle)-dy*kotlin.math.sin(angle))/(parent.scale*parent.stretchX)
                                dy=(dx*kotlin.math.sin(angle)+dy*kotlin.math.cos(angle))/(parent.scale*parent.stretchY)
                                dx=x
                            }
                            drag=drag.copy(x=(drag.x+dx.toFloat()/size.width).coerceIn(0f,1f),y=(drag.y+dy.toFloat()/size.height).coerceIn(0f,1f));pending=drag
                        }
                    }) {
                        val native=drawContext.canvas.nativeCanvas
                        drawMotion(native,display,cursor,size.width,size.height,assets)
                        if(traced.isNotEmpty()) {
                            val mark=native.save()
                            native.translate(size.width/2,size.height/2)
                            val pen=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {color=android.graphics.Color.WHITE}
                            drawMotionStroke(native,traced,size.width,size.height,pen,.015f,1f)
                            native.restoreToCount(mark)
                        }
                    }
            }
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton({running=!running}){Text(if(running) "Pause" else "Play")}
                Slider(cursor.toFloat(),{running=false;time=it.roundToInt()},Modifier.weight(1f),valueRange=0f..scene.duration.toFloat())
                Text("${cursor} ms",Modifier.padding(8.dp))
            }
            EditorActions {TextButton(undo,enabled=canUndo){Text("Undo")};TextButton(redo,enabled=canRedo){Text("Redo")} }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if(maxWidth>maxHeight && maxWidth>=530.dp) Row {monitor(Modifier.weight(1.1f));inspector(Modifier.weight(1f))}
        else Column {monitor(Modifier.weight(1f));inspector(Modifier.weight(1f))}
    }
}

@Composable
private fun MotionValue(label: String,value: Float,range: ClosedFloatingPointRange<Float>,change:(Float)->Unit,save:()->Unit){
    Text("$label  "+ "%.2f".format(value))
    Slider(value,change,valueRange=range,onValueChangeFinished=save)
}
