package dev.tempshot.ui.importing

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.tempshot.R
import dev.tempshot.core.*
import dev.tempshot.ui.common.*

@Composable
fun DurationPicker(initial: Long, value: Long, onChange: (Long) -> Unit) {
    var custom by rememberSaveable { mutableStateOf(initial !in presets) }
    val units = listOf(MINUTE to "Min", HOUR to "Hours", DAY to "Days")
    val initialUnit = units.last { initial % it.first == 0L }.first
    var unit by rememberSaveable { mutableLongStateOf(initialUnit) }
    var amount by rememberSaveable { mutableStateOf((initial / initialUnit).toString()) }
    fun customValue() = (amount.toLongOrNull() ?: 0) * unit

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Keep for", style = type.titleMedium)
        presets.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { duration ->
                    Option(formatDuration(duration), !custom && value == duration, Modifier.weight(1f)) {
                        custom = false
                        onChange(duration)
                    }
                }
            }
        }
        Option("Custom duration", custom, Modifier.fillMaxWidth()) {
            custom = true
            onChange(customValue())
        }
        if (custom) {
            OutlinedTextField(
                value = amount,
                onValueChange = { text ->
                    if (text.length <= 6 && text.all { it in '0'..'9' }) {
                        amount = text
                        onChange(customValue())
                    }
                },
                singleLine = true, modifier = Modifier.fillMaxWidth(), shape = Tile,
                label = { Text("Duration") }, isError = value !in MINUTE..MAX_DURATION,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                units.forEach { (size, name) ->
                    Option(name, unit == size, Modifier.weight(1f)) {
                        unit = size
                        onChange(customValue())
                    }
                }
            }
            Text("Choose 1 minute to 365 days.", color = if (value in MINUTE..MAX_DURATION) colors.onSurfaceVariant else colors.error,
                style = type.bodySmall)
        }
    }
}

@Composable
fun Option(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        modifier.selectable(selected, onClick = onClick, role = Role.RadioButton),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow,
        contentColor = if (selected) colors.onPrimaryContainer else colors.onSurface
    ) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center
        ) {
            if (selected) {
                Glyph(R.drawable.ic_check, size = 16.dp)
                Spacer(Modifier.width(4.dp))
            }
            Text(label, style = type.titleSmall, textAlign = TextAlign.Center)
        }
    }
}
