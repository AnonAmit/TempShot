package dev.tempshot.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.tempshot.R
import dev.tempshot.core.Moment
import dev.tempshot.core.StorageType
import dev.tempshot.database.FileState
import dev.tempshot.database.Screenshot
import dev.tempshot.preferences.Settings
import dev.tempshot.ui.common.*
import dev.tempshot.ui.importing.*
import dev.tempshot.ui.theme.AppTheme
import kotlinx.coroutines.delay

@Composable
fun BusyDialog(progress: Progress) {
    // Avoid flashing a spinner for a fast local mutation.
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(300); visible = true }
    if (visible) Dialog({}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
        Surface(shape = Panel, color = colors.surfaceContainerLowest) {
            Column(Modifier.padding(26.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (progress.total > 1) LinearProgressIndicator(progress = { progress.completed.toFloat() / progress.total })
                else CircularProgressIndicator()
                Text(progress.label, style = type.titleMedium)
            }
        }
    }
}

@Composable
fun PromptUI(
    request: Prompt, library: List<Screenshot>, settings: Settings, now: Moment,
    model: TempShotViewModel, open: (String) -> Unit
) {
    val dismiss = { model.show(null) }
    when (request) {
        is Prompt.Sources -> Sources(request, model)
        is Prompt.Folder -> FolderChoices(request, model)
        is Prompt.Save -> SaveOptions(request, settings, model)
        is Prompt.Summary -> Sheet(request.title, dismiss, footer = {
            Button(dismiss, Modifier.fillMaxWidth()) { Text("Done") }
        }) { Text(request.text, color = colors.onSurfaceVariant) }
        is Prompt.Preference -> PreferencesDialog(request.page, settings, now, model, dismiss)
        is Prompt.Item -> {
            val shot = library.firstOrNull { it.id == request.id }
            if (shot == null) {
                LaunchedEffect(request) {
                    dismiss()
                    model.message("This copy is no longer available.")
                }
                return
            }
            when (request.action) {
                Action.MORE -> Sheet("Screenshot actions", dismiss) {
                    Text(shot.displayName, style = type.titleMedium)
                    if (shot.state == FileState.READY) {
                        ChoiceRow("Preview", R.drawable.ic_expand, { dismiss(); open(shot.id) })
                        ChoiceRow("Share", R.drawable.ic_share, { model.action(shot, Action.SHARE) })
                        ChoiceRow("Export to Pictures", R.drawable.ic_export, { model.action(shot, Action.EXPORT) })
                        if (shot.type == StorageType.TEMPORARY) {
                            ChoiceRow("Change expiration", R.drawable.ic_timer, { model.action(shot, Action.RESCHEDULE) })
                            ChoiceRow("Save permanently", R.drawable.ic_bookmark, { model.action(shot, Action.PROMOTE) })
                        } else ChoiceRow("Make temporary", R.drawable.ic_timer, { model.action(shot, Action.RESCHEDULE) })
                    }
                    ChoiceRow("Delete private copy", R.drawable.ic_trash, { model.action(shot, Action.REMOVE) }, destructive = true)
                }
                Action.REMOVE -> Confirm(
                    "Delete private copy?",
                    "Remove “${shot.displayName}” and its thumbnail from TempShot? This can’t be undone. Originals and exported copies stay in place.",
                    "Delete", R.drawable.ic_trash, dismiss, { model.delete(shot.id) }, destructive = true
                )
                Action.EXPORT -> Confirm(
                    "Export to Pictures?",
                    "Save a separate copy in Pictures/Screenshots, visible to your gallery. Its lifetime is independent of the private copy.",
                    "Export", R.drawable.ic_export, dismiss, { model.export(shot.id) }
                )
                Action.REMOVE_ORIGINAL -> Confirm(
                    "Remove the original?",
                    "Android will ask you to confirm deletion of the original in your gallery. This private copy will remain in TempShot." +
                        if (shot.type == StorageType.TEMPORARY) " It is still temporary and will expire." else "",
                    "Continue to Android", R.drawable.ic_trash, dismiss, { model.removeOriginal(shot.id) }, destructive = true
                )
                Action.RESCHEDULE -> EditDuration(shot, settings, now, model)
                Action.SHARE, Action.PROMOTE -> Unit // Handled immediately by the view model.
            }
        }
    }
}

@Composable
private fun PreferencesDialog(
    page: SettingsPage,
    settings: Settings,
    now: Moment,
    model: TempShotViewModel,
    dismiss: () -> Unit
) {
    when (page) {
        SettingsPage.MODE -> Sheet("Default save mode", dismiss) {
            Text("You can override this for each import. Importing from a library tab starts with that tab’s mode.",
                style = type.bodyMedium, color = colors.onSurfaceVariant)
            StorageType.entries.forEach { value ->
                ChoiceRow(value.title, value.icon, { model.changeSettings { it.copy(mode = value) } },
                    if (value == StorageType.TEMPORARY) "Expires automatically" else "Keep in TempShot until deleted",
                    selected = value == settings.mode)
            }
        }
        SettingsPage.DURATION -> EditDuration(null, settings, now, model)
        SettingsPage.THEME -> Sheet("Theme", dismiss) {
            AppTheme.entries.forEach { value ->
                ChoiceRow(value.title, R.drawable.ic_theme, { model.changeSettings { it.copy(theme = value) } },
                    selected = value == settings.theme)
            }
        }
        SettingsPage.CLEANUP -> Confirm(
            "Run cleanup?", "Remove expired temporary copies and repair missing thumbnails. Permanent screenshots, original files and exports are protected.",
            "Run cleanup", R.drawable.ic_clean, dismiss, model::cleanNow
        )
        SettingsPage.HELP -> Sheet("How TempShot works", dismiss) {
            Text("1   Take a screenshot", style = type.titleMedium)
            Text("Use your usual Android controls. Tap Share in the screenshot preview or your gallery, then choose TempShot.")
            Text("2   Choose how long to keep it", style = type.titleMedium)
            Text("Set a timer or save permanently. You can also import from photos, files or a folder you choose.")
            Text("3   Manage the original", style = type.titleMedium)
            Text("Android keeps the original. After checking your private copy, delete the original in your gallery if you no longer want it there.")
            Notice("TempShot can’t intercept system screenshots. Android schedules cleanup, so expired copies may remain until the next check.")
        }
        SettingsPage.PRIVACY -> Sheet("Privacy", dismiss) {
            Text("On this device", style = type.titleMedium)
            Text("Screenshots, thumbnails and metadata stay in private app storage. TempShot has no internet permission, analytics, accounts or automatic backups.")
            Text("Only what you choose", style = type.titleMedium)
            Text("TempShot reads the images or folder you select. It stores the source URI to identify an original, without taking a permanent access grant. It never deletes originals automatically.")
            Text("What leaves the app", style = type.titleMedium)
            Text("Share gives another app read access. Export publishes a gallery copy. Those copies can be kept or synced by other apps.")
            Notice("Uninstalling TempShot or clearing app data removes every private copy, including permanent ones. Export anything you want to keep first.")
        }
        SettingsPage.ABOUT -> Sheet("About TempShot", dismiss) {
            val context = LocalContext.current
            val version = remember {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0).versionName
            }
            RoundIcon(R.drawable.ic_mark, colors.primary, colors.onPrimary, 60.dp, 34.dp)
            Text("TempShot $version", style = type.titleLarge)
            Text(stringResource(R.string.tagline))
            Text("Manage local copies of PNG, JPEG and still WebP images. Each image can be up to 64 MiB and 100 megapixels. Import up to 50 at a time.")
            Text("TempShot uses Android’s share sheet and pickers. It doesn’t replace the system screenshot preview or capture your screen.")
        }
    }
}
