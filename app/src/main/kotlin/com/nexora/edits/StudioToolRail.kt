package com.nexora.edits

import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@Composable
internal fun StudioToolRail(tools: Map<String, Int>, selected: String, choose: (String) -> Unit) {
    HorizontalDivider()
    BoxWithConstraints(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        val cell = (maxWidth / tools.size).coerceIn(58.dp, 110.dp)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.Center) {
            tools.forEach { (name, icon) ->
                val active = name == selected
                val tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                Column(Modifier.width(cell).heightIn(min = 56.dp).selectable(active, role = Role.Tab) { choose(name) }.padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.width(42.dp).height(28.dp).background(
                        if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(icon), null, tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else tint, modifier = Modifier.size(20.dp))
                    }
                    Text(name, color = tint, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
