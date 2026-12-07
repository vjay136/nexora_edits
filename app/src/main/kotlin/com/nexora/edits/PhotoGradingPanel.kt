package com.nexora.edits

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.nexora.editing.PhotoEdit
import com.nexora.editing.PhotoGrade
import com.nexora.editing.ToneCurve
import java.util.Locale
import kotlin.math.roundToInt

private enum class GradeSetting(val label: String, val limit: Float,
    val read: (PhotoGrade) -> Float, val write: (PhotoGrade,Float) -> PhotoGrade) {
    Exposure("Exposure EV",3f,{it.exposure},{g,n->g.copy(exposure=n)}),
    Shadows("Shadows",1f,{it.shadows},{g,n->g.copy(shadows=n)}),
    Highlights("Highlights",1f,{it.highlights},{g,n->g.copy(highlights=n)}),
    Whites("Whites",1f,{it.whites},{g,n->g.copy(whites=n)}),
    Blacks("Blacks",1f,{it.blacks},{g,n->g.copy(blacks=n)}),
    Tint("Tint",1f,{it.tint},{g,n->g.copy(tint=n)}),
    Vibrance("Vibrance",1f,{it.vibrance},{g,n->g.copy(vibrance=n)})
}

@Composable
internal fun PreciseSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    step: Float, neutral: Float, preview: (Float)->Unit, save: (Float)->Unit) {
    val display: (Float)->String = { if (step >= 1f) it.roundToInt().toString() else String.format(Locale.US,"%.2f",it) }
    var entry by remember(label) { mutableStateOf<String?>(null) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
        Text(label, modifier=Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { entry = display(value) }, modifier = Modifier.semantics { contentDescription = "Enter $label value" }) {
            Text(display(value))
        }
    }
    var pending by remember(label) { mutableStateOf<Float?>(null) }
    Slider(value = value, valueRange = range, onValueChange = { amount ->
        val next = ((amount / step).roundToInt() * step).coerceIn(range)
        pending = next
        preview(next)
    }, onValueChangeFinished = { pending?.let(save); pending = null },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$label slider" })
    WrapActions {
        TextButton(enabled = value > range.start, onClick = { save((value - step).coerceIn(range)) },
            modifier = Modifier.semantics { contentDescription = "Decrease $label" }) { Text("−") }
        TextButton(enabled = value < range.endInclusive, onClick = { save((value + step).coerceIn(range)) },
            modifier = Modifier.semantics { contentDescription = "Increase $label" }) { Text("+") }
        TextButton(enabled = value != neutral, onClick = { save(neutral) }) { Text("Reset $label") }
    }
    entry?.let { raw ->
        val parsed = raw.replace(',','.').toFloatOrNull()?.takeIf { it.isFinite() && it in range && (step < 1f || it == it.roundToInt().toFloat()) }
        AlertDialog(onDismissRequest = { entry = null }, title = { Text(label) },
            text = { OutlinedTextField(raw,{entry=it.take(12)},modifier=Modifier.fillMaxWidth(),label={Text("Value")},
                supportingText={Text("${display(range.start)} to ${display(range.endInclusive)}")},singleLine=true,
                keyboardOptions=KeyboardOptions(keyboardType=if(range.start<0f) KeyboardType.Text else KeyboardType.Decimal)) },
            confirmButton = {TextButton(enabled=parsed!=null,onClick={parsed?.let(save);entry=null}){Text("Apply value")}},
            dismissButton = {TextButton(onClick={entry=null}){Text("Cancel")}})
    }
}

@Composable
internal fun PhotoGradingPanel(edit: PhotoEdit, curves: Boolean, preview: (PhotoEdit)->Unit, save: (PhotoEdit)->Unit) {
    var selected by rememberSaveable { mutableStateOf(GradeSetting.Exposure.name) }
    var channel by rememberSaveable { mutableStateOf("Master") }
    var point by rememberSaveable { mutableIntStateOf(128) }
    val grade = edit.grade
    if (!curves) {
        val setting = GradeSetting.valueOf(selected)
        WrapActions { GradeSetting.entries.forEach { tool ->
            FilterChip(selected == tool.name, { selected = tool.name }, { Text(tool.label) })
        } }
        PreciseSlider(setting.label,setting.read(grade),-setting.limit..setting.limit,0.01f,0f,
            {preview(edit.copy(grade=setting.write(grade,it)))},{save(edit.copy(grade=setting.write(grade,it)))})
        return
    }
    WrapActions { listOf("Master","Red","Green","Blue").forEach {
        FilterChip(channel==it,{channel=it},{Text(it)})
    } }
    val curve = when(channel) { "Red"->grade.red; "Green"->grade.green; "Blue"->grade.blue; else->grade.master }
    val line = when(channel) { "Red"->Color(0xFFFC998E); "Green"->Color(0xFF9FE8BA); "Blue"->Color(0xFF9BB8FF); else->MaterialTheme.colorScheme.primary }
    val grid = CreativeLine
    Canvas(Modifier.fillMaxWidth().height(96.dp).background(creativePanel).semantics { contentDescription="$channel tone curve" }) {
        fun position(x: Int, y: Int) = Offset(x/255f*size.width,(1f-y/255f)*size.height)
        for (x in listOf(64,128,192)) {
            drawLine(grid,position(x,0),position(x,255))
            drawLine(grid,position(0,x),position(255,x))
        }
        val inputs=listOf(0,64,128,192,255)
        for ((a,b) in inputs.zipWithNext()) {
            drawLine(line.copy(alpha=.14f),position(a,curve.map(a)),position(b,curve.map(b)),9f)
            drawLine(line,position(a,curve.map(a)),position(b,curve.map(b)),3f)
        }
        for (x in inputs.drop(1).dropLast(1)) drawCircle(line,if(x==point) 6f else 3f,position(x,curve.map(x)))
    }
    WrapActions { listOf(64 to "Shadows",128 to "Midtones",192 to "Highlights").forEach { (input,name) ->
        FilterChip(point==input,{point=input},{Text(name)})
    } }
    fun changed(value:Float):PhotoEdit {
        val level=value.roundToInt()
        val next=when(point){64->curve.copy(low=level);128->curve.copy(mid=level);else->curve.copy(high=level)}
        return edit.copy(grade=when(channel){"Red"->grade.copy(red=next);"Green"->grade.copy(green=next);"Blue"->grade.copy(blue=next);else->grade.copy(master=next)})
    }
    PreciseSlider("$channel output at $point",curve.map(point).toFloat(),0f..255f,1f,point.toFloat(),
        {preview(changed(it))},{save(changed(it))})
}
