package dev.tempshot

import android.app.Application
import android.content.Context
import dev.tempshot.cleanup.Maintenance
import dev.tempshot.core.AndroidTimeSource
import dev.tempshot.database.TempShotDatabase
import dev.tempshot.preferences.SettingsStore
import dev.tempshot.storage.AndroidImageCodec
import dev.tempshot.storage.Inputs
import dev.tempshot.storage.OutputActions
import dev.tempshot.storage.VaultFiles
import dev.tempshot.storage.VaultRepository

class TempShotApp : Application() {
    val services by lazy { Services(this) }
}

/** Application-scoped composition root shared by activities and WorkManager. */
class Services(context: Context) {
    val time = AndroidTimeSource(context)
    val settings = SettingsStore(context)
    internal val database = TempShotDatabase.open(context)
    val files = VaultFiles(context.filesDir)
    val repository = VaultRepository(database.shots(), files, AndroidImageCodec(), time)
    val inputs = Inputs(context)
    val outputs = OutputActions(context)
    val maintenance = Maintenance(context, repository, settings)
}
