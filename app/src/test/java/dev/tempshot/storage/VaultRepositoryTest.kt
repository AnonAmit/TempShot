package dev.tempshot.storage

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.tempshot.core.*
import dev.tempshot.database.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VaultRepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var db: TempShotDatabase
    private lateinit var files: VaultFiles
    private lateinit var repo: VaultRepository
    private val dao get() = db.shots()
    private var now = Moment(1_700_000_000_000, 100_000, 10)
    private val fixtureCodec = object : ImageCodec {
        override fun inspect(image: File, preview: File): ImageInfo {
            if (image.readText() == "bad") throw InvalidImage()
            preview.writeBytes(byteArrayOf(1, 2, 3))
            return ImageInfo(ImageFormat.PNG, 100, 200, 3)
        }
    }

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TempShotDatabase::class.java)
            .allowMainThreadQueries().build()
        files = VaultFiles(folder.root)
        repo = VaultRepository(dao, files, fixtureCodec) { now }
    }

    @After fun close() = db.close()

    private fun source(data: String) =
        Incoming("content://fixture/$data", "$data.png", Origin.PICKER) { data.byteInputStream() }

    private suspend fun add(data: String = "a", type: StorageType = StorageType.TEMPORARY) =
        repo.import(source(data), type, HOUR).shot

    private fun advance(millis: Long) {
        now = now.copy(utc = now.utc + millis, elapsed = now.elapsed + millis)
    }

    @Test fun importsAndDeletesOnlyThePrivateCopy() = runBlocking {
        val original = folder.newFile().apply { writeText("data") }
        val source = Incoming("content://fixture/item", "test.png", Origin.DOCUMENT, original::inputStream)
        val shot = repo.import(source, StorageType.TEMPORARY, DAY).shot
        assertEquals("data", files.original(shot).readText())
        assertTrue(files.thumbnail(shot).isFile)
        repo.delete(shot.id)
        assertEquals("data", original.readText())
        assertNull(dao.get(shot.id))
        assertFalse(files.original(shot).exists())
        assertFalse(files.thumbnail(shot).exists())
    }

    @Test fun duplicateDifferentModeDoesNotDowngradeOrOverwrite() = runBlocking {
        val first = add("same", StorageType.PERMANENT)
        val duplicate = repo.import(source("same").copy(name = "new.jpg"), StorageType.TEMPORARY, DAY)
        assertEquals(Outcome.DUPLICATE, duplicate.outcome)
        assertEquals(first, duplicate.shot)
        assertEquals(1, dao.all().size)
        assertNull(repo.nextDelay())
    }

    @Test fun cleanupExpiresAtDeadlineProtectingBothPermanentAndFutureFiles() = runBlocking {
        val old = add()
        val saved = add("kept", StorageType.PERMANENT)
        advance(10)
        val next = add("next")
        advance(HOUR - 10)
        val result = repo.maintain()
        assertEquals(1, result.expired)
        assertEquals(4L, result.bytes)
        assertNull(dao.get(old.id))
        assertFalse(files.original(old).exists())
        assertFalse(files.thumbnail(old).exists())
        assertEquals(saved, dao.get(saved.id))
        assertTrue(files.original(saved).exists())
        assertEquals(next, dao.get(next.id))
        assertEquals(10L, repo.nextDelay())
        assertEquals(1L, dao.totals().first()?.count)
        assertEquals(4L, dao.totals().first()?.bytes)
    }

    @Test fun previouslyExpiredPermanentAndCorruptJournalAreProtected() = runBlocking {
        val shot = add()
        advance(2 * HOUR)
        dao.update(shot.copy(type = StorageType.PERMANENT, state = FileState.EXPIRING))
        val result = repo.maintain()
        assertEquals(0, result.expired)
        assertEquals(FileState.READY, dao.get(shot.id)?.state)
        assertNull(dao.get(shot.id)?.expiration)
        assertTrue(files.original(shot).isFile)
    }

    @Test fun promotionAndDemotionAndExtensionUseFreshDeadlines() = runBlocking {
        val a = add()
        repo.classify(a.id, StorageType.PERMANENT, DAY)
        advance(30 * DAY)
        assertEquals(0, repo.maintain().expired)
        assertNull(dao.get(a.id)?.expiration)
        repo.classify(a.id, StorageType.TEMPORARY, HOUR)
        advance(HOUR - 1)
        repo.classify(a.id, StorageType.TEMPORARY, DAY)
        advance(1)
        assertEquals(0, repo.maintain().expired)
        assertEquals(DAY - 1, repo.nextDelay())
        advance(DAY)
        assertEquals(1, repo.maintain().expired)
    }

    @Test fun repairThumbnailAndRestoreMissingDataWithoutLosingPermanentStatus() = runBlocking {
        val shot = add("important", StorageType.PERMANENT)
        files.thumbnail(shot).delete()
        assertEquals(1, repo.maintain().repaired)
        assertTrue(files.thumbnail(shot).exists())
        files.original(shot).delete()
        repo.maintain()
        assertEquals(FileState.MISSING, dao.get(shot.id)?.state)
        assertFalse(files.thumbnail(shot).exists())
        val restored = repo.import(source("important"), StorageType.TEMPORARY, DAY)
        assertEquals(Outcome.RESTORED, restored.outcome)
        assertEquals(shot.id, restored.shot.id)
        assertEquals(StorageType.PERMANENT, restored.shot.type)
        assertEquals(FileState.READY, restored.shot.state)
        assertTrue(files.original(shot).isFile)
    }

    @Test fun replaysInterruptedCleanupBeforeAndAfterUnlinkOnceOnly() = runBlocking {
        val a = add("one")
        val b = add("two")
        advance(HOUR)
        for (shot in listOf(a, b)) {
            val end = shot.expiration!!
            assertEquals(1, dao.claimExpired(shot.id, end.utc, end.elapsed, end.boot))
        }
        files.removePair(b)
        assertEquals(2, repo.maintain().expired)
        assertEquals(0, repo.maintain().expired)
        assertFalse(files.original(a).exists())
        assertTrue(dao.all().isEmpty())
        assertEquals(2L, dao.totals().first()?.count)
    }

    @Test fun failedUnlinkLeavesJournalForRetryAndDoesNotBlockOtherFiles() = runBlocking {
        val a = add()
        add("second")
        val thumb = files.thumbnail(a)
        assertTrue(thumb.delete())
        assertTrue(thumb.mkdir())
        val blocker = File(thumb, "child").apply { writeText("keep") }
        advance(DAY)
        val result = repo.maintain()
        assertEquals(1, result.failed)
        assertEquals(1, result.expired)
        assertEquals(FileState.EXPIRING, dao.get(a.id)?.state)
        assertTrue(files.original(a).exists())
        assertTrue(blocker.delete())
        assertTrue(thumb.delete())
        assertEquals(1, repo.maintain().expired)
        assertTrue(dao.all().isEmpty())
    }

    @Test fun interruptedImportAndAbandonedStageRecoverSafely() = runBlocking {
        val a = add()
        assertTrue(files.thumbnail(a).renameTo(files.stagedThumb(a.id)))
        dao.update(a.copy(state = FileState.IMPORTING))
        val orphan = files.staged(UUID.randomUUID().toString()).apply { writeText("partial") }
        repo.maintain()
        assertEquals(FileState.READY, dao.get(a.id)?.state)
        assertTrue(files.thumbnail(a).isFile)
        assertFalse(orphan.exists())
    }

    @Test fun unindexedOriginalIsRecoveredAsProtected() = runBlocking {
        val a = add()
        dao.forgetAfterUserDeletion(a.id)
        advance(3 * DAY)
        repo.maintain()
        assertEquals(StorageType.PERMANENT, dao.get(a.id)?.type)
        assertEquals(Origin.RECOVERED, dao.get(a.id)?.origin)
        assertTrue(files.original(a).isFile)
    }

    @Test fun invalidOrRevokedInputNeverCreatesLibraryRecord() = runBlocking {
        assertTrue(runCatching { add("bad") }.exceptionOrNull() is InvalidImage)
        val denied = source("denied").copy(open = { throw SecurityException() })
        assertTrue(runCatching { repo.import(denied, StorageType.TEMPORARY, DAY) }.exceptionOrNull() is SecurityException)
        val failed = source("missing").copy(open = { throw IOException() })
        assertTrue(runCatching { repo.import(failed, StorageType.TEMPORARY, DAY) }.exceptionOrNull() is IOException)
        assertTrue(dao.all().isEmpty())
        assertEquals(0, files.pruneAuxiliary(emptySet(), emptySet()))
    }
}
