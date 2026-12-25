package dev.tempshot

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dev.tempshot.core.Origin
import dev.tempshot.core.StorageType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Exercise the exported activity, Compose, and the real AndroidX Startup initializer together. */
@RunWith(AndroidJUnit4::class)
class ShareActivityTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun awaitText(label: String) {
        ui.waitUntil(45_000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun shareToTemporarySchedulesCleanupOnDevice() {
        val app = ui.activity.application as TempShotApp
        val resolver = app.contentResolver
        val repo = app.services.repository
        val nonce = UUID.randomUUID()
        val uri = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "TempShot-ui-$nonce.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        }))
        try {
            val bitmap = Bitmap.createBitmap(72, 128, Bitmap.Config.ARGB_8888)
            nonce.toString().forEachIndexed { i, c -> bitmap.setPixel(i, 1, 0xff004400.toInt() or c.code) }
            requireNotNull(resolver.openOutputStream(uri)).use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
            awaitText("Import screenshot")
            ui.runOnUiThread {
                ui.activity.startActivity(Intent(Intent.ACTION_SEND)
                    .setPackage(app.packageName)
                    .setType("image/png")
                    .putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }
            awaitText("Save temporarily")
            ui.onNodeWithText("Save temporarily").performClick()
            awaitText("Next to expire")
            val shot = runBlocking { repo.library.first().single { it.sourceUri == uri.toString() } }
            assertEquals(Origin.SHARE, shot.origin)
            assertEquals(StorageType.TEMPORARY, shot.type)
            assertTrue(app.services.files.original(shot).isFile)
            val work = WorkManager.getInstance(app)
            ui.waitUntil(30_000) {
                work.getWorkInfosForUniqueWork("tempshot.next-expiration")
                    .get(10, TimeUnit.SECONDS).any { it.state == WorkInfo.State.ENQUEUED }
            }
        } finally {
            runBlocking {
                repo.library.first().filter { it.sourceUri == uri.toString() }.forEach { repo.delete(it.id) }
                app.services.maintenance.refresh()
            }
            resolver.delete(uri, null, null)
        }
    }
}
