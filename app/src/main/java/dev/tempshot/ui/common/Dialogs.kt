package dev.tempshot.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.tempshot.R

@Composable
fun Sheet(
    title: String,
    dismiss: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    body: @Composable ColumnScope.() -> Unit
) {
    Dialog(dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxWidth().padding(16.dp).imePadding(), contentAlignment = Alignment.Center) {
            Surface(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().wrapContentHeight(),
                shape = RoundedCornerShape(28.dp), color = colors.surfaceContainerLowest, tonalElevation = 0.dp
            ) {
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 22.dp, end = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(title, Modifier.weight(1f).semantics { heading() }, style = type.titleLarge)
                        IconButton(dismiss) { Glyph(R.drawable.ic_close, "Close") }
                    }
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp), content = body
                    )
                    if (footer != null) Box(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 6.dp)) {
                        footer()
                    }
                }
            }
        }
    }
}

@Composable
fun ChoiceRow(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    detail: String? = null,
    selected: Boolean = false,
    destructive: Boolean = false
) {
    val shade = when {
        destructive -> colors.error
        selected -> colors.onPrimaryContainer
        else -> colors.onSurface
    }
    Surface(onClick, Modifier.fillMaxWidth(), shape = Tile,
        color = if (selected) colors.primaryContainer else colors.surfaceContainerLow) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Glyph(icon, tint = shade)
            Column(Modifier.weight(1f)) {
                Text(label, style = type.titleMedium, color = shade)
                if (detail != null) Text(detail, style = type.bodyMedium, color = colors.onSurfaceVariant)
            }
            Glyph(if (selected) R.drawable.ic_check else R.drawable.ic_chevron,
                if (selected) "Selected" else null, 18.dp, shade)
        }
    }
}

@Composable
fun Notice(text: String, danger: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().background(if (danger) colors.errorContainer else colors.surfaceContainer, Tile).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        val tint = if (danger) colors.onErrorContainer else colors.onSurfaceVariant
        Glyph(if (danger) R.drawable.ic_warning else R.drawable.ic_info, size = 18.dp, tint = tint)
        Text(text, style = type.bodyMedium, color = tint)
    }
}

@Composable
fun Confirm(
    title: String,
    explanation: String,
    label: String,
    @DrawableRes icon: Int,
    dismiss: () -> Unit,
    confirm: () -> Unit,
    destructive: Boolean = false
) {
    Sheet(title, dismiss, footer = {
        Column(Modifier.fillMaxWidth()) {
            LabelButton(
                label, icon, confirm, Modifier.fillMaxWidth(),
                buttonColors = if (destructive) ButtonDefaults.buttonColors(colors.error, colors.onError) else ButtonDefaults.buttonColors()
            )
            TextButton(dismiss, Modifier.fillMaxWidth()) { Text("Cancel") }
        }
    }) {
        Text(explanation, color = colors.onSurfaceVariant, style = type.bodyLarge)
    }
}
