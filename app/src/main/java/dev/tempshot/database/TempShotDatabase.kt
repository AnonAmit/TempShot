package dev.tempshot.database

import android.content.Context
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** A single aggregate row avoids keeping a history of sensitive file names or URIs. */
@Entity(tableName = "cleanup_totals")
data class CleanupTotals(
    @PrimaryKey val id: Int = 1,
    val count: Long = 0,
    val bytes: Long = 0,
    val lastUtc: Long = 0
)

@Database(entities = [Screenshot::class, CleanupTotals::class], version = 2, exportSchema = true)
abstract class TempShotDatabase : RoomDatabase() {
    abstract fun shots(): ScreenshotDao

    companion object {
        val FROM_1_TO_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """CREATE TABLE IF NOT EXISTS cleanup_totals (
                        id INTEGER NOT NULL PRIMARY KEY, count INTEGER NOT NULL,
                        bytes INTEGER NOT NULL, lastUtc INTEGER NOT NULL)"""
                )
            }
        }

        fun open(context: Context): TempShotDatabase =
            Room.databaseBuilder(context, TempShotDatabase::class.java, "tempshot.db")
                .addMigrations(FROM_1_TO_2)
                .build()
    }
}
