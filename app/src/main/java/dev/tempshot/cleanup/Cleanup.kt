package dev.tempshot.cleanup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dev.tempshot.TempShotApp
import dev.tempshot.core.MINUTE
import dev.tempshot.preferences.SettingsStore
import dev.tempshot.storage.CleanupReport
import dev.tempshot.storage.VaultRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

private const val DEADLINE = "tempshot.next-expiration"
private const val SAFETY = "tempshot.daily-maintenance"
private const val CLOCK = "tempshot.clock-change"

class Maintenance(
    private val context: Context,
    private val repository: VaultRepository,
    private val preferences: SettingsStore
) {
    private val planning = Mutex()
    private val work get() = WorkManager.getInstance(context)
    private var scheduledElapsed: Long? = null

    suspend fun refresh() = planning.withLock {
        schedule(preferences.settings.first().background, null, false)
    }

    suspend fun run(trigger: String? = null): CleanupReport = planning.withLock {
        val settings = preferences.settings.first()
        val inBackground = trigger != null
        if (inBackground && !settings.background) {
            schedule(false, trigger, false)
            return@withLock CleanupReport()
        }
        val report = repository.maintain()
        if (inBackground && settings.notifications && report.expired > 0) {
            CleanupNotifications.post(context, report)
        }
        schedule(settings.background, trigger, report.failed > 0)
        report
    }

    /** Keep at most one deadline and a daily backstop while temporary files exist. */
    private suspend fun schedule(enabled: Boolean, trigger: String?, failed: Boolean) {
        val delay = if (enabled) repository.nextDelay() else null
        withContext(Dispatchers.IO) {
            if (delay == null) {
                scheduledElapsed = null
                if (trigger != DEADLINE) work.cancelUniqueWork(DEADLINE)
                work.cancelUniqueWork(SAFETY)
                return@withContext
            }

            val target = android.os.SystemClock.elapsedRealtime() + delay
            if (trigger == null && scheduledElapsed?.let { kotlin.math.abs(it - target) < 1_000 } == true) {
                return@withContext
            }
            val request = OneTimeWorkRequestBuilder<CleanupWorker>()
                .addTag(DEADLINE)
                .setInitialDelay(if (failed) delay.coerceAtLeast(15 * MINUTE) else delay, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()
            // A worker must not cancel itself while queuing its successor.
            val policy = if (trigger == DEADLINE) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
            work.enqueueUniqueWork(DEADLINE, policy, request).result.get()
            val daily = PeriodicWorkRequestBuilder<CleanupWorker>(24, TimeUnit.HOURS)
                .addTag(SAFETY)
                .setInitialDelay(24, TimeUnit.HOURS)
                .build()
            work.enqueueUniquePeriodicWork(SAFETY, ExistingPeriodicWorkPolicy.KEEP, daily).result.get()
            scheduledElapsed = target
        }
    }
}

class CleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val maintenance = (applicationContext as TempShotApp).services.maintenance
            maintenance.run(when {
                DEADLINE in tags -> DEADLINE
                SAFETY in tags -> SAFETY
                else -> CLOCK
            })
            Result.success()
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

/** WorkManager persists jobs across reboot. Rebase wall and elapsed deadlines on system changes. */
class ClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_CHANGED && intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val refresh = OneTimeWorkRequestBuilder<CleanupWorker>().addTag(CLOCK).build()
        WorkManager.getInstance(context).enqueueUniqueWork(CLOCK, ExistingWorkPolicy.REPLACE, refresh)
    }
}
