package dev.tempshot.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

enum class StorageType(val title: String) {
    TEMPORARY("Temporary"), PERMANENT("Permanent")
}

enum class Origin(val title: String) {
    PICKER("Photo picker"), SHARE("Android share sheet"), DOCUMENT("Files"), TREE("Selected folder"),
    RECOVERED("Recovered private copy")
}

const val MINUTE = 60_000L
const val HOUR = 60 * MINUTE
const val DAY = 24 * HOUR
const val MAX_DURATION = 365 * DAY
val presets = listOf(HOUR, DAY, 7 * DAY, 30 * DAY)

data class Moment(val utc: Long, val elapsed: Long, val boot: Int)

fun interface TimeSource {
    fun now(): Moment
}

/**
 * UTC is the portable deadline. Keep a second, monotonic anchor so a clock edit
 * (including a jump forward) cannot destroy files during the current boot.
 * A boot counter is required because elapsedRealtime resets on restart.
 */
data class Expiration(val utc: Long, val elapsed: Long, val boot: Int) {
    fun remaining(now: Moment): Long {
        val sameBoot = boot >= 0 && boot == now.boot
        return if (sameBoot) elapsed - now.elapsed else utc - now.utc
    }

    fun atLocalClock(now: Moment): Long = now.utc + remaining(now)

    fun rebased(now: Moment): Expiration {
        val left = remaining(now)
        return Expiration(now.utc + left, now.elapsed + left, now.boot)
    }

    companion object {
        fun from(now: Moment, duration: Long): Expiration {
            require(duration in MINUTE..MAX_DURATION)
            return Expiration(
                Math.addExact(now.utc, duration),
                Math.addExact(now.elapsed, duration),
                now.boot
            )
        }
    }
}

fun StorageType.deadline(now: Moment, duration: Long): Expiration? =
    if (this == StorageType.TEMPORARY) Expiration.from(now, duration) else null

fun StorageType.due(expiration: Expiration?, now: Moment): Boolean =
    this == StorageType.TEMPORARY && expiration != null && expiration.remaining(now) <= 0

fun formatDuration(millis: Long): String {
    if (millis == DAY) return "24 hours"
    val (unit, size) = when {
        millis % DAY == 0L -> "day" to DAY
        millis % HOUR == 0L -> "hour" to HOUR
        else -> "minute" to MINUTE
    }
    val n = millis / size
    return "$n $unit" + if (n == 1L) "" else "s"
}

fun countdown(millis: Long): String {
    if (millis <= 0) return "Expired"
    if (millis < MINUTE) return "< 1 min left"
    val days = millis / DAY
    val hours = (millis / HOUR) % 24
    val minutes = (millis / MINUTE) % 60
    return when {
        days > 0 -> "${days}d ${hours}h left"
        hours > 0 -> "${hours}h ${minutes}m left"
        else -> "${minutes} min left"
    }
}

fun formatDate(
    utc: Long,
    full: Boolean = true,
    zone: ZoneId = ZoneId.systemDefault(),
    locale: Locale = Locale.getDefault()
): String {
    val pattern = if (full) DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
    else DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    return pattern.withLocale(locale).withZone(zone).format(Instant.ofEpochMilli(utc))
}

fun formatBytes(bytes: Long): String {
    val scale = listOf("B", "KB", "MB", "GB", "TB")
    var size = bytes.toDouble()
    var index = 0
    while (size >= 1000 && index < scale.lastIndex) {
        size /= 1000
        index++
    }
    val decimals = if (index == 0 || size >= 100 || size % 1 == 0.0) 0 else 1
    return "%.${decimals}f %s".format(Locale.getDefault(), size, scale[index])
}
