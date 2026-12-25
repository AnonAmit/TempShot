package dev.tempshot.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dev.tempshot.TempShotApp
import dev.tempshot.cleanup.CleanupNotifications
import dev.tempshot.core.*
import dev.tempshot.database.CleanupTotals
import dev.tempshot.database.Screenshot
import dev.tempshot.preferences.Settings
import dev.tempshot.storage.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.FileNotFoundException
import java.io.IOException

class TempShotViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val services = (app as TempShotApp).services
    private val repository = services.repository
    val files = services.files
    private val requests = Channel<Event>(Channel.BUFFERED)
    val events = requests.receiveAsFlow()
    private val _prompt = MutableStateFlow<Prompt?>(null)
    val prompt = _prompt.asStateFlow()
    private val _progress = MutableStateFlow<Progress?>(null)
    val progress = _progress.asStateFlow()
    private val _error = MutableStateFlow(false)
    val loadError = _error.asStateFlow()

    val settings = services.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val library = repository.library
        .catch { _error.value = true }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val totals = repository.totals.map { it ?: CleanupTotals() }
        .catch { emit(CleanupTotals()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CleanupTotals())

    val now = flow {
        while (true) {
            emit(services.time.now())
            delay(1_000)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), services.time.now())

    fun show(dialog: Prompt?) { _prompt.value = dialog }
    fun message(text: String, id: String? = null) { requests.trySend(Event.Message(text, id)) }

    private fun perform(label: String, task: suspend () -> Unit) {
        if (_progress.value != null) return
        show(null)
        _progress.value = Progress(label)
        viewModelScope.launch {
            try {
                task()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                show(Prompt.Summary("Couldn’t finish", problem(e)))
            } finally {
                _progress.value = null
            }
        }
    }

    fun receive(intent: Intent) {
        val uris = SharePayload.read(intent, "${getApplication<Application>().packageName}.files")
        if (_progress.value != null) {
            message("Finish the current action, then share again.")
        } else if (uris.isEmpty()) {
            show(Prompt.Summary("Can’t read this share", "Share an image from its preview or choose one with the photo picker."))
        } else {
            prepare(uris, Origin.SHARE, null)
        }
    }

    fun choose(origin: Origin, preferred: StorageType?) {
        saved["preferred"] = preferred?.name
        show(null)
        requests.trySend(Event.Pick(origin))
    }

    private fun preferred(): StorageType? =
        saved.get<String>("preferred")?.let { name -> StorageType.entries.firstOrNull { it.name == name } }

    fun selected(uris: List<Uri>, origin: Origin) {
        if (uris.isNotEmpty()) prepare(uris, origin, preferred())
    }

    private fun prepare(uris: List<Uri>, origin: Origin, preferred: StorageType?) {
        if (uris.size > MAX_BATCH) {
            show(Prompt.Summary("Too many images", "Select up to $MAX_BATCH screenshots at once. Nothing was imported."))
            return
        }
        perform("Reading selection…") { show(Prompt.Save(services.inputs.describe(uris), origin, preferred)) }
    }

    fun folder(tree: Uri, offset: Int = 0) = perform("Reading folder…") {
        val page = services.inputs.page(tree, offset)
        show(Prompt.Folder(page, preferred()))
    }

    fun save(request: Prompt.Save, type: StorageType, duration: Long, remember: Boolean) {
        perform("Importing…") {
            val results = mutableListOf<ImportResult>()
            val failures = mutableListOf<String>()
            try {
                for ((index, item) in request.choices.withIndex()) {
                    _progress.value = Progress("Importing ${index + 1} of ${request.choices.size}", index, request.choices.size)
                    try {
                        results += repository.import(services.inputs.incoming(item, request.origin), type, duration)
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (e: Exception) {
                        failures += problem(e)
                    }
                }
            } finally {
                // A partially completed batch still needs its next cleanup if the activity closes.
                withContext(NonCancellable) { planCleanup() }
            }
            if (results.isNotEmpty()) {
                if (remember) updateSettings {
                    it.copy(mode = type, duration = if (type == StorageType.TEMPORARY) duration else it.duration)
                }
            }
            when {
                request.choices.size == 1 && results.isNotEmpty() -> {
                    val item = results.single()
                    val status = when (item.outcome) {
                        Outcome.IMPORTED -> "Saved to ${type.title}"
                        Outcome.DUPLICATE -> "Already in ${item.shot.type.title} · settings unchanged"
                        Outcome.RESTORED -> "Restored to ${item.shot.type.title}"
                    }
                    message(status, item.shot.id)
                }
                request.choices.size == 1 -> show(Prompt.Summary("Couldn’t import", failures.single()))
                else -> {
                    val imported = results.count { it.outcome == Outcome.IMPORTED }
                    val duplicates = results.count { it.outcome == Outcome.DUPLICATE }
                    val restored = results.count { it.outcome == Outcome.RESTORED }
                    val report = buildList {
                        if (imported > 0) add("$imported saved to ${type.title}")
                        if (duplicates > 0) add("$duplicates already in your library. Their settings stayed the same.")
                        if (restored > 0) add("$restored missing copies restored")
                        if (failures.isNotEmpty()) add("${failures.size} couldn’t be imported. " + failures.distinct().joinToString(" "))
                        add("All original files are unchanged.")
                    }
                    show(Prompt.Summary("Import results", report.joinToString("\n\n")))
                }
            }
        }
    }

    fun action(shot: Screenshot, action: Action) {
        when (action) {
            Action.SHARE -> perform("Preparing share…") {
                requests.send(Event.Share(repository.read(shot.id, services.outputs::share)))
            }
            Action.PROMOTE -> classify(shot.id, StorageType.PERMANENT, DAY)
            else -> show(Prompt.Item(shot.id, action))
        }
    }

    fun classify(id: String, type: StorageType, duration: Long) = perform("Updating…") {
        withContext(NonCancellable) {
            repository.classify(id, type, duration)
            planCleanup()
        }
        message(if (type == StorageType.PERMANENT) "Saved permanently in TempShot" else "Expires in ${formatDuration(duration)}")
    }

    fun delete(id: String) = perform("Deleting private copy…") {
        repository.delete(id)
        planCleanup()
        message("Private copy deleted")
    }

    fun export(id: String) = perform("Exporting to Pictures…") {
        repository.read(id, services.outputs::export)
        message("Exported to Pictures/Screenshots")
    }

    fun removeOriginal(id: String) = perform("Checking original…") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val request = repository.read(id, services.outputs::requestOriginalRemoval)
            saved["removal"] = id
            requests.send(Event.RemoveOriginal(request))
        } else {
            message("Remove the original in your gallery on this Android version.")
        }
    }

    fun originalResult(removed: Boolean) {
        val id = saved.remove<String>("removal") ?: return
        if (!removed) message("Original left in place")
        else perform("Updating source…") {
            repository.forgetSource(id)
            message("Original removed by Android")
        }
    }

    fun changeSettings(change: (Settings) -> Settings) {
        show(null)
        viewModelScope.launch {
            updateSettings(change)
            planCleanup()
        }
    }

    private suspend fun updateSettings(change: (Settings) -> Settings) {
        try {
            services.settings.edit(change)
        } catch (_: IOException) {
            message("Couldn’t save preferences. Check free space.")
        }
    }

    fun notifications(requested: Boolean) {
        if (!requested) changeSettings { it.copy(notifications = false) }
        else if (CleanupNotifications.allowed(getApplication())) changeSettings { it.copy(notifications = true) }
        else if (Build.VERSION.SDK_INT >= 33) requests.trySend(Event.AllowNotification)
        else requests.trySend(Event.NotificationSettings)
    }

    fun notificationResult(allowed: Boolean) {
        if (allowed && CleanupNotifications.allowed(getApplication())) changeSettings { it.copy(notifications = true) }
        else message("Cleanup summaries are off. Enable notifications in Android settings.")
    }

    private suspend fun planCleanup() {
        try {
            services.maintenance.refresh()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            message("Couldn’t schedule cleanup. TempShot will check again when opened.")
        }
    }

    fun onResume() {
        viewModelScope.launch {
            try {
                val result = services.maintenance.run()
                if (result.failed > 0) message("Some files need another cleanup attempt.")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                message("Couldn’t finish the storage check. Try again in Settings.")
            }
        }
    }

    fun cleanNow() = perform("Checking private copies…") {
        val result = services.maintenance.run()
        val summary = buildList {
            add(if (result.expired == 0) "No expired copies removed." else
                "${result.expired} expired copies removed. ${formatBytes(result.bytes)} freed.")
            if (result.repaired > 0) add("${result.repaired} storage issues repaired.")
            if (result.failed > 0) add("${result.failed} files need another attempt.")
        }
        show(Prompt.Summary("Cleanup finished", summary.joinToString("\n\n")))
    }

    private fun problem(e: Exception): String = when (e) {
        is InvalidImage -> "Choose a valid PNG, JPEG or still WebP image."
        is TooLarge -> "Each image must be under 64 MiB and 100 megapixels."
        is NoSpace -> "There isn’t enough space. Free up storage and try again."
        is Unavailable -> "The file is missing or has changed. Select the original again."
        is SecurityException -> "Access expired or was denied. Select the image again to grant access."
        is FileNotFoundException -> "This file is no longer available. Select it again."
        is IOException -> "Couldn’t read or write this file. Check access and free space, then try again."
        else -> "Couldn’t finish this action. Check available storage and try again."
    }
}
