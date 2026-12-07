package com.nexora.edits

import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.nexora.editing.PhotoEdit

@Composable
internal fun PhotoHslPanel(edit: PhotoEdit, preview: (PhotoEdit)->Unit, save: (PhotoEdit)->Unit) {
    val names = listOf("Red","Yellow","Green","Cyan","Blue","Magenta")
    var index by rememberSaveable { mutableIntStateOf(0) }
    var component by rememberSaveable { mutableStateOf("Hue") }
    val selected = edit.grade.bands[index]
    EditorActions { names.forEachIndexed { i, name ->
        FilterChip(i == index, { index = i }, { Text(name) })
    } }
    EditorActions { listOf("Hue","Saturation","Lightness").forEach { name ->
        FilterChip(name == component, { component = name }, { Text(name) })
    } }
    val hue = component == "Hue"
    val value = when (component) { "Hue" -> selected.hue; "Saturation" -> selected.saturation; else -> selected.lightness }
    fun change(value: Float): PhotoEdit {
        val band = when(component) {
            "Hue" -> selected.copy(hue=value)
            "Saturation" -> selected.copy(saturation=value)
            else -> selected.copy(lightness=value)
        }
        val bands = edit.grade.bands.toMutableList().also { it[index] = band }
        return edit.copy(grade=edit.grade.copy(bands=bands))
    }
    PreciseSlider("${names[index]} $component",value,if(hue) -60f..60f else -1f..1f,
        if(hue) 1f else .01f,0f,{preview(change(it))},{save(change(it))})
}
