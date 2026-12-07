package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.nexora.editing.Clip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject

internal fun applyClipPlan(clip: Clip, reply: JSONObject): Clip {
    val ops=reply.getJSONArray("operations")
    require(ops.length()<=8)
    var next=clip
    for(i in 0 until ops.length()){
        val op=ops.getJSONObject(i)
        fun number(low:Float,high:Float):Float {
            val value=(op.get("value") as Number).toFloat()
            require(value in low..high)
            return value
        }
        next=when(op.getString("type")){
            "speed"->next.copy(style=next.style.copy(speed=number(.1f,10f)))
            "gain"->next.copy(style=next.style.copy(gain=number(0f,2f)))
            "look"->next.copy(style=next.style.copy(look=op.getString("value")))
            "brightness"->next.copy(brightness=number(-1f,1f))
            "contrast"->next.copy(contrast=number(-1f,1f))
            "saturation"->next.copy(saturation=number(0f,2f))
            "mute"->next.copy(mute=op.get("value") as Boolean)
            "title"->next.copy(title=(op.get("value") as String).also {require(it.length<=80)})
            "titleAnimation"->next.copy(titleAnimation=op.getString("value").also {require(it in listOf("Still","Fade","Slide","Zoom"))})
            else->error("Unsupported clip operation")
        }
    }
    return next
}

@Composable
internal fun ClipAssistant(clip:Clip,apply:(Clip)->Unit) {
    val context=LocalContext.current
    val cloud=remember {Cloud(context)}
    val scope=rememberCoroutineScope()
    var prompt by rememberSaveable {mutableStateOf("")}
    var proposal by remember(clip,prompt){mutableStateOf<Pair<Clip,String>?>(null)}
    var working by remember{mutableStateOf(false)}
    var message by remember{mutableStateOf("")}
    Text("Clip assistant",style=MaterialTheme.typography.titleMedium)
    OutlinedTextField(prompt,{prompt=it.take(1500)},label={Text("Editing instructions")},enabled=!working)
    Text("Sends your instruction, clip duration and audio-track presence.")
    if(cloud.session==null)Text("Sign in under Account to request a plan.")
    Button({
        working=true;message="";proposal=null
        scope.launch{
            try {
                val result=cloud.clipPlan(prompt,clip)
                val next=applyClipPlan(clip,result)
                val ops=result.getJSONArray("operations")
                val summary=(0 until ops.length()).joinToString("\n"){i -> val op=ops.getJSONObject(i);"• ${op.getString("type")}  ${op.get("value")}"}
                val skipped=result.optJSONArray("unsupported")
                message=if(skipped!=null && skipped.length()>0) "Unsupported: "+(0 until skipped.length()).joinToString { skipped.getString(it) } else ""
                if(ops.length()>0) proposal=next to summary
            } catch(e:CancellationException){throw e}catch(e:Exception){message=e.message ?: "Unable to prepare a plan"}
            finally{working=false}
        }
    },enabled=!working && prompt.isNotBlank() && cloud.session!=null){Text(if(working)"Preparing…" else "Review proposed edits")}
    if(message.isNotBlank())Text(message)
    proposal?.let { (next,summary)->
        Text(summary)
        EditorActions {Button({apply(next);proposal=null}){Text("Apply plan")};TextButton({proposal=null}){Text("Discard")}}
    }
}
