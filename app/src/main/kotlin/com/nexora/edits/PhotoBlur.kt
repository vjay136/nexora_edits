package com.nexora.edits

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.min

/** Two sliding-window passes with alpha-weighted color and edge replication. */
internal fun blurPhotoRegion(source:Bitmap, requestedRadius:Int):Bitmap {
    val bitmap=checkNotNull(source.copy(Bitmap.Config.ARGB_8888,true))
    val length=maxOf(bitmap.width,bitmap.height)
    val input=IntArray(length)
    val output=IntArray(length)
    for(horizontal in listOf(true,false)) {
        val size=if(horizontal) bitmap.width else bitmap.height
        val lines=if(horizontal) bitmap.height else bitmap.width
        val radius=min(size,requestedRadius)
        val count=radius*2+1
        for(line in 0 until lines) {
            val x=if(horizontal) 0 else line
            val y=if(horizontal) line else 0
            val w=if(horizontal) size else 1
            val h=if(horizontal) 1 else size
            bitmap.getPixels(input,0,w,x,y,w,h)
            var alpha=0L
            var red=0L
            var green=0L
            var blue=0L
            fun add(index:Int,sign:Int) {
                val pixel=input[index.coerceIn(0,size-1)]
                val a=Color.alpha(pixel)*sign
                alpha+=a
                red+=Color.red(pixel)*a
                green+=Color.green(pixel)*a
                blue+=Color.blue(pixel)*a
            }
            for(i in -radius..radius) add(i,1)
            for(i in 0 until size) {
                output[i]=if(alpha==0L) Color.TRANSPARENT else Color.argb(((alpha+count/2)/count).toInt(),
                    ((red+alpha/2)/alpha).toInt(),((green+alpha/2)/alpha).toInt(),((blue+alpha/2)/alpha).toInt())
                add(i-radius,-1)
                add(i+radius+1,1)
            }
            bitmap.setPixels(output,0,w,x,y,w,h)
        }
    }
    return bitmap
}
