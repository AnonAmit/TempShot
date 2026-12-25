package dev.tempshot.ui.importing

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tempshot.R
import dev.tempshot.core.*
import dev.tempshot.database.Screenshot
import dev.tempshot.preferences.Settings
import dev.tempshot.ui.*
import dev.tempshot.ui.common.*

@Composable
fun Sources(request: Prompt.Sources, model: TempShotViewModel) {
    Sheet("Import screenshot", { model.show(null) }) {
        Text("Choose up to $MAX_BATCH images. TempShot makes private copies and leaves your originals in place.",
            style = type.bodyMedium, color = colors.onSurfaceVariant)
        ChoiceRow("Photo picker", R.drawable.ic_image, { model.choose(Origin.PICKER, request.preferred) }, "Select from your photos")
        ChoiceRow("Browse files", R.drawable.ic_file, { model.choose(Origin.DOCUMENT, request.preferred) }, "Choose individual image files")
        ChoiceRow("Choose folder", R.drawable.ic_folder, { model.choose(Origin.TREE, request.preferred) }, "Review images in a folder")
        Notice("You can also tap Share on Android’s screenshot preview and select TempShot. The app doesn’t monitor screenshots.")
    }
}

@Composable
fun FolderChoices(request: Prompt.Folder, model: TempShotViewModel) {
    val page = request.page
    val items = page.choices
    var selected by rememberSaveable(page.tree, page.offset) { mutableStateOf(intArrayOf()) }
    val picked = selected.toSet()
    Sheet("Folder images", { model.show(null) }, footer = {
        if (items.isNotEmpty()) {
            LabelButton("Continue with ${picked.size}", R.drawable.ic_arrow, {
                model.show(Prompt.Save(items.filterIndexed { index, _ -> index in picked }, Origin.TREE, request.preferred))
            }, Modifier.fillMaxWidth(), enabled = picked.isNotEmpty())
        } else LabelButton("Choose another folder", R.drawable.ic_folder,
            { model.choose(Origin.TREE, request.preferred) }, Modifier.fillMaxWidth())
    }) {
        if (items.isEmpty()) Text("No images found directly in this folder. Subfolders aren’t scanned.")
        else {
            Text("Select the images to copy. Changing pages clears this selection.", style = type.bodyMedium, color = colors.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${page.offset + 1}–${page.offset + items.size}", Modifier.weight(1f), style = type.titleMedium)
                TextButton({
                    selected = if (picked.size == items.size) intArrayOf() else items.indices.toList().toIntArray()
                }) { Text(if (picked.size == items.size) "Clear all" else "Select page") }
            }
            items.forEachIndexed { index, candidate ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(index in picked, role = Role.Checkbox, onValueChange = {
                            selected = (if (it) picked + index else picked - index).toIntArray()
                        }), verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(index in picked, null)
                    Spacer(Modifier.width(12.dp))
                    Text(candidate.name ?: "Image ${index + 1}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (page.offset > 0 || page.more) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ model.folder(page.tree, (page.offset - MAX_BATCH).coerceAtLeast(0)) }, enabled = page.offset > 0) {
                Text("Previous")
            }
            TextButton({ model.folder(page.tree, page.offset + MAX_BATCH) }, enabled = page.more) { Text("Next") }
        }
    }
}

@Composable
fun SaveOptions(request: Prompt.Save, settings: Settings, model: TempShotViewModel) {
    var mode by rememberSaveable { mutableStateOf(request.preferred ?: settings.mode) }
    var duration by rememberSaveable { mutableLongStateOf(settings.duration) }
    var rememberChoice by rememberSaveable { mutableStateOf(false) }
    val count = request.choices.size
    val temporary = mode == StorageType.TEMPORARY
    Sheet(if (count == 1) "Save screenshot" else "Save $count screenshots", { model.show(null) }, footer = {
        LabelButton(
            if (temporary) "Save temporarily" else "Save permanently", mode.icon,
            { model.save(request, mode, duration, rememberChoice) }, Modifier.fillMaxWidth(),
            enabled = !temporary || duration in MINUTE..MAX_DURATION
        )
    }) {
        val subtitle = if (count == 1) request.choices.first().name ?: "Shared image" else request.origin.title
        Text(subtitle, style = type.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StorageType.entries.forEach { value ->
                Option(value.title, mode == value, Modifier.weight(1f)) { mode = value }
            }
        }
        if (temporary) {
            DurationPicker(settings.duration, duration) { duration = it }
            Text("Only the private copy expires. Android may run cleanup later.", style = type.bodyMedium, color = colors.onSurfaceVariant)
        } else {
            Notice("Kept privately without expiration. Export to Pictures if you want a copy that survives uninstalling TempShot.")
        }
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleable(rememberChoice, role = Role.Checkbox, onValueChange = { rememberChoice = it }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(rememberChoice, null)
            Spacer(Modifier.width(12.dp))
            Text("Use as my default", style = type.titleSmall)
        }
        Text("Original files stay where they are.", style = type.bodyMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
fun EditDuration(shot: Screenshot?, settings: Settings, now: Moment, model: TempShotViewModel) {
    val moving = shot?.type == StorageType.PERMANENT
    var duration by rememberSaveable { mutableLongStateOf(settings.duration) }
    val valid = duration in MINUTE..MAX_DURATION
    val heading = when {
        shot == null -> "Default expiration"
        moving -> "Make temporary"
        else -> "Change expiration"
    }
    Sheet(heading, { model.show(null) }, footer = {
        LabelButton(
            if (moving) "Make temporary" else "Save expiration",
            R.drawable.ic_timer,
            {
                if (shot == null) model.changeSettings { it.copy(duration = duration) }
                else model.classify(shot.id, StorageType.TEMPORARY, duration)
            }, Modifier.fillMaxWidth(), valid
        )
    }) {
        if (shot == null) Text("Applies to new temporary imports. Existing deadlines stay the same.", color = colors.onSurfaceVariant)
        else {
            Text(shot.displayName, style = type.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (shot.expiration != null) Text("Current expiration · ${formatDate(shot.expiration.atLocalClock(now))}", style = type.bodyMedium)
            Text("The new timer starts now. Cleanup removes this private copy after it expires.", color = colors.onSurfaceVariant)
        }
        DurationPicker(settings.duration, duration) { duration = it }
        if (shot != null && valid) Notice("New expiration · ${formatDate(now.utc + duration)}")
    }
}
