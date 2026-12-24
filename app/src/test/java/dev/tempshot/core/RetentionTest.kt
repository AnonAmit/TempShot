package dev.tempshot.core

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class RetentionTest {
    private val start = Moment(Instant.parse("2025-03-09T06:30:00Z").toEpochMilli(), 12_345, 4)

    @Test fun durationsIncludeBoundariesAndRejectOverflow() {
        for (duration in presets + listOf(MINUTE, 127 * MINUTE, MAX_DURATION)) {
            val end = Expiration.from(start, duration)
            assertEquals(duration, end.remaining(start))
            assertFalse(StorageType.TEMPORARY.due(end, start.copy(elapsed = end.elapsed - 1)))
            assertTrue(StorageType.TEMPORARY.due(end, start.copy(elapsed = end.elapsed)))
        }
        for (bad in listOf(-1, 0, MINUTE - 1, MAX_DURATION + 1, Long.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { Expiration.from(start, bad) }
        }
    }

    @Test fun timeZoneOrDaylightSavingsChangeOnlyAffectsPresentation() {
        val end = Expiration.from(start, HOUR)
        val ny = ZoneId.of("America/New_York")
        assertTrue(formatDate(start.utc, zone = ny, locale = Locale.US).contains("1:30"))
        assertTrue(formatDate(end.utc, zone = ny, locale = Locale.US).contains("3:30"))
        assertTrue(formatDate(end.utc, zone = ZoneId.of("UTC"), locale = Locale.US).contains("7:30"))
        assertEquals(HOUR, end.utc - start.utc)
    }

    @Test fun sameBootIgnoresWallClockChangesInBothDirections() {
        val end = Expiration.from(start, HOUR)
        for (shift in listOf(-30 * DAY, 4 * DAY)) {
            val changed = start.copy(utc = start.utc + shift, elapsed = start.elapsed + MINUTE)
            assertEquals(59 * MINUTE, end.remaining(changed))
            assertEquals(changed.utc + 59 * MINUTE, end.atLocalClock(changed))
            assertEquals(59 * MINUTE, end.rebased(changed).remaining(changed))
        }
    }

    @Test fun rebootUsesUtcThenReanchorsElapsedTime() {
        val end = Expiration.from(start, DAY)
        val reboot = Moment(start.utc + HOUR, 87, 5)
        assertEquals(23 * HOUR, end.remaining(reboot))
        assertEquals(23 * HOUR, end.rebased(reboot).remaining(reboot.copy(utc = reboot.utc + DAY)))
        assertEquals(23 * HOUR, end.remaining(reboot.copy(boot = -1)))
    }

    @Test fun conversionClearsDeadlineAndCorruptPermanentMetadataCannotQualify() {
        assertNull(StorageType.PERMANENT.deadline(start, DAY))
        val end = StorageType.TEMPORARY.deadline(start, HOUR)!!
        assertFalse(StorageType.PERMANENT.due(end, start.copy(elapsed = end.elapsed)))
        assertFalse(StorageType.TEMPORARY.due(null, start))
    }

    @Test fun countdownDistinguishesExpiryFromPendingCleanup() {
        assertEquals("Expired", countdown(0))
        assertEquals("< 1 min left", countdown(1))
        assertEquals("2h 5m left", countdown(2 * HOUR + 5 * MINUTE))
        assertEquals("1d 1h left", countdown(DAY + HOUR))
        assertEquals("24 hours", formatDuration(DAY))
    }
}
