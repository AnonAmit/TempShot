package dev.tempshot.ui.common

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tempshot.R
import dev.tempshot.core.*
import dev.tempshot.database.FileState
import dev.tempshot.database.Screenshot
import dev.tempshot.storage.AndroidImageCodec
import dev.tempshot.storage.VaultFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

val LocalFiles = staticCompositionLocalOf<VaultFiles> { error("No image storage") }

@Composable
fun Photo(shot: Screenshot, modifier: Modifier, full: Boolean = false, label: String? = null) {
    val files = LocalFiles.current
    var finished by remember(shot.id, shot.state, full) { mutableStateOf(false) }
    val bitmap by produceState<ImageBitmap?>(null, shot.id, shot.state, full) {
        value = if (shot.state == FileState.MISSING) null else withContext(Dispatchers.IO) {
            try {
                val decoded = if (full) AndroidImageCodec.decodeDisplay(files.checkedOriginal(shot))
                else BitmapFactory.decodeFile(files.thumbnail(shot).path)
                decoded?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
        finished = true
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image != null) {
            Image(
                image, label, Modifier.matchParentSize(),
                alignment = if (full) Alignment.Center else Alignment.TopCenter,
                contentScale = if (full) ContentScale.Fit else ContentScale.Crop
            )
        } else if (finished) {
            Glyph(R.drawable.ic_warning, "Image unavailable", 26.dp, if (full) Color.White else colors.onSurfaceVariant)
        } else {
            CircularProgressIndicator(Modifier.size(24.dp), color = if (full) Color.White else colors.primary, strokeWidth = 2.dp)
        }
    }
}

@Composable
fun ShotTile(shot: Screenshot, now: Moment, open: () -> Unit, more: () -> Unit) {
    Surface(
        onClick = open, modifier = Modifier.fillMaxWidth().testTag("shot-${shot.id}"),
        shape = Tile, color = colors.surfaceContainerLowest
    ) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1.14f).clip(Tile).background(colors.surfaceContainerHigh)) {
                Photo(shot, Modifier.matchParentSize())
                Box(Modifier.padding(8.dp)) {
                    RoundIcon(shot.type.icon, shot.type.fill(), shot.type.tint(), 30.dp, 17.dp)
                }
                IconButton(more, Modifier.align(Alignment.TopEnd)) {
                    Box(Modifier.size(30.dp).clip(CircleShape).background(colors.surfaceContainerLowest), contentAlignment = Alignment.Center) {
                        Glyph(R.drawable.ic_more, "Actions for ${shot.displayName}", 20.dp)
                    }
                }
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(shot.displayName, style = type.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(formatDate(shot.createdUtc, false), style = type.bodySmall, color = colors.onSurfaceVariant)
                Text(formatBytes(shot.size), style = type.bodySmall, color = colors.onSurfaceVariant)
                StatusText(shot, now)
            }
        }
    }
}

@Composable
fun StatusText(shot: Screenshot, now: Moment, modifier: Modifier = Modifier) {
    val remaining = shot.expiration?.remaining(now)
    val missing = shot.state == FileState.MISSING
    val text = when {
        missing -> "File missing"
        shot.type == StorageType.PERMANENT -> "Permanent"
        remaining != null -> countdown(remaining)
        else -> "Check expiration"
    }
    val tint = when {
        missing -> colors.error
        shot.type == StorageType.PERMANENT -> colors.secondary
        remaining == null || remaining <= 0 -> colors.error
        remaining < HOUR -> colors.tertiary
        else -> colors.primary
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Glyph(if (missing) R.drawable.ic_warning else shot.type.icon, size = 15.dp, tint = tint)
        Text(text, style = type.labelMedium, color = tint)
    }
}
