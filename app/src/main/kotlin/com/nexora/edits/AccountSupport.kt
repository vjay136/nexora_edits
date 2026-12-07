package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

@Composable
internal fun AccountSupport(cloud:Cloud,email:String) {
    var open by remember(email){mutableStateOf(false)}
    TextButton(onClick={open=!open}){Text(if(open)"Close support" else "Support requests")}
    if(open)key(email){SupportRequests(cloud)}
}

@Composable
private fun SupportRequests(cloud:Cloud) {
    var subject by rememberSaveable {mutableStateOf("")}
    var body by rememberSaveable {mutableStateOf("")}
    var requestId by rememberSaveable(subject,body){mutableStateOf(UUID.randomUUID().toString())}
    var tickets by remember{mutableStateOf(emptyList<JSONObject>())}
    var next by remember{mutableStateOf(false)}
    var page by remember{mutableIntStateOf(0)}
    var status by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    suspend fun load(index:Int){
        val rows=cloud.supportList(index*20)
        next=rows.length()>20
        tickets=List(minOf(20,rows.length())){rows.getJSONObject(it)}
        page=index
    }
    fun run(work:suspend ()->Unit){
        if(busy)return
        busy=true;status=""
        scope.launch {
            try{work()}catch(e:CancellationException){throw e}catch(e:Exception){status=e.message ?: "Support unavailable"}
            finally{busy=false}
        }
    }
    LaunchedEffect(Unit){run{load(0)}}
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text("New support request",style=MaterialTheme.typography.titleMedium)
        OutlinedTextField(subject,{subject=it.take(120)},enabled=!busy,label={Text("Subject")},singleLine=true,modifier=Modifier.fillMaxWidth())
        OutlinedTextField(body,{body=it.take(2400)},enabled=!busy,label={Text("Message")},minLines=2,maxLines=5,modifier=Modifier.fillMaxWidth())
        Button(enabled=!busy && subject.isNotBlank() && body.isNotBlank(),onClick={run{
            cloud.supportSubmit(requestId,subject.trim(),body.trim());subject="";body="";requestId=UUID.randomUUID().toString()
            load(0);status="Support request sent."
        }}){Text("Send request")}
        Text("Your requests",style=MaterialTheme.typography.titleMedium)
        tickets.forEach {row->
            Text(row.getString("subject"),style=MaterialTheme.typography.labelLarge)
            Text(row.getString("message"))
            Text(if(row.isNull("reply"))"Awaiting response" else "Reply · "+row.getString("reply"))
            HorizontalDivider()
        }
        if(tickets.isEmpty() && !busy && status.isBlank())Text("No support requests on this page.")
        EditorActions{
            TextButton(enabled=!busy && page>0,onClick={run{load(page-1)}}){Text("Newer")}
            TextButton(enabled=!busy && next,onClick={run{load(page+1)}}){Text("Older")}
            TextButton(enabled=!busy,onClick={run{load(page)}}){Text("Refresh requests")}
        }
        if(busy || status.isNotBlank())Text(if(busy)"Updating requests…" else status)
    }
}
