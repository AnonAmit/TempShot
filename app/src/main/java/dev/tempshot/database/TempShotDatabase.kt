package dev.tempshot.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [Screenshot::class], version = 1, exportSchema = true)
abstract class TempShotDatabase : RoomDatabase() {
    abstract fun shots(): ScreenshotDao

    companion object {
        fun open(context: Context): TempShotDatabase =
            Room.databaseBuilder(context, TempShotDatabase::class.java, "tempshot.db").build()
    }
}
