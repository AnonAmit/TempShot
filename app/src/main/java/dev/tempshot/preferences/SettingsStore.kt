package dev.tempshot.preferences

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.tempshot.core.DAY
import dev.tempshot.core.MAX_DURATION
import dev.tempshot.core.MINUTE
import dev.tempshot.core.StorageType
import dev.tempshot.ui.theme.AppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.tempShotPreferences by preferencesDataStore(
    name = "preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class Settings(
    val mode: StorageType = StorageType.TEMPORARY,
    val duration: Long = DAY,
    val theme: AppTheme = AppTheme.SYSTEM,
    val background: Boolean = true,
    val notifications: Boolean = false
)

class SettingsStore(private val context: Context) {
    private object Keys {
        val mode = stringPreferencesKey("mode")
        val duration = longPreferencesKey("duration")
        val theme = stringPreferencesKey("theme")
        val background = booleanPreferencesKey("background")
        val notifications = booleanPreferencesKey("notifications")
    }

    private fun read(p: Preferences): Settings = Settings(
        StorageType.entries.firstOrNull { it.name == p[Keys.mode] } ?: StorageType.TEMPORARY,
        p[Keys.duration]?.takeIf { it in MINUTE..MAX_DURATION } ?: DAY,
        AppTheme.entries.firstOrNull { it.name == p[Keys.theme] } ?: AppTheme.SYSTEM,
        p[Keys.background] ?: true,
        p[Keys.notifications] ?: false
    )

    val settings: Flow<Settings> = context.tempShotPreferences.data
        .map(::read)
        .catch {
            if (it is IOException) emit(Settings(background = false)) else throw it
        }

    suspend fun edit(change: (Settings) -> Settings) {
        context.tempShotPreferences.edit { p ->
            val updated = change(read(p))
            require(updated.duration in MINUTE..MAX_DURATION)
            p[Keys.mode] = updated.mode.name
            p[Keys.duration] = updated.duration
            p[Keys.theme] = updated.theme.name
            p[Keys.background] = updated.background
            p[Keys.notifications] = updated.notifications
        }
    }
}
