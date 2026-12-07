package com.nexora.edits

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WrapActions(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
}

private val destinations = listOf("Studio" to R.drawable.studio_video, "Projects" to R.drawable.studio_layers,
    "AI" to R.drawable.studio_ai, "Account" to R.drawable.studio_account)

@Composable
internal fun StudioNavigation(page: String, create:()->Unit, navigate: (String) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        destinations.forEachIndexed { index,(name,icon) ->
            if(index==2) NavigationBarItem(selected=false,onClick=create,
                icon={Surface(shape=androidx.compose.foundation.shape.CircleShape,color=androidx.compose.ui.graphics.Color(0xff8035cf)){
                    Box(Modifier.size(34.dp),contentAlignment=Alignment.Center){Text("+",color=androidx.compose.ui.graphics.Color.White,style=MaterialTheme.typography.headlineSmall)}
                }},label={Text("Create")})
            NavigationBarItem(selected = page == name, onClick = { navigate(name) },
                icon = { Icon(painterResource(icon), null, Modifier.size(22.dp)) },
                label = { Text(name) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WorkspaceMenu(close: () -> Unit, navigate: (String) -> Unit, restore: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = close, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("Workspace", style = MaterialTheme.typography.headlineSmall)
            val destinations = listOf("Templates" to "Templates", "Media library" to "Library", "Assets" to "Assets",
                "Cloud sync" to "Sync", "Export queue" to "Queue", "Export history" to "Exports",
                "Restore bundle" to "Restore", "Settings" to "Settings", "Studio tour" to "Tour")
            destinations.forEach { (name, page) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable {
                    close()
                    if (page == "Restore") restore() else navigate(page)
                }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
internal fun AdaptivePair(first:@Composable (Modifier)->Unit,second:@Composable (Modifier)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale=androidx.compose.ui.platform.LocalDensity.current.fontScale
        if(maxWidth/fontScale<252.dp) {
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                first(Modifier.fillMaxWidth())
                second(Modifier.fillMaxWidth())
            }
        } else Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CreateStudioSheet(close:()->Unit,create:(String)->Unit){
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().testTag("project-creation-menu").verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=8.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("Create a project",style=MaterialTheme.typography.headlineSmall)
            val actions=listOf("New Video" to R.drawable.studio_video,"New Photo" to R.drawable.studio_photo,
                "New Design" to R.drawable.studio_layers,"New Animation" to R.drawable.studio_transform,
                "AI Studio" to R.drawable.studio_ai,"Templates" to R.drawable.studio_layers)
            actions.forEach { (name,icon)->
                Surface(onClick={create(name)},shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainerHigh){
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(horizontal=14.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(painterResource(icon),null,tint=MaterialTheme.colorScheme.primary,modifier=Modifier.size(22.dp))
                        Spacer(Modifier.width(14.dp));Text(name,style=MaterialTheme.typography.titleSmall)
                    }
                }
            }
        }
    }
}
