package dev.tempshot.database

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import dev.tempshot.core.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomTest {
    private lateinit var db: TempShotDatabase
    private val dao get() = db.shots()
    private val now = Moment(1_700_000_000_000, 820_000, 5)
    private val id = UUID.randomUUID().toString()
    private val shot = Screenshot(
        id, "Example.png", "$id.png", "$id.jpg", now.utc,
        StorageType.TEMPORARY, Expiration.from(now, HOUR), 34, 22, "image/png", 3, 3,
        "content-hash", Origin.SHARE, "content://photos/example", FileState.READY
    )

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), TempShotDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    @Test fun insertUpdateDeleteAndNullableEmbeddedDeadline() = runBlocking {
        dao.insert(shot)
        assertEquals(shot, dao.get(id))
        val permanent = shot.classified(StorageType.PERMANENT, now, DAY)
        assertEquals(1, dao.update(permanent))
        assertEquals(permanent, dao.get(id))
        assertNull(dao.get(id)!!.expiration)
        assertEquals(1, dao.forgetAfterUserDeletion(id))
        assertNull(dao.get(id))
    }

    @Test fun uniqueDigestAndRollbackPreventPartialRecords() = runBlocking {
        val result = runCatching {
            db.withTransaction {
                dao.insert(shot)
                dao.insert(shot.copy(id = UUID.randomUUID().toString()))
            }
        }
        assertTrue(result.isFailure)
        assertTrue(dao.all().isEmpty())
    }

    @Test fun staleWorkerCannotClaimConvertedOrExtendedFile() = runBlocking {
        val old = shot.expiration!!
        dao.insert(shot)
        dao.update(shot.classified(StorageType.TEMPORARY, now, 7 * DAY))
        assertEquals(0, dao.claimExpired(id, old.utc, old.elapsed, old.boot))
        dao.update(shot.copy(type = StorageType.PERMANENT))
        assertEquals(0, dao.claimExpired(id, old.utc, old.elapsed, old.boot))
        dao.update(shot.copy(type = StorageType.PERMANENT, state = FileState.EXPIRING))
        assertEquals(0, dao.finishExpiry(id))
        assertNotNull(dao.get(id))
    }
}
