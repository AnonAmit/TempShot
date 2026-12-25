package dev.tempshot.ui.details

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.tempshot.R
import dev.tempshot.core.*
import dev.tempshot.database.FileState
import dev.tempshot.database.Screenshot
import dev.tempshot.storage.OutputActions
import dev.tempshot.ui.Action
import dev.tempshot.ui.common.*

@Composable
fun DetailsScreen(shot: Screenshot, now: Moment, back: () -> Unit, action: (Action) -> Unit) {
    val temporary = shot.type == StorageType.TEMPORARY
    val missing = shot.state == FileState.MISSING
    var enlarged by rememberSaveable(shot.id) { mutableStateOf(false) }
    if (enlarged && !missing) FullPreview(shot) { enlarged = false }
    Column(Modifier.fillMaxSize()) {
        PageHeader("Screenshot", back = back) {
            IconButton({ action(Action.REMOVE) }) { Glyph(R.drawable.ic_trash, "Delete private copy", tint = colors.error) }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = Gutter, end = Gutter, bottom = 28.dp)
        ) {
            item {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 190.dp, max = 370.dp)
                        .aspectRatio(1.14f).clip(Panel).background(Color(0xFF192621))
                        .clickable(enabled = !missing, onClickLabel = "Open full preview") { enlarged = true },
                    contentAlignment = Alignment.Center
                ) {
                    if (missing) Text("File unavailable", color = Color.White)
                    else {
                        Photo(shot, Modifier.matchParentSize(), full = true, label = shot.displayName)
                        Box(Modifier.align(Alignment.BottomEnd).padding(12.dp)) {
                            RoundIcon(R.drawable.ic_expand, Color.Black.copy(alpha = 0.65f), Color.White, 40.dp, 20.dp)
                        }
                    }
                }
            }
            item {
                Text(shot.displayName, style = type.titleLarge)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ModeBadge(shot.type)
                    if (temporary || missing) StatusText(shot, now)
                }
            }
            if (missing) {
                item {
                    Text("The managed file is missing or has changed. Reimport the same original to restore a missing file, or remove this record.", color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton({ action(Action.REMOVE) }) { Text("Remove record") }
                }
            } else {
                if (temporary && shot.isDue(now)) item {
                    Text("This copy has expired and is waiting for cleanup. You can still keep it until cleanup begins.",
                        color = colors.error, style = type.bodyMedium)
                }
                item {
                    if (temporary) {
                        LabelButton("Save permanently", R.drawable.ic_bookmark, { action(Action.PROMOTE) }, Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        LabelButton("Change expiration", R.drawable.ic_timer, { action(Action.RESCHEDULE) },
                            Modifier.fillMaxWidth(), buttonColors = ButtonDefaults.filledTonalButtonColors())
                    } else {
                        LabelButton("Make temporary", R.drawable.ic_timer, { action(Action.RESCHEDULE) },
                            Modifier.fillMaxWidth(), buttonColors = ButtonDefaults.filledTonalButtonColors())
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton({ action(Action.SHARE) }, Modifier.weight(1f).heightIn(min = 50.dp), shape = Tile) {
                            Glyph(R.drawable.ic_share, size = 19.dp)
                            Spacer(Modifier.width(7.dp))
                            Text("Share")
                        }
                        OutlinedButton({ action(Action.EXPORT) }, Modifier.weight(1f).heightIn(min = 50.dp), shape = Tile) {
                            Glyph(R.drawable.ic_export, size = 19.dp)
                            Spacer(Modifier.width(7.dp))
                            Text("Export")
                        }
                    }
                }
            }
            item {
                Section("File information")
                Surface(shape = Panel, color = colors.surfaceContainerLowest) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        InfoRow("Created", formatDate(shot.createdUtc))
                        InfoRow("Expires", shot.expiration?.let { formatDate(it.atLocalClock(now)) } ?: "Never")
                        InfoRow("File size", formatBytes(shot.size))
                        InfoRow("Dimensions", "${shot.width} × ${shot.height}")
                        InfoRow("Format", shot.mimeType)
                        InfoRow("Source", shot.origin.title)
                        InfoRow("Location", "TempShot private storage")
                    }
                }
            }
            item {
                Text("Only the private copy is managed. Removing TempShot also removes its private files. Export a copy to keep it in Pictures.",
                    color = colors.onSurfaceVariant, style = type.bodyMedium)
                if (Build.VERSION.SDK_INT >= 30 && !missing && OutputActions.originalMediaUri(shot.sourceUri) != null) {
                    TextButton({ action(Action.REMOVE_ORIGINAL) }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text("Request removal of original", color = colors.error)
                    }
                } else if (shot.sourceUri != null) {
                    Spacer(Modifier.height(6.dp))
                    Text("Manage the original in the app it came from.", style = type.bodyMedium, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun FullPreview(shot: Screenshot, close: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var x by remember { mutableFloatStateOf(0f) }
    var y by remember { mutableFloatStateOf(0f) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    fun changeZoom(factor: Float, dx: Float = 0f, dy: Float = 0f) {
        scale = factor.coerceIn(1f, 12f)
        val w = bounds.width * (scale - 1f) / 2
        val h = bounds.height * (scale - 1f) / 2
        x = (x + dx).coerceIn(-w, w)
        y = (y + dy).coerceIn(-h, h)
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            Box(
                Modifier.fillMaxSize().onSizeChanged { bounds = it }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ -> changeZoom(scale * zoom, pan.x, pan.y) }
                    }.pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { changeZoom(if (scale > 1f) 1f else 2.5f) })
                    }
            ) {
                Photo(shot, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = x
                    translationY = y
                }, full = true, label = shot.displayName)
            }
            IconButton(close, Modifier.align(Alignment.TopEnd).padding(12.dp).background(Color.Black.copy(0.7f), CircleShape)) {
                Glyph(R.drawable.ic_close, "Close preview", tint = Color.White)
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(16.dp).background(Color.Black.copy(0.7f), CircleShape)) {
                TextButton({ changeZoom(1f) }) { Text("Fit", color = Color.White, textAlign = TextAlign.Center) }
                TextButton({ changeZoom(scale / 1.5f) }) { Text("Zoom out", color = Color.White) }
                TextButton({ changeZoom(scale * 1.5f) }) { Text("Zoom in", color = Color.White) }
            }
        }
    }
}
