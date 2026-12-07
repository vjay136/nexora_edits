package com.nexora.edits

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.nexora.editing.MotionLayer
import com.nexora.editing.MotionScene
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

private data class Asset(val name:String,val kind:String,val key:String,val builtin:Boolean=false)
private val builtins=listOf("Heart","Star","Arrow","Frame","Circle","Rectangle").map {Asset(it,"Shape",it,true)}+
    listOf("Celebration" to "🎉","Sparkles" to "✨","Camera" to "📸","Music" to "🎵","Flower" to "🌼").map {(n,g)->Asset(n,"Emoji",g,true)}

@Composable
internal fun AssetCatalog(model:StudioModel,report:(String)->Unit) {
    val context=LocalContext.current
    val prefs=remember {context.getSharedPreferences("creative-assets",Context.MODE_PRIVATE)}
    var saved by remember {mutableStateOf(runCatching{
        val arr=JSONArray(prefs.getString("local","[]"))
        List(arr.length()){i->val o=arr.getJSONObject(i);Asset(o.getString("name"),o.getString("kind"),o.getString("key"))}
    }.getOrDefault(emptyList()))}
    var favorites by remember {mutableStateOf(prefs.getStringSet("favorites",emptySet()).orEmpty().toSet())}
    var query by rememberSaveable{mutableStateOf("")}
    var category by rememberSaveable{mutableStateOf("All")}
    val scope=rememberCoroutineScope()
    fun store(assets:List<Asset>){saved=assets;prefs.edit().putString("local",JSONArray(assets.map{JSONObject().put("name",it.name).put("kind",it.kind).put("key",it.key)}).toString()).apply()}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null)scope.launch{
            try{
                val record=withContext(Dispatchers.IO){
                    context.contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    val mime=context.contentResolver.getType(uri).orEmpty()
                    val kind=when{mime=="image/gif"->"GIF";mime.startsWith("image/")->"Image";mime.startsWith("video/")->"Video";else->error("Choose an image, GIF or video")}
                    val name=context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use{if(it.moveToFirst())it.getString(0) else null}?:kind
                    Asset(name,kind,uri.toString())
                }
                store(listOf(record)+saved.filter{it.key!=record.key})
            }catch(e:Exception){report(e.message ?: "Unable to import asset")}
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(query,{query=it},label={Text("Search assets")},singleLine=true)
        EditorActions {listOf("All","Favorites","Shape","Emoji","Image","GIF","Video").forEach {FilterChip(category==it,{category=it},{Text(it)})}}
        OutlinedButton({picker.launch(arrayOf("image/*","video/*"))}){Text("Import local asset")}
        val rows=(saved+builtins).filter{it.name.contains(query,true)&&(category=="All" || category==it.kind || category=="Favorites" && it.key in favorites)}
        if(rows.isEmpty())Text("No matching assets")
        rows.forEach {asset->
            ListItem(headlineContent={Text(asset.name)},supportingContent={Text(asset.kind)},trailingContent={
                Row {
                    TextButton({
                        favorites=if(asset.key in favorites) favorites-asset.key else favorites+asset.key
                        prefs.edit().putStringSet("favorites",favorites).apply()
                    }){Text(if(asset.key in favorites)"★" else "☆",modifier=Modifier.semantics {contentDescription="Favorite "+asset.name})}
                    TextButton({
                        when(asset.kind){
                            "Image"->model.importPhoto(Uri.parse(asset.key),report=report)
                            "Video"->model.addVideos(listOf(Uri.parse(asset.key)),report=report)
                            else->{
                                val layer=when(asset.kind){
                                    "Shape"->MotionLayer(UUID.randomUUID().toString(),asset.key)
                                    "Emoji"->MotionLayer(UUID.randomUUID().toString(),"Text",asset.key)
                                    else->MotionLayer(UUID.randomUUID().toString(),"GIF",source=asset.key)
                                }
                                model.createMotion(asset.name,MotionScene(layers=listOf(layer)))
                            }
                        }
                    }){Text("Use")}
                }
            })
        }
    }
}
