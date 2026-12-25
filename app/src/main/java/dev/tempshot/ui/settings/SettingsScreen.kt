package dev.tempshot.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import dev.tempshot.R
import dev.tempshot.core.*
import dev.tempshot.database.CleanupTotals
import dev.tempshot.database.Screenshot
import dev.tempshot.preferences.Settings
import dev.tempshot.ui.*
import dev.tempshot.ui.common.*

@Composable
fun SettingsScreen(settings: Settings, shots: List<Screenshot>, totals: CleanupTotals, model: TempShotViewModel) {
    fun open(page: SettingsPage) = model.show(Prompt.Preference(page))
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { PageHeader("Settings") }
        item { StorageSummary(shots, totals, Modifier.padding(horizontal = Gutter)) }
        item {
            SettingsGroup("Defaults") {
                PreferenceRow(settings.mode.icon, "Save mode", settings.mode.title) { open(SettingsPage.MODE) }
                PreferenceRow(R.drawable.ic_timer, "Default expiration", formatDuration(settings.duration)) { open(SettingsPage.DURATION) }
                PreferenceRow(R.drawable.ic_theme, "Theme", settings.theme.title) { open(SettingsPage.THEME) }
            }
        }
        item {
            SettingsGroup("Cleanup") {
                PreferenceRow(R.drawable.ic_clean, "Background cleanup",
                    if (settings.background) "Check in the background and when opened" else "Check only when opened",
                    settings.background) { model.changeSettings { it.copy(background = !it.background) } }
                PreferenceRow(R.drawable.ic_bell, "Cleanup summaries", "Notify after background removal", settings.notifications) {
                    model.notifications(!settings.notifications)
                }
                PreferenceRow(R.drawable.ic_trash, "Run cleanup", "Remove expired private copies now") { open(SettingsPage.CLEANUP) }
            }
        }
        item {
            SettingsGroup("About") {
                PreferenceRow(R.drawable.ic_lock, "Privacy", "Storage, originals and permissions") { open(SettingsPage.PRIVACY) }
                PreferenceRow(R.drawable.ic_share, "How to import", "From Android or your gallery") { open(SettingsPage.HELP) }
                PreferenceRow(R.drawable.ic_info, "About TempShot") { open(SettingsPage.ABOUT) }
            }
        }
    }
}

@Composable
private fun SettingsGroup(label: String, rows: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter)) {
        Section(label)
        Surface(shape = Panel, color = colors.surfaceContainerLowest) { Column(content = rows) }
    }
}

@Composable
private fun PreferenceRow(
    @DrawableRes icon: Int, title: String, subtitle: String? = null, checked: Boolean? = null, action: () -> Unit
) {
    Surface(
        action,
        Modifier.fillMaxWidth().semantics {
            if (checked != null) {
                role = Role.Switch
                toggleableState = ToggleableState(checked)
            }
        },
        color = colors.surfaceContainerLowest
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 15.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Glyph(icon, tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text(title, style = type.titleMedium)
                if (subtitle != null) Text(subtitle, color = colors.onSurfaceVariant, style = type.bodyMedium)
            }
            if (checked == null) Glyph(R.drawable.ic_chevron, size = 18.dp, tint = colors.onSurfaceVariant)
            else Switch(checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun StorageSummary(shots: List<Screenshot>, totals: CleanupTotals, modifier: Modifier) {
    val active = remember(shots) { shots.sumOf { it.managedSize } }
    val temporary = remember(shots) { shots.filter { it.type == StorageType.TEMPORARY }.sumOf { it.managedSize } }
    Surface(modifier.fillMaxWidth(), shape = Panel, color = colors.surfaceContainerLowest) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Glyph(R.drawable.ic_storage, tint = colors.primary)
                Text("Private storage", style = type.titleMedium)
            }
            Text(formatBytes(active), style = type.headlineLarge)
            LinearProgressIndicator(
                progress = { if (active > 0) temporary.toFloat() / active else 0f },
                modifier = Modifier.fillMaxWidth().height(8.dp), color = colors.primary,
                trackColor = if (active > 0) colors.secondary else colors.surfaceContainer,
                drawStopIndicator = {}
            )
            StorageType.entries.forEach { mode ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Glyph(mode.icon, size = 17.dp, tint = if (mode == StorageType.TEMPORARY) colors.primary else colors.secondary)
                    Spacer(Modifier.width(8.dp))
                    Text(mode.title, Modifier.weight(1f), style = type.bodyMedium)
                    Text(formatBytes(if (mode == StorageType.TEMPORARY) temporary else active - temporary), style = type.titleSmall)
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Text("Includes thumbnails. Cleanup has freed ${formatBytes(totals.bytes)} across ${totals.count} expired copies.",
                color = colors.onSurfaceVariant, style = type.bodyMedium)
        }
    }
}
