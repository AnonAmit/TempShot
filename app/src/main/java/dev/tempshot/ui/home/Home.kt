package dev.tempshot.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tempshot.R
import dev.tempshot.core.*
import dev.tempshot.database.Screenshot
import dev.tempshot.ui.common.*
import dev.tempshot.ui.theme.LocalAccents

@Composable
fun HomeScreen(
    shots: List<Screenshot>,
    now: Moment,
    onImport: () -> Unit,
    onLibrary: (StorageType?) -> Unit,
    onHelp: () -> Unit,
    onOpen: (Screenshot) -> Unit,
    onMore: (Screenshot) -> Unit
) {
    val groups = remember(shots) { shots.groupBy { it.type } }
    val temporary = groups[StorageType.TEMPORARY].orEmpty()
    val permanent = groups[StorageType.PERMANENT].orEmpty()
    val next = remember(temporary, now.boot) {
        temporary.filter { it.expiration != null }.sortedBy { it.expiration?.remaining(now) }.take(2)
    }
    val total = remember(shots) { shots.sumOf { it.managedSize } }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (LocalDensity.current.fontScale > 1.3f) 205.dp else 148.dp),
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 10.dp, bottom = 24.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(39.dp).clip(RoundedCornerShape(13.dp)).background(LocalAccents.current.hero),
                    contentAlignment = Alignment.Center
                ) { Glyph(R.drawable.ic_mark, size = 26.dp, tint = LocalAccents.current.highlight) }
                Spacer(Modifier.width(11.dp))
                Text("TempShot", Modifier.weight(1f).semantics { heading() }, style = type.headlineMedium)
                IconButton(onHelp) { Glyph(R.drawable.ic_info, "How TempShot works", 24.dp, colors.onSurfaceVariant) }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { LibraryHero(shots.size, total, onImport) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val large = LocalDensity.current.fontScale > 1.35f
            if (large) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ModeCard(StorageType.TEMPORARY, temporary, Modifier.fillMaxWidth()) { onLibrary(StorageType.TEMPORARY) }
                    ModeCard(StorageType.PERMANENT, permanent, Modifier.fillMaxWidth()) { onLibrary(StorageType.PERMANENT) }
                }
            } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ModeCard(StorageType.TEMPORARY, temporary, Modifier.weight(1f)) { onLibrary(StorageType.TEMPORARY) }
                ModeCard(StorageType.PERMANENT, permanent, Modifier.weight(1f)) { onLibrary(StorageType.PERMANENT) }
            }
        }
        if (next.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Section("Next to expire", "View all") { onLibrary(StorageType.TEMPORARY) }
                    Surface(color = colors.surfaceContainerLowest, shape = Panel) {
                        Column {
                            next.forEachIndexed { index, shot ->
                                if (index > 0) HorizontalDivider(Modifier.padding(start = 80.dp), color = colors.outlineVariant)
                                Upcoming(shot, now) { onOpen(shot) }
                            }
                        }
                    }
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Section("Recent screenshots", if (shots.size > 4) "View all" else null) { onLibrary(null) }
        }
        if (shots.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { GettingStarted(onHelp) }
        } else {
            items(shots.take(4), key = { it.id }) { shot ->
                ShotTile(shot, now, { onOpen(shot) }, { onMore(shot) })
            }
        }
    }
}

@Composable
private fun LibraryHero(count: Int, bytes: Long, onImport: () -> Unit) {
    val accents = LocalAccents.current
    Surface(color = accents.hero, contentColor = Color.White, shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(18.dp)) {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val showArt = maxWidth >= 240.dp && LocalDensity.current.fontScale <= 1.4f
                if (showArt) SnapshotArt(Modifier.align(Alignment.CenterEnd).widthIn(max = 168.dp)
                    .fillMaxWidth(0.48f).aspectRatio(164 / 136f))
                Column(
                    Modifier.align(Alignment.CenterStart).fillMaxWidth(if (showArt) 0.57f else 1f)
                        .padding(start = 3.dp, top = 4.dp, bottom = 4.dp)
                ) {
                    Text("Your library", style = type.labelLarge, color = accents.heroMuted)
                    Spacer(Modifier.height(5.dp))
                    Text(count.toString(), style = type.displaySmall)
                    Text(if (count == 1) "screenshot" else "screenshots", style = type.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Glyph(R.drawable.ic_storage, size = 15.dp, tint = accents.heroMuted)
                        Spacer(Modifier.width(6.dp))
                        Text("${formatBytes(bytes)} used", color = accents.heroMuted, style = type.labelMedium)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            LabelButton("Import screenshot", R.drawable.ic_add_image, onImport, Modifier.fillMaxWidth(),
                buttonColors = ButtonDefaults.buttonColors(containerColor = accents.highlight, contentColor = accents.ink))
        }
    }
}

@Composable
private fun ModeCard(mode: StorageType, shots: List<Screenshot>, modifier: Modifier, onClick: () -> Unit) {
    val bytes = remember(shots) { shots.sumOf { it.managedSize } }
    Surface(onClick, modifier, shape = Panel, color = mode.fill(), contentColor = mode.tint()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Glyph(mode.icon, size = 24.dp)
                Spacer(Modifier.weight(1f))
                Text(shots.size.toString(), style = type.headlineMedium)
            }
            Spacer(Modifier.height(12.dp))
            Text(mode.title, style = type.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(formatBytes(bytes), Modifier.weight(1f), style = type.labelMedium)
                Glyph(R.drawable.ic_arrow, size = 18.dp)
            }
        }
    }
}

@Composable
private fun Upcoming(shot: Screenshot, now: Moment, open: () -> Unit) {
    Surface(open, color = Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Photo(shot, Modifier.size(52.dp).clip(RoundedCornerShape(13.dp)).background(colors.surfaceContainerHigh))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(shot.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis, style = type.titleSmall)
                StatusText(shot, now)
            }
            Glyph(R.drawable.ic_chevron, size = 19.dp, tint = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun GettingStarted(help: () -> Unit) {
    Surface(shape = Panel, color = colors.surfaceContainerLowest) {
        Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            RoundIcon(R.drawable.ic_share, colors.surfaceContainer, colors.primary, 44.dp)
            Column {
                Text("Start with a screenshot", style = type.titleMedium)
                Spacer(Modifier.height(5.dp))
                Text("Tap Share on a screenshot and choose TempShot, or import one from your photos.",
                    style = type.bodyMedium, color = colors.onSurfaceVariant)
                TextButton(help, contentPadding = PaddingValues(0.dp)) {
                    Text("How it works", style = type.titleSmall)
                    Glyph(R.drawable.ic_chevron, size = 16.dp)
                }
            }
        }
    }
}
