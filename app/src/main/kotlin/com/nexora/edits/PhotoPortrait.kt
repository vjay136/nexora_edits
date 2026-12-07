package com.nexora.edits

import android.graphics.Bitmap
import com.nexora.editing.BrushMode
import com.nexora.editing.portraitPixel

internal fun portraitRegion(source:Bitmap,mode:BrushMode,amount:Float,radius:Int):Bitmap {
    val spatial=mode==BrushMode.SmoothSkin || mode==BrushMode.EyeDetail
    val lowPass=if(spatial) blurPhotoRegion(source,radius) else null
    try {
        val output=checkNotNull(source.copy(Bitmap.Config.ARGB_8888,true))
        val row=IntArray(source.width)
        val blurred=if(lowPass!=null) IntArray(source.width) else row
        for(y in 0 until source.height) {
            source.getPixels(row,0,source.width,0,y,source.width,1)
            lowPass?.getPixels(blurred,0,source.width,0,y,source.width,1)
            for(x in row.indices) row[x]=portraitPixel(row[x],blurred[x],mode,amount)
            output.setPixels(row,0,source.width,0,y,source.width,1)
        }
        return output
    } finally {lowPass?.recycle()}
}
