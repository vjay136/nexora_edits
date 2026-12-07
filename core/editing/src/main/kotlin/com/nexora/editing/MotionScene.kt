package com.nexora.editing

data class Pose(val x: Float=.5f,val y: Float=.5f,val scale: Float=1f,val angle: Float=0f,val alpha: Float=1f,
    val stretchX:Float=1f,val stretchY:Float=1f,val anchorX:Float=0f,val anchorY:Float=0f,
    val maskX:Float=0f,val maskY:Float=0f,val maskSize:Float=.15f) {
    init {
        require(stretchX in .1f..3f && stretchY in .1f..3f && anchorX in -1f..1f && anchorY in -1f..1f)
        require(maskX in -1f..1f && maskY in -1f..1f && maskSize in .01f..1f)
        require(x in 0f..1f && y in 0f..1f && scale in .1f..3f && angle in -360f..360f && alpha in 0f..1f) }
}
enum class Easing { Linear, EaseIn, EaseOut, Smooth }
data class MotionKey(val timeMs: Int,val pose: Pose,val easing: Easing=Easing.Linear)
val titleEffects=listOf("Still","Fade","Slide","Zoom","Bounce","Typewriter","Pop","Word by word","Karaoke","Wipe","Neon flicker","Glitch","Wave","Elastic")

data class MotionLayer(val id:String,val kind:String,val text:String="",val color:Int=0xffc6b7ff.toInt(),
    val keys:List<MotionKey> = listOf(MotionKey(0,Pose())), val source:String="", val parentId:String="", val visible:Boolean=true, val mask:String="None",
    val titleEffect:String="Still",val titleDuration:Int=800,val titleDelay:Int=0,
    val stroke:List<BrushPoint> = emptyList(),val strokeWidth:Float=.025f,val trace:Boolean=false) {
    init {require(stroke.size<=1024 && strokeWidth in .002f..0.2f && stroke.all {it.x in 0f..1f && it.y in 0f..1f});require(titleEffect in titleEffects && titleDuration in 50..30000 && titleDelay in 0..30000);require(mask in listOf("None","Circle","Box"));require(kind in listOf("Circle","Rectangle","Text","Image","GIF","Star","Arrow","Heart","Frame","Drawing") && keys.isNotEmpty() && keys.first().timeMs>=0)
        require(keys.zipWithNext().all { (a,b)->a.timeMs<b.timeMs })}
    fun at(time:Int):Pose {
        val index=keys.indexOfFirst {it.timeMs>time}
        if(index==0)return keys.first().pose
        if(index<0)return keys.last().pose
        val a=keys[index-1];val b=keys[index]
        val t=(time-a.timeMs).toFloat()/(b.timeMs-a.timeMs)
        val u=when(a.easing){Easing.Linear->t;Easing.EaseIn->t*t;Easing.EaseOut->1f-(1f-t)*(1f-t);Easing.Smooth->t*t*(3f-2f*t)}
        fun mix(x:Float,y:Float)=x+(y-x)*u
        return Pose(mix(a.pose.x,b.pose.x),mix(a.pose.y,b.pose.y),mix(a.pose.scale,b.pose.scale),mix(a.pose.angle,b.pose.angle),mix(a.pose.alpha,b.pose.alpha),
            mix(a.pose.stretchX,b.pose.stretchX),mix(a.pose.stretchY,b.pose.stretchY),mix(a.pose.anchorX,b.pose.anchorX),mix(a.pose.anchorY,b.pose.anchorY),
            mix(a.pose.maskX,b.pose.maskX),mix(a.pose.maskY,b.pose.maskY),mix(a.pose.maskSize,b.pose.maskSize))
    }
    fun follow(points:List<BrushPoint>,start:Int,end:Int):MotionLayer {
        require(points.size>=2 && end>start && parentId.isEmpty())
        val steps=minOf(points.lastIndex,100,end-start)
        val keysAlongPath=(0..steps).map { i ->
            val point=points[(i.toLong()*points.lastIndex/steps).toInt()]
            val time=start+(i.toLong()*(end-start)/steps).toInt()
            MotionKey(time,at(time).copy(x=point.x,y=point.y))
        }
        return copy(keys=keys.filter { it.timeMs<start || it.timeMs>end }.plus(keysAlongPath).sortedBy {it.timeMs})
    }

    fun key(time:Int,pose:Pose,easing:Easing=keys.lastOrNull {it.timeMs<=time}?.easing ?: Easing.Linear)=
        copy(keys=(keys.filter {it.timeMs!=time}+MotionKey(time,pose,easing)).sortedBy {it.timeMs})
}
data class MotionScene(val duration:Int=2000,val background:Int=0xff171824.toInt(),val layers:List<MotionLayer> = emptyList(),
    val width:Int=384,val height:Int=384,val pingPong:Boolean=false,val optimizeGif:Boolean=false,val preservePalette:Boolean=false) {
    init {require(duration in 250..30000 && width in 16..1024 && height in 16..1024)
        require(layers.none { it.id.isBlank() })
        layers.forEach { ancestors(it) }
        require(layers.map {it.id}.distinct().size==layers.size && layers.all {it.keys.last().timeMs<=duration})}

    val playbackDuration: Int get() = if (pingPong) duration*2 else duration
    fun timeAtPlayback(elapsed: Int): Int {
        val time=elapsed.coerceIn(0,playbackDuration)
        return if (time>duration) duration*2-time else time
    }

    fun ancestors(layer: MotionLayer): List<MotionLayer> {
        val chain = mutableListOf<MotionLayer>()
        val visited = mutableSetOf(layer.id)
        var parent = layer.parentId
        while (parent.isNotEmpty()) {
            require(visited.add(parent)) { "Motion layer parenting cycle" }
            val next = layers.firstOrNull { it.id == parent } ?: error("Missing parent layer")
            chain.add(next)
            parent = next.parentId
        }
        return chain.asReversed()
    }
}
