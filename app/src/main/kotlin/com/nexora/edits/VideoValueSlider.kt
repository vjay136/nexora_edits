package com.nexora.edits

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun VideoValueSlider(label: String, saved: Float, range: ClosedFloatingPointRange<Float>, apply: (Float) -> Unit) {
    var number by remember(saved) { mutableFloatStateOf(saved.coerceIn(range)) }
    var open by remember { mutableStateOf(false) }
    fun format(x: Float) = if (label.endsWith("ms")) x.toLong().toString() else String.format(Locale.getDefault(), "%.2f", x)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton({ open = true }, Modifier.semantics { contentDescription = "Enter $label" },
            contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(format(number), fontFamily = FontFamily.Monospace, maxLines = 1)
        }
    }
    Slider(number.coerceIn(range), { number = it }, Modifier.fillMaxWidth().semantics { contentDescription = label },
        valueRange = range, onValueChangeFinished = { if (number != saved) apply(number) })
    if (open) {
        var input by remember { mutableStateOf(number.toString()) }
        val value = input.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() && it in range }
        AlertDialog(onDismissRequest = { open = false }, title = { Text(label) }, text = {
            OutlinedTextField(input, { input = it.take(16) }, Modifier.fillMaxWidth(), label = { Text("Value") },
                supportingText = { Text("${format(range.start)} – ${format(range.endInclusive)}") }, singleLine = true,
                isError = value == null, keyboardOptions = KeyboardOptions(keyboardType =
                    if (range.start < 0) KeyboardType.Text else KeyboardType.Decimal))
        }, confirmButton = { Button({ value?.let { number = it; apply(it) }; open = false }, enabled = value != null) { Text("Apply") } },
            dismissButton = { TextButton({ open = false }) { Text("Cancel") } })
    }
}
