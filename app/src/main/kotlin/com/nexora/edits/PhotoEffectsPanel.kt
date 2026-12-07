package com.nexora.edits

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.nexora.editing.PhotoEdit
import com.nexora.editing.PhotoRaster
import org.json.JSONObject

internal fun encodeRaster(r: PhotoRaster) = JSONObject()
    .put("denoise",r.denoise.toDouble()).put("sharpen",r.sharpen.toDouble())
    .put("sepia",r.sepia.toDouble()).put("posterize",r.posterize.toDouble())
    .put("key",r.key).put("tolerance",r.tolerance.toDouble()).put("feather",r.feather.toDouble())
    .put("background",r.background).put("grain",r.grain.toDouble()).put("fade",r.fade.toDouble())

internal fun decodeRaster(json: JSONObject?): PhotoRaster {
    if(json==null) return PhotoRaster()
    fun amount(name:String,default:Float=0f):Float {
        val value=json.optDouble(name,default.toDouble())
        return if(value.isFinite()) value.toFloat().coerceIn(0f,1f) else default
    }
    return PhotoRaster(amount("denoise"),amount("sharpen"),amount("sepia"),amount("posterize"),
        json.optString("key","Off").takeIf {it in listOf("Off","Green","Blue")} ?: "Off",
        amount("tolerance",.18f),amount("feather",.15f),
        json.optString("background","Transparent").takeIf {it in listOf("Transparent","White","Black")} ?: "Transparent",
        amount("grain"),amount("fade"))
}

@Composable
internal fun PhotoEffectsPanel(edit:PhotoEdit,preview:(PhotoEdit)->Unit,save:(PhotoEdit)->Unit,source:android.graphics.Bitmap?=null) {
    val r=edit.raster
    var page by rememberSaveable {mutableStateOf("Detail")}
    WrapActions {
        for(name in listOf("Detail","Color effects","Chroma key")) {
            FilterChip(page==name,{page=name},{Text(name)})
        }
    }
    val control: @Composable (String, Float, Float, (Float)->PhotoRaster)->Unit = { label,value,reset,change ->
        PreciseSlider(label,value*100,0f..100f,1f,reset*100,
            {preview(edit.copy(raster=change(it/100)))},{save(edit.copy(raster=change(it/100)))})
    }
    when(page) {
        "Detail" -> {
            control("Edge-preserving denoise (%)",r.denoise,0f){r.copy(denoise=it)}
            control("Sharpen (%)",r.sharpen,0f){r.copy(sharpen=it)}
        }
        "Color effects" -> {
            if(source!=null) PhotoEffectLooks(source,edit){save(edit.copy(raster=it))}
            control("Sepia (%)",r.sepia,0f){r.copy(sepia=it)}
            control("Posterize (%)",r.posterize,0f){r.copy(posterize=it)}
            control("Film grain (%)",r.grain,0f){r.copy(grain=it)}
            control("Fade (%)",r.fade,0f){r.copy(fade=it)}
        }
        else -> {
            Text("Screen color")
            WrapActions {
                for(key in listOf("Off","Green","Blue")) {
                    FilterChip(r.key==key,{save(edit.copy(raster=r.copy(key=key)))},{Text(key)})
                }
            }
            if(r.key!="Off") {
                control("Key tolerance (%)",r.tolerance,.18f){r.copy(tolerance=it)}
                control("Matte feather (%)",r.feather,.15f){r.copy(feather=it)}
                Text("Replacement background")
                WrapActions {
                    for(bg in listOf("Transparent","White","Black")) {
                        FilterChip(r.background==bg,{save(edit.copy(raster=r.copy(background=bg)))},{Text(bg)})
                    }
                }
            }
        }
    }
    if(r!=PhotoRaster()) TextButton({save(edit.copy(raster=PhotoRaster()))}) {Text("Reset photo effects")}
}
