package dev.tempshot.database

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import dev.tempshot.core.Expiration
import dev.tempshot.core.ImageFormat
import dev.tempshot.core.Moment
import dev.tempshot.core.Origin
import dev.tempshot.core.StorageType
import dev.tempshot.core.deadline
import dev.tempshot.core.due

/** Only READY and MISSING records appear in the library. The other two states are a durable journal. */
enum class FileState { IMPORTING, READY, MISSING, EXPIRING }

@Entity(
    tableName = "screenshots",
    indices = [
        Index(value = ["digest"], unique = true),
        Index(value = ["type", "state", "expires_utc"]),
        Index(value = ["createdUtc"])
    ]
)
data class Screenshot(
    @PrimaryKey val id: String,
    val displayName: String,
    val fileName: String,
    val thumbnailName: String,
    val createdUtc: Long,
    val type: StorageType,
    @Embedded(prefix = "expires_") val expiration: Expiration?,
    val size: Long,
    val thumbnailSize: Long,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val digest: String,
    val origin: Origin,
    val sourceUri: String?,
    val state: FileState
) {
    val managedSize: Long get() = if (state == FileState.MISSING) 0L else size + thumbnailSize
    val format: ImageFormat get() = ImageFormat.verified(mimeType, width, height)

    fun classified(asType: StorageType, now: Moment, duration: Long): Screenshot =
        copy(type = asType, expiration = asType.deadline(now, duration))

    fun isDue(now: Moment) = type.due(expiration, now)
}
