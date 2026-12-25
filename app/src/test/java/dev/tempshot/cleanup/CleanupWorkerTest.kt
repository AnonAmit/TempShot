package dev.tempshot.cleanup

import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Before
import org.junit.After
import androidx.work.testing.TestListenableWorkerBuilder
import dev.tempshot.TempShotApp
import dev.tempshot.core.*
import dev.tempshot.database.*
import dev.tempshot.storage.VaultFiles
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TempShotApp::class)
class CleanupWorkerTest {
    private val app get() = ApplicationProvider.getApplicationContext<TempShotApp>()
    private val services get() = app.services
    private val dao get() = services.database.shots()

    @Before fun setupScheduler() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        // DataStore's process singleton outlives individual Robolectric activities.
        runBlocking { services.settings.edit { dev.tempshot.preferences.Settings() } }
    }

    @After fun closeScheduler() {
        runBlocking { services.settings.edit { dev.tempshot.preferences.Settings() } }
        WorkManagerTestInitHelper.closeWorkDatabase()
        services.database.close()
    }

    private suspend fun seed(
        type: StorageType, state: FileState = FileState.READY, missing: Boolean = false
    ): Screenshot {
        val id = UUID.randomUUID().toString()
        val now = services.time.now()
        val shot = Screenshot(
            id, "item.png", VaultFiles.fileName(id, ImageFormat.PNG), VaultFiles.thumbnailName(id),
            now.utc - 2 * HOUR, type, Expiration(now.utc - HOUR, now.elapsed - HOUR, now.boot),
            5, 2, "image/png", 2, 2, id, Origin.DOCUMENT, null, state
        )
        if (!missing) services.files.original(shot).writeText("image")
        services.files.thumbnail(shot).writeText("ok")
        dao.insert(shot)
        return shot
    }

    private suspend fun runWorker() {
        val worker = TestListenableWorkerBuilder<CleanupWorker>(app).build()
        assertEquals(ListenableWorker.Result.success(), worker.doWork())
    }

    @Test fun expiresPrivateFileAndUpdatesRoomOnlyOnce() = runBlocking {
        val temp = seed(StorageType.TEMPORARY)
        runWorker()
        runWorker()
        assertFalse(services.files.original(temp).exists())
        assertFalse(services.files.thumbnail(temp).exists())
        assertNull(dao.get(temp.id))
        assertEquals(1L, dao.totals().first()?.count)
    }

    @Test fun wrongTypeWithExpiredDeadlineCannotBeDeleted() = runBlocking {
        val saved = seed(StorageType.PERMANENT)
        runWorker()
        assertTrue(services.files.original(saved).exists())
        assertEquals(StorageType.PERMANENT, dao.get(saved.id)?.type)
    }

    @Test fun missingPermanentIsReportedAndMissingExpiredRowIsRetired() = runBlocking {
        val saved = seed(StorageType.PERMANENT, missing = true)
        val temp = seed(StorageType.TEMPORARY, missing = true)
        runWorker()
        assertEquals(FileState.MISSING, dao.get(saved.id)?.state)
        assertNull(dao.get(temp.id))
        assertFalse(services.files.thumbnail(temp).exists())
    }

    @Test fun resumesInterruptedJournalEvenAfterFileUnlink() = runBlocking {
        val temp = seed(StorageType.TEMPORARY, FileState.EXPIRING, missing = true)
        val saved = seed(StorageType.PERMANENT, FileState.EXPIRING)
        runWorker()
        assertNull(dao.get(temp.id))
        assertFalse(services.files.thumbnail(temp).exists())
        assertTrue(services.files.original(saved).exists())
        assertEquals(FileState.READY, dao.get(saved.id)?.state)
    }

    @Test fun foregroundOnlySettingPreventsBackgroundDeletionButAllowsResume() = runBlocking {
        val temp = seed(StorageType.TEMPORARY)
        services.settings.edit { it.copy(background = false) }
        runWorker()
        assertTrue(services.files.original(temp).exists())
        services.maintenance.run()
        assertNull(dao.get(temp.id))
    }
}
