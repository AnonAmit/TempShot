package dev.tempshot.ui

import android.app.PendingIntent
import android.content.Intent
import dev.tempshot.core.Origin
import dev.tempshot.core.StorageType
import dev.tempshot.storage.Candidate
import dev.tempshot.storage.FolderPage

enum class Action {
    SHARE, EXPORT, REMOVE, PROMOTE, RESCHEDULE, REMOVE_ORIGINAL, MORE
}

enum class SettingsPage { MODE, DURATION, THEME, PRIVACY, ABOUT, HELP, CLEANUP }

sealed interface Prompt {
    data class Sources(val preferred: StorageType?) : Prompt
    data class Folder(val page: FolderPage, val preferred: StorageType?) : Prompt
    data class Save(val choices: List<Candidate>, val origin: Origin, val preferred: StorageType?) : Prompt
    data class Item(val id: String, val action: Action) : Prompt
    data class Preference(val page: SettingsPage) : Prompt
    data class Summary(val title: String, val text: String, val openId: String? = null) : Prompt
}

sealed interface Event {
    data class Message(val text: String, val openId: String? = null) : Event
    data class Share(val chooser: Intent) : Event
    data class RemoveOriginal(val request: PendingIntent) : Event
    data class Pick(val origin: Origin) : Event
    data object AllowNotification : Event
    data object NotificationSettings : Event
}

data class Progress(val label: String, val completed: Int = 0, val total: Int = 0)
