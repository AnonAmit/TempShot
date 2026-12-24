package dev.tempshot.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import dev.tempshot.core.StorageType
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MigrationTest {
    @Test fun versionOneToTwoPreservesPermanentScreenshotAndIndices() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "upgrade.db"
        val json = requireNotNull(javaClass.getResourceAsStream("/dev.tempshot.database.TempShotDatabase/1.json"))
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        val schema = json.getJSONArray("entities").getJSONObject(0)
        fun sql(obj: JSONObject) = obj.getString("createSql").replace("\${TABLE_NAME}", "screenshots")
        context.openOrCreateDatabase(name, 0, null).use { old ->
            old.execSQL(sql(schema))
            val indices = schema.getJSONArray("indices")
            for (i in 0 until indices.length()) old.execSQL(sql(indices.getJSONObject(i)))
            old.execSQL(
                """INSERT INTO screenshots VALUES(
                    'old','test.png','old.png','old.jpg',123,'PERMANENT',12,2, 'image/png',
                    1,1,'original','PICKER',NULL,'READY',NULL,NULL,NULL)"""
            )
            old.version = 1
        }
        val db = Room.databaseBuilder(context, TempShotDatabase::class.java, name)
            .addMigrations(TempShotDatabase.FROM_1_TO_2).allowMainThreadQueries().build()
        try {
            assertEquals(StorageType.PERMANENT, db.shots().byDigest("original")?.type)
            assertEquals(2, db.openHelper.readableDatabase.version)
            db.shots().ensureTotals(CleanupTotals())
            assertEquals(1, db.shots().incrementTotals(7, 777))
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
