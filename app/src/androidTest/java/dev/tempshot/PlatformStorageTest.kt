package dev.tempshot

import android.app.Activity
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.tempshot.core.DAY
import dev.tempshot.core.MAX_BATCH
import dev.tempshot.core.Origin
import dev.tempshot.core.StorageType
import dev.tempshot.storage.SharePayload
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.util.UUID

/** Run only in an isolated test installation. Only fixture URIs created here are removed. */
@RunWith(AndroidJUnit4::class)
class PlatformStorageTest {
    private val app get() = ApplicationProvider.getApplicationContext<TempShotApp>()

    @Test fun pickerAndShareContractsResolveWithoutMediaPermissions() {
        val picker = ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH)
        val pick = picker.createIntent(app, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        assertEquals("image/*", pick.type)
        assertTrue(pick.action in listOf(MediaStore.ACTION_PICK_IMAGES, Intent.ACTION_OPEN_DOCUMENT,
            "androidx.activity.result.contract.action.PICK_IMAGES", "com.google.android.gms.provider.action.PICK_IMAGES"))
        for (action in listOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)) {
            val share = Intent(action).setType("image/png").setPackage(app.packageName)
            assertEquals(MainActivity::class.java.name, share.resolveActivity(app.packageManager)?.className)
        }
        val permissions = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
        for (permission in listOf("INTERNET", "READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE",
            "MANAGE_EXTERNAL_STORAGE", "READ_MEDIA_IMAGES")) {
            assertFalse("Unexpected permission $permission", "android.permission.$permission" in permissions)
        }
    }

    @Test fun mediaStoreRoundTripPreservesOriginalAndGrantsOnlyRead() = runBlocking {
        val resolver = app.contentResolver
        val services = app.services
        val repo = services.repository
        val name = "TempShot-test-${UUID.randomUUID()}.png"
        val fixture = ByteArrayOutputStream().also {
            Bitmap.createBitmap(70, 150, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(92, 110, 207))
                for ((i, c) in name.withIndex()) setPixel(i, 4, Color.rgb(c.code, 204, 36))
                compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }.toByteArray()
        val original = requireNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        }))
        var export: Uri? = null
        var id: String? = null
        fun bytes(uri: Uri) = requireNotNull(resolver.openInputStream(uri)).use { it.readBytes() }
        try {
            requireNotNull(resolver.openOutputStream(original)).use { it.write(fixture) }
            val selected = ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH)
                .parseResult(Activity.RESULT_OK, Intent().setData(original))
            val item = services.inputs.describe(selected).single()
            val shot = repo.import(services.inputs.incoming(item, Origin.PICKER), StorageType.TEMPORARY, DAY).shot
            id = shot.id
            assertEquals(StorageType.TEMPORARY, shot.type)
            assertArrayEquals(fixture, services.files.original(shot).readBytes())
            assertTrue(services.files.thumbnail(shot).length() > 0)
            val chooser = repo.read(shot.id, services.outputs::share)
            val send = requireNotNull(IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java))
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags and
                (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
            val sent = SharePayload.read(send, "recipient.files").single()
            assertEquals("${app.packageName}.files", sent.authority)
            assertArrayEquals(fixture, bytes(sent))
            export = repo.read(shot.id, services.outputs::export)
            assertNotEquals(original, export)
            resolver.query(export, arrayOf(MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media.IS_PENDING),
                null, null, null)!!.use {
                assertTrue(it.moveToFirst())
                assertEquals("Pictures/Screenshots/", it.getString(0))
                assertEquals(0, it.getInt(1))
            }
            repo.delete(shot.id)
            assertArrayEquals(fixture, bytes(original))
            assertArrayEquals(fixture, bytes(export))
        } finally {
            id?.let { repo.delete(it) }
            export?.let { resolver.delete(it, null, null) }
            resolver.delete(original, null, null)
        }
    }
}
