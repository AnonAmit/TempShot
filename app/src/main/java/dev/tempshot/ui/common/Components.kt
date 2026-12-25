package dev.tempshot.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.tempshot.R
import dev.tempshot.core.StorageType

val colors @Composable get() = MaterialTheme.colorScheme
val type @Composable get() = MaterialTheme.typography
val Panel = RoundedCornerShape(22.dp)
val Tile = RoundedCornerShape(17.dp)
val Gutter = 20.dp

@Composable
fun Glyph(
    @DrawableRes id: Int, description: String? = null, size: Dp = 22.dp,
    tint: Color = LocalContentColor.current, modifier: Modifier = Modifier
) {
    Icon(painterResource(id), description, modifier.size(size), tint)
}

val StorageType.icon: Int get() = if (this == StorageType.TEMPORARY) R.drawable.ic_clock else R.drawable.ic_bookmark

@Composable fun StorageType.tint(): Color = if (this == StorageType.TEMPORARY) colors.onPrimaryContainer else colors.onSecondaryContainer
@Composable fun StorageType.fill(): Color = if (this == StorageType.TEMPORARY) colors.primaryContainer else colors.secondaryContainer

@Composable
fun RoundIcon(
    @DrawableRes id: Int,
    background: Color = colors.primaryContainer,
    tint: Color = colors.onPrimaryContainer,
    size: Dp = 42.dp,
    iconSize: Dp = 22.dp
) {
    Box(Modifier.size(size).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
        Glyph(id, size = iconSize, tint = tint)
    }
}

@Composable
fun Section(title: String, action: String? = null, onClick: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, style = type.titleLarge)
        if (action != null) TextButton(onClick, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text(action, style = type.titleSmall)
            Glyph(R.drawable.ic_chevron, size = 17.dp)
        }
    }
}

@Composable
fun PageHeader(
    title: String,
    subtitle: String? = null,
    back: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (back == null) Gutter else 8.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (back != null) IconButton(back) { Glyph(R.drawable.ic_back, "Back") }
        Column(Modifier.weight(1f)) {
            Text(title, Modifier.semantics { heading() }, style = if (back == null) type.headlineLarge else type.titleLarge,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = type.bodyMedium, color = colors.onSurfaceVariant)
        }
        actions()
    }
}

@Composable
fun LabelButton(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    buttonColors: ButtonColors = ButtonDefaults.buttonColors()
) {
    Button(
        onClick, modifier.heightIn(min = 52.dp), enabled, colors = buttonColors,
        shape = RoundedCornerShape(16.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Glyph(icon)
        Spacer(Modifier.width(9.dp))
        Text(label, textAlign = TextAlign.Center)
    }
}

@Composable
fun ModeBadge(mode: StorageType, text: String = mode.title) {
    Row(
        Modifier.clip(CircleShape).background(mode.fill()).padding(horizontal = 11.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically
    ) {
        Glyph(mode.icon, size = 15.dp, tint = mode.tint())
        Text(text, color = mode.tint(), style = type.labelMedium)
    }
}

@Composable
fun InfoRow(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(key, Modifier.weight(0.4f), color = colors.onSurfaceVariant, style = type.bodyMedium)
        Text(value, Modifier.weight(0.6f), textAlign = TextAlign.End, style = type.titleSmall)
    }
}
