package com.nexora.edits

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

internal fun studioPrefs(context:Context)=context.getSharedPreferences("studio-defaults",Context.MODE_PRIVATE)

@Composable
internal fun StudioSettings(modifier:Modifier){
    val context=LocalContext.current
    val prefs=studioPrefs(context)
    val budget=remember { previewBudget(context) }
    var size by remember {mutableIntStateOf(prefs.getInt("photoEdge",4096))}
    var format by remember {mutableStateOf(prefs.getString("photoFormat","JPEG") ?: "JPEG")}
    var fps by remember {mutableIntStateOf(prefs.getInt("motionFps",15))}
    var loop by remember {mutableStateOf(prefs.getBoolean("motionLoop",true))}
    LazyColumn(modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{WorkspaceHeading("Studio settings",R.drawable.studio_adjust)}
        item{WorkspaceCard { Text("Preview quality",style=MaterialTheme.typography.titleMedium)
            Text("${budget.reason} · Photos ${budget.photoEdge} px · Video proxies ${budget.videoHeight}p")}}
        item{WorkspaceCard { Text("Photo export format");WrapActions {PhotoFormat.entries.forEach {f->
            FilterChip(format==f.name,{format=f.name;prefs.edit().putString("photoFormat",f.name).apply()},{Text(f.label)})
        }}}}
        item{WorkspaceCard { Text("Photo export long edge");WrapActions {listOf(1080,2048,4096,8192).forEach {n->
            FilterChip(size==n,{size=n;prefs.edit().putInt("photoEdge",n).apply()},{Text("$n px")})
        }}}}
        item{WorkspaceCard { Text("Animation export rate");WrapActions {listOf(6,12,15,24).forEach {n->
            FilterChip(fps==n,{fps=n;prefs.edit().putInt("motionFps",n).apply()},{Text("$n fps")})
        }}}}
        item{FilterChip(loop,{loop=!loop;prefs.edit().putBoolean("motionLoop",loop).apply()},{Text("Loop GIF exports")})}
    }
}
