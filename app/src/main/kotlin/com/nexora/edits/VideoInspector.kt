package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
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
internal fun VideoActions(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) { content() }
}

@Composable
internal fun VideoToolPicker(tools: Map<String, Int>, active: String, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BoxWithConstraints(Modifier.weight(1f)) {
            val cell = 72.dp
            val width = maxWidth
            val scroll = rememberScrollState()
            val density = LocalDensity.current
            LaunchedEffect(active, width) {
                val index = tools.keys.indexOf(active).coerceAtLeast(0)
                scroll.scrollTo(with(density) { (cell * index - (width - cell) / 2).roundToPx() }.coerceAtLeast(0))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(scroll)) {
                for ((label, icon) in tools) {
                    val selected = label == active
                    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(Modifier.width(cell).heightIn(min = 52.dp).selectable(selected, role = Role.Tab) { choose(label) }
                        .padding(vertical = 4.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(40.dp).height(24.dp).background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = tint)
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
                    }
                }
            }
        }
        TextButton({ open = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("video-tools-menu"),
            contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Tools") }
    }
    if (open) AlertDialog(onDismissRequest = { open = false }, title = { Text("Video tools") }, text = {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val groups = listOf("Timeline" to listOf("Cut", "Timing", "Transitions", "Markers", "Sequence"),
                "Composition" to listOf("Frame", "Color", "Motion", "Titles", "Overlay"), "Sound and assistance" to listOf("Audio", "AI"))
            for ((name, options) in groups) {
                Text(name, style = MaterialTheme.typography.titleSmall)
                VideoActions { options.forEach { tool ->
                    tools[tool]?.let { icon ->
                        FilterChip(active == tool, { open = false; choose(tool) }, { Text(tool) },
                            modifier = Modifier.testTag("video-tool-$tool"), leadingIcon = { Icon(painterResource(icon), null, Modifier.size(16.dp)) })
                    }
                } }
            }
        }
    }, confirmButton = { TextButton({ open = false }) { Text("Close") } })
}

@Composable
internal fun VideoSeekDialog(position: Long, duration: Long, cancel: () -> Unit, confirm: (Long) -> Unit) {
    var value by remember { mutableStateOf(position.coerceIn(0, duration).toString()) }
    val target = value.toLongOrNull()?.takeIf { it in 0..duration }
    AlertDialog(onDismissRequest = cancel, title = { Text("Go to time") }, text = {
        OutlinedTextField(value, { value = it.filter(Char::isDigit).take(12) }, Modifier.fillMaxWidth(),
            label = { Text("Timeline position · ms") }, supportingText = { Text("0–$duration ms") },
            singleLine = true, isError = target == null,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
    }, confirmButton = { Button({ target?.let(confirm) }, enabled = target != null) { Text("Seek") } },
        dismissButton = { TextButton(cancel) { Text("Cancel") } })
}
