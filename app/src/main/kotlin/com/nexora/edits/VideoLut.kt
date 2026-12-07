@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
package com.nexora.edits

import android.graphics.Color
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.media3.effect.SingleColorLut
import com.nexora.editing.ClipStyle
import com.nexora.editing.CubeLut
import kotlinx.coroutines.*
import kotlin.math.roundToInt

private const val size=17
private fun channel(coordinate:Int)=(255f*coordinate/(size-1)).roundToInt()

/** Store the resampled SDR grade in the project so bundles, revisions and nested clips keep their colors. */
internal fun bakeVideoLut(lut:CubeLut):String {
    val values=IntArray(size*size*size) {i -> Color.rgb(channel(i/size/size),channel(i/size%size),channel(i%size))}
    lut.apply(values,1f)
    val bytes=ByteArray(values.size*3)
    for((i,color) in values.withIndex()) {
        bytes[3*i]=Color.red(color).toByte()
        bytes[3*i+1]=Color.green(color).toByte()
        bytes[3*i+2]=Color.blue(color).toByte()
    }
    return Base64.encodeToString(bytes,Base64.NO_WRAP)
}

internal fun videoLutEffect(data:String,strength:Float):SingleColorLut {
    val bytes=Base64.decode(data,Base64.NO_WRAP)
    require(bytes.size==size*size*size*3)
    var index=0
    fun mix(original:Int):Int {
        val graded=bytes[index++].toInt() and 255
        return (original+(graded-original)*strength).roundToInt()
    }
    return SingleColorLut.createFromCube(Array(size){r->Array(size){g->IntArray(size){b->
        Color.rgb(mix(channel(r)),mix(channel(g)),mix(channel(b)))
    }}})
}

@Composable
internal fun VideoLutPanel(style:ClipStyle,apply:(String,String,Float)->Unit,report:(String)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember {mutableStateOf(false)}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null) scope.launch {
            busy=true
            try {
                val (lut,name)=withContext(Dispatchers.IO) {
                    val (id,label)=PhotoLut.importFile(context,uri)
                    bakeVideoLut(PhotoLut.load(context,id)) to label
                }
                apply(lut,name,1f)
            } catch(e:CancellationException){throw e}
            catch(e:Exception){report(e.message ?: "Could not import the LUT")}
            finally {busy=false}
        }
    }
    OutlinedButton({picker.launch(arrayOf("*/*"))},enabled=!busy){Text(if(busy)"Reading LUT…" else "Import video LUT (.cube)")}
    if(style.lut.isNotEmpty()) {
        Text(style.lutName)
        LayerSlider("LUT strength",style.lutStrength,0f..1f){apply(style.lut,style.lutName,it)}
        TextButton({apply("","",1f)}){Text("Remove video LUT")}
    }
}
