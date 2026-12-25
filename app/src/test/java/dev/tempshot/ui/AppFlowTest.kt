package dev.tempshot.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import dev.tempshot.MainActivity
import dev.tempshot.TempShotApp
import dev.tempshot.core.StorageType
import dev.tempshot.ui.theme.AppTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AppFlowTest {
    // Robolectric does not run AndroidX Startup before the Compose activity rule.
    @get:Rule(order = 0)
    val scheduler = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<TempShotApp>()
            WorkManagerTestInitHelper.initializeTestWorkManager(app)
            runBlocking { app.services.settings.edit { dev.tempshot.preferences.Settings() } }
        }

        override fun after() {
            val app = ApplicationProvider.getApplicationContext<TempShotApp>()
            runBlocking { app.services.settings.edit { dev.tempshot.preferences.Settings() } }
            WorkManagerTestInitHelper.closeWorkDatabase()
        }
    }
    @get:Rule(order = 1) val ui = createAndroidComposeRule<MainActivity>()
    private val services get() = (ui.activity.application as TempShotApp).services

    private fun awaitText(label: String) {
        ui.waitUntil(45_000) {
            shadowOf(Looper.getMainLooper()).idle()
            ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
        ui.waitForIdle()
    }

    private fun capture(name: String) {
        ui.onNodeWithText("Couldn’t finish the storage check", substring = true).assertDoesNotExist()
        ui.onNodeWithText("Couldn’t schedule cleanup", substring = true).assertDoesNotExist()
        val out = File("build/reports/screenshots/$name.png")
        out.parentFile?.mkdirs()
        // Draw the real decor view on Robolectric's native canvas. PixelCopy's
        // forced redraw waits on a compositor that a JVM test does not have.
        val image = ui.runOnIdle {
            val decor = ui.activity.window.decorView
            Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888).also {
                decor.draw(Canvas(it))
            }
        }
        out.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    @Test fun emptyLibrariesPickerAndThemePreferences() {
        awaitText("Start with a screenshot")
        capture("home")
        ui.onNodeWithText("Import screenshot").performClick()
        awaitText("Photo picker")
        ui.onNodeWithText("Browse files").assertIsDisplayed()
        ui.onNodeWithText("Choose folder").assertIsDisplayed()
        ui.onNodeWithContentDescription("Close").performClick()
        ui.onNodeWithTag("nav-temporary").performClick()
        awaitText("No temporary screenshots")
        ui.onNodeWithTag("nav-permanent").performClick()
        awaitText("No permanent screenshots")
        ui.onNodeWithTag("nav-settings").performClick()
        awaitText("Theme")
        ui.onNodeWithText("Theme").performScrollTo().performClick()
        awaitText("Dark")
        ui.onNodeWithText("Dark").performClick()
        ui.waitUntil(30_000) { runBlocking { services.settings.settings.first().theme == AppTheme.DARK } }
        ui.waitForIdle()
        capture("settings-dark")
    }

    @Test fun shareImportPreviewPromotionDemotionAndDelete() {
        awaitText("Start with a screenshot")
        val bytes = ByteArrayOutputStream().also { stream ->
            Bitmap.createBitmap(320, 580, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(114, 180, 191))
                compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
        }.toByteArray()
        val uri = Uri.parse("content://qa.example/images/1")
        shadowOf(ui.activity.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
        ui.runOnUiThread {
            ViewModelProvider(ui.activity)[TempShotViewModel::class.java].receive(
                Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
            )
        }
        awaitText("Save temporarily")
        ui.onNodeWithText("7 days").performScrollTo().performClick()
        ui.onNodeWithText("Save temporarily").performClick()
        awaitText("Next to expire")
        val shot = runBlocking { services.repository.library.first().single() }
        assertArrayEquals(bytes, services.files.original(shot).readBytes())
        assertEquals(StorageType.TEMPORARY, shot.type)
        ui.onNodeWithTag("nav-temporary").performClick()
        ui.waitForIdle()
        ui.onNodeWithTag("shot-${shot.id}").performClick()
        awaitText("Save permanently")
        capture("details")
        ui.onNodeWithText("Save permanently").performScrollTo().performClick()
        awaitText("Make temporary")
        assertNull(runBlocking { services.repository.library.first().single().expiration })
        ui.onNodeWithText("Make temporary").performClick()
        awaitText("Custom duration")
        ui.onNodeWithText("1 hour").performScrollTo().performClick()
        ui.onAllNodesWithText("Make temporary").onLast().performClick()
        awaitText("Change expiration")
        ui.onNodeWithContentDescription("Delete private copy").performClick()
        awaitText("Delete private copy?")
        ui.onNodeWithText("Delete").performClick()
        awaitText("No temporary screenshots")
        assertFalse(services.files.original(shot).exists())
        assertTrue(runBlocking { services.repository.library.first().isEmpty() })
    }
}
