package dev.tempshot.core

import android.content.Context
import android.os.SystemClock
import android.provider.Settings

class AndroidTimeSource(context: Context) : TimeSource {
    private val boot = runCatching {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    override fun now() = Moment(System.currentTimeMillis(), SystemClock.elapsedRealtime(), boot)
}
