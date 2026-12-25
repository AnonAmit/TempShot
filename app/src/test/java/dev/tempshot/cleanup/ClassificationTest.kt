package dev.tempshot.cleanup

import dev.tempshot.core.*
import dev.tempshot.database.FileState
import dev.tempshot.database.Screenshot
import org.junit.Assert.*
import org.junit.Test

class ClassificationTest {
    private val now = Moment(1_700_000_000_000, 100, 2)
    private val saved = Screenshot(
        "id", "one.png", "id.png", "id.jpg", now.utc, StorageType.PERMANENT, null,
        122L, 14L, "image/png", 20, 160, "digest", Origin.SHARE, "content://test/1", FileState.READY
    )

    @Test fun conversionOnlyUpdatesTypeAndDeadlineAndCanBeReversed() {
        val temp = saved.classified(StorageType.TEMPORARY, now, 7 * DAY)
        assertEquals(saved.copy(type = StorageType.TEMPORARY, expiration = Expiration.from(now, 7 * DAY)), temp)
        assertEquals(saved, temp.classified(StorageType.PERMANENT, now, 0))
    }

    @Test fun extensionStartsAtConfirmationTimeNotOriginalCreationTime() {
        val later = now.copy(utc = now.utc + HOUR, elapsed = now.elapsed + HOUR)
        val temp = saved.classified(StorageType.TEMPORARY, now, DAY)
        val extended = temp.classified(StorageType.TEMPORARY, later, DAY)
        assertEquals(saved.createdUtc, extended.createdUtc)
        assertEquals(later.utc + DAY, extended.expiration!!.utc)
        assertEquals(DAY, extended.expiration!!.remaining(later))
    }
}
