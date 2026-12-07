package com.nexora.editing

import kotlin.math.*

data class PhotoRaster(
    val denoise: Float = 0f,
    val sharpen: Float = 0f,
    val sepia: Float = 0f,
    val posterize: Float = 0f,
    val key: String = "Off",
    val tolerance: Float = .18f,
    val feather: Float = .15f,
    val background: String = "Transparent",
    val grain: Float = 0f,
    val fade: Float = 0f,
)

/** Keeps original neighborhood rows ahead of in-place writes. Radius tracks the image long edge. */
fun applyPhotoRaster(width: Int, height: Int, effects: PhotoRaster,
    read: (Int, IntArray)->Unit, write: (Int, IntArray)->Unit) {
    val denoise=effects.denoise.coerceIn(0f,1f)
    val sharpen=effects.sharpen.coerceIn(0f,1f)
    val sepia=effects.sepia.coerceIn(0f,1f)
    val steps=2.0.pow(8.0-7.0*effects.posterize.coerceIn(0f,1f)).roundToInt()-1
    val green=effects.key=="Green"
    val keyed=green || effects.key=="Blue"
    val spatial=denoise>0 || sharpen>0
    val grain=effects.grain.coerceIn(0f,1f)
    val fade=effects.fade.coerceIn(0f,1f)
    if(!spatial && sepia==0f && steps==255 && !keyed && grain==0f && fade==0f) return
    val radius=if(spatial) max(1,(max(width,height)/1080f).roundToInt()) else 0
    val ring=Array(2*radius+1){IntArray(width)}
    val out=IntArray(width)
    val cutoff=32f+denoise*48f
    val background=when(effects.background) {
        "Black" -> 0
        "White" -> 255
        else -> -1
    }
    var loaded=-1
    for(y in 0 until height) {
        while(loaded<min(height-1,y+radius)) {
            loaded++
            read(loaded,ring[loaded%ring.size])
        }
        val center=ring[y%ring.size]
        for(x in 0 until width) {
            val pixel=center[x]
            var alpha=pixel ushr 24
            val baseR=pixel ushr 16 and 255
            val baseG=pixel ushr 8 and 255
            val baseB=pixel and 255
            var r=baseR.toFloat()
            var g=baseG.toFloat()
            var b=baseB.toFloat()
            if(spatial && alpha>0) {
                var smoothR=0f
                var smoothG=0f
                var smoothB=0f
                var smoothWeight=0f
                var blurR=0f
                var blurG=0f
                var blurB=0f
                var blurWeight=0f
                for(dy in -1..1) {
                    val row=ring[(y+dy*radius).coerceIn(0,height-1)%ring.size]
                    for(dx in -1..1) {
                        val sample=row[(x+dx*radius).coerceIn(0,width-1)]
                        val weight=(sample ushr 24)/255f
                        val sr=sample ushr 16 and 255
                        val sg=sample ushr 8 and 255
                        val sb=sample and 255
                        blurR+=sr*weight
                        blurG+=sg*weight
                        blurB+=sb*weight
                        blurWeight+=weight
                        val edge=max(abs(sr-baseR),max(abs(sg-baseG),abs(sb-baseB)))
                        val local=weight*(1f-edge/cutoff).coerceAtLeast(0f)
                        smoothR+=sr*local
                        smoothG+=sg*local
                        smoothB+=sb*local
                        smoothWeight+=local
                    }
                }
                r+=denoise*(smoothR/smoothWeight-r)+sharpen*1.8f*(r-blurR/blurWeight)
                g+=denoise*(smoothG/smoothWeight-g)+sharpen*1.8f*(g-blurG/blurWeight)
                b+=denoise*(smoothB/smoothWeight-b)+sharpen*1.8f*(b-blurB/blurWeight)
            }
            if(keyed) {
                val peak=max(baseR,max(baseG,baseB)).coerceAtLeast(1)
                val dominant=if(green) baseG else baseB
                val secondary=max(baseR,if(green) baseB else baseG)
                val distance=1f-(dominant-secondary).toFloat()/peak
                val keep=((distance-effects.tolerance)/effects.feather.coerceAtLeast(.001f)).coerceIn(0f,1f)
                if(background<0) alpha=(alpha*keep).roundToInt()
                else {
                    r=background+(r-background)*keep
                    g=background+(g-background)*keep
                    b=background+(b-background)*keep
                }
            }
            if(sepia>0f) {
                val sr=.393f*r+.769f*g+.189f*b
                val sg=.349f*r+.686f*g+.168f*b
                val sb=.272f*r+.534f*g+.131f*b
                r+=(sr-r)*sepia
                g+=(sg-g)*sepia
                b+=(sb-b)*sepia
            }
            if(fade>0f) {
                val slope=1f-fade*.43f
                r=r*slope+fade*52f
                g=g*slope+fade*52f
                b=b*slope+fade*52f
            }
            if(grain>0f) {
                // A deterministic monochrome field keeps saved projects reproducible across renders.
                var hash=x*73856093 xor (y*19349663)
                hash=(hash xor (hash ushr 16))*0x45d9f3b
                hash=hash xor (hash ushr 16)
                val noise=((hash and 65535)/65535f-.5f)*grain*48f
                r+=noise
                g+=noise
                b+=noise
            }
            fun channel(value: Float): Int {
                val clamped=value.coerceIn(0f,255f)
                return if(steps==255) clamped.roundToInt() else ((clamped*steps/255f).roundToInt()*255f/steps).roundToInt()
            }
            out[x]=if(alpha==0) 0 else (alpha shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
        }
        write(y,out)
    }
}
