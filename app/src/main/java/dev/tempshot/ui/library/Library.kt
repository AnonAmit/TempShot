package dev.tempshot.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.tempshot.R
import dev.tempshot.core.*
import dev.tempshot.database.Screenshot
import dev.tempshot.ui.common.*

enum class Sort(val title: String) {
    NEWEST("Newest first"), OLDEST("Oldest first"), EXPIRY("Expiring first"), LARGEST("Largest first"), NAME("Name")
}

@Composable
fun LibraryScreen(
    all: List<Screenshot>,
    mode: StorageType?,
    now: Moment,
    open: (Screenshot) -> Unit,
    more: (Screenshot) -> Unit,
    import: () -> Unit,
    onBack: () -> Unit
) {
    val source = remember(all, mode) { all.filter { mode == null || it.type == mode } }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var sort by rememberSaveable {
        mutableStateOf(if (mode == StorageType.TEMPORARY) Sort.EXPIRY else Sort.NEWEST)
    }
    val shots = remember(source, sort, query, now.boot) {
        val filtered = if (query.isBlank()) source else source.filter { it.displayName.contains(query.trim(), ignoreCase = true) }
        when (sort) {
            Sort.NEWEST -> filtered
            Sort.OLDEST -> filtered.reversed()
            Sort.EXPIRY -> filtered.sortedBy { it.expiration?.remaining(now) ?: Long.MAX_VALUE }
            Sort.LARGEST -> filtered.sortedByDescending { it.size }
            Sort.NAME -> filtered.sortedBy { it.displayName.lowercase() }
        }
    }
    val gridState = rememberLazyGridState()
    LaunchedEffect(sort, query) { if (shots.isNotEmpty()) gridState.scrollToItem(0) }
    fun clear() { searching = false; query = "" }
    BackHandler(searching) { clear() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            val count = if (source.size == 1) "1 screenshot" else "${source.size} screenshots"
            PageHeader(
                title = mode?.title ?: "All screenshots",
                subtitle = "$count · ${formatBytes(source.sumOf { it.managedSize })}",
                back = if (mode == null) onBack else null
            ) {
                if (source.isNotEmpty()) {
                    IconButton({ if (searching) clear() else searching = true }) {
                        Glyph(if (searching) R.drawable.ic_close else R.drawable.ic_search,
                            if (searching) "Close search" else "Search screenshots")
                    }
                    Box {
                        IconButton({ menu = true }) { Glyph(R.drawable.ic_sort, "Sort screenshots") }
                        DropdownMenu(menu, { menu = false }) {
                            Sort.entries.filter { it != Sort.EXPIRY || mode != StorageType.PERMANENT }.forEach {
                                DropdownMenuItem(
                                    text = { Text(it.title) },
                                    onClick = { sort = it; menu = false },
                                    trailingIcon = { if (it == sort) Glyph(R.drawable.ic_check, "Selected") }
                                )
                            }
                        }
                    }
                }
            }
            if (searching) {
                OutlinedTextField(
                    query, { query = it.take(160) },
                    Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp),
                    shape = Tile, singleLine = true, placeholder = { Text("Search by name") },
                    leadingIcon = { Glyph(R.drawable.ic_search) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Glyph(R.drawable.ic_close, "Clear") } }
                )
            }
            if (shots.isEmpty()) {
                EmptyLibrary(mode, source.isNotEmpty(), if (source.isNotEmpty()) ::clear else import)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (LocalDensity.current.fontScale > 1.3f) 205.dp else 148.dp),
                    modifier = Modifier.fillMaxSize(), state = gridState,
                    contentPadding = PaddingValues(start = Gutter, end = Gutter, top = 8.dp, bottom = 104.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(shots, key = { it.id }) { shot ->
                        ShotTile(shot, now, { open(shot) }, { more(shot) })
                    }
                }
            }
        }
        if (shots.isNotEmpty() && !searching) {
            FloatingActionButton(
                import, Modifier.align(Alignment.BottomEnd).padding(18.dp),
                containerColor = colors.primary, contentColor = colors.onPrimary,
                shape = RoundedCornerShape(19.dp)
            ) { Glyph(R.drawable.ic_add_image, "Import screenshot", 25.dp) }
        }
    }
}

@Composable
private fun EmptyLibrary(mode: StorageType?, noMatch: Boolean, onClick: () -> Unit) {
    androidx.compose.foundation.lazy.LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 20.dp)
    ) {
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(max = 360.dp)) {
                RoundIcon(if (noMatch) R.drawable.ic_search else mode?.icon ?: R.drawable.ic_image,
                    mode?.fill() ?: colors.primaryContainer, mode?.tint() ?: colors.primary, 76.dp, 34.dp)
                Spacer(Modifier.height(20.dp))
                Text(
                    if (noMatch) "No matches" else when (mode) {
                        StorageType.TEMPORARY -> "No temporary screenshots"
                        StorageType.PERMANENT -> "No permanent screenshots"
                        null -> "Your library is empty"
                    }, style = type.titleLarge, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    if (noMatch) "Try a different name or clear your search."
                    else if (mode == StorageType.PERMANENT) "Keep private copies here without an expiration date. Export to Pictures to keep them after uninstalling."
                    else "Import a screenshot and choose how long its private copy should stay. Your original stays in place.",
                    style = type.bodyLarge, color = colors.onSurfaceVariant, textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(22.dp))
                if (noMatch) OutlinedButton(onClick) { Text("Clear search") }
                else LabelButton("Import screenshot", R.drawable.ic_add_image, onClick)
            }
        }
    }
}
