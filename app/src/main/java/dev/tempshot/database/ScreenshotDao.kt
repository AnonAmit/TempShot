package dev.tempshot.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Transaction
import androidx.room.OnConflictStrategy
import kotlinx.coroutines.flow.Flow

@Dao
interface ScreenshotDao {
    @Query("SELECT * FROM screenshots WHERE state IN ('READY','MISSING') ORDER BY createdUtc DESC, id")
    fun observe(): Flow<List<Screenshot>>

    @Query("SELECT * FROM screenshots")
    suspend fun all(): List<Screenshot>

    @Query("SELECT * FROM screenshots WHERE id = :id")
    suspend fun get(id: String): Screenshot?

    @Query("SELECT * FROM screenshots WHERE digest = :hash")
    suspend fun byDigest(hash: String): Screenshot?

    @Insert
    suspend fun insert(shot: Screenshot)

    @Update
    suspend fun update(shot: Screenshot): Int

    /** An outdated snapshot must never be able to claim a reclassified or extended copy. */
    @Query(
        """UPDATE screenshots SET state = 'EXPIRING'
           WHERE id = :id AND type = 'TEMPORARY' AND state IN ('READY','MISSING')
           AND expires_utc = :utc AND expires_elapsed = :elapsed AND expires_boot = :boot"""
    )
    suspend fun claimExpired(id: String, utc: Long, elapsed: Long, boot: Int): Int

    @Query("DELETE FROM screenshots WHERE id = :id AND state = 'EXPIRING' AND type = 'TEMPORARY'")
    suspend fun finishExpiry(id: String): Int

    @Query("DELETE FROM screenshots WHERE id = :id AND state IN ('READY','MISSING')")
    suspend fun forgetAfterUserDeletion(id: String): Int

    @Query("DELETE FROM screenshots WHERE id = :id AND state = 'IMPORTING'")
    suspend fun abandonUncommitted(id: String): Int

    @Query("SELECT * FROM cleanup_totals WHERE id = 1")
    fun totals(): Flow<CleanupTotals?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureTotals(initial: CleanupTotals)

    @Query("UPDATE cleanup_totals SET count = count + 1, bytes = bytes + :bytes, lastUtc = :utc WHERE id = 1")
    suspend fun incrementTotals(bytes: Long, utc: Long): Int

    @Transaction
    suspend fun recordExpiry(id: String, bytes: Long, utc: Long) {
        check(finishExpiry(id) == 1)
        ensureTotals(CleanupTotals())
        check(incrementTotals(bytes, utc) == 1)
    }

    @Query("SELECT * FROM screenshots WHERE type = 'TEMPORARY' AND state IN ('READY','MISSING','EXPIRING')")
    suspend fun temporary(): List<Screenshot>
}
