package com.nexora.edits

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.dp
import com.nexora.editing.PhotoRaster
import com.nexora.editing.PhotoEdit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
internal fun PhotoEffectLooks(source:Bitmap,edit:PhotoEdit,apply:(PhotoRaster)->Unit) {
    val context=LocalContext.current
    val raster=edit.raster
    val presets=remember(raster){linkedMapOf("Sepia" to raster.copy(sepia=.85f),"Posterize" to raster.copy(posterize=.70f),
        "Film grain" to raster.copy(grain=.75f),"Fade" to raster.copy(fade=.70f))}
    var frames by remember(source){mutableStateOf(emptyMap<String,Bitmap>())}
    LaunchedEffect(source,edit) {
        frames=withContext(Dispatchers.Default) {
            val factor=minOf(1f,160f/maxOf(source.width,source.height))
            val thumb=Bitmap.createScaledBitmap(source,maxOf(1,(source.width*factor).roundToInt()),maxOf(1,(source.height*factor).roundToInt()),true)
            try {presets.mapNotNull { (name,effect)->
                try {name to renderPhoto(thumb,edit.copy(raster=effect),context)}
                catch(_:Exception){null}
            }.toMap()} finally {if(thumb!==source) thumb.recycle()}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        presets.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                pair.forEach { (name,settings)->
                    val corner=RoundedCornerShape(9.dp)
                    Box(Modifier.weight(1f).height(72.dp).clip(corner).background(CreativeSurface)
                        .border(1.dp,if(raster==settings) CreativeViolet else CreativeLine,corner).clickable {apply(settings)}) {
                        frames[name]?.let {Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.75f)))))
                        Text(name,Modifier.align(Alignment.BottomStart).padding(7.dp),color=Color.White,style=MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}
