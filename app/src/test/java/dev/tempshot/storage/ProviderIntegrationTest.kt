package dev.tempshot.storage

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import dev.tempshot.core.*
import dev.tempshot.database.FileState
import dev.tempshot.database.Screenshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File
import java.io.IOException

/** Exercise Android's resolver boundary and publication protocol using a file-backed test provider. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProviderIntegrationTest {
    @get:Rule val folder = TemporaryFolder()
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val source = Uri.parse("content://media/external/images/media/100")
    private val destination = Uri.parse("content://media/external_primary/images/media/200")

    private inner class Provider(val target: File) : ContentProvider() {
        val calls = mutableListOf<String>()
        var allowPublish = true
        override fun onCreate() = true
        override fun getType(uri: Uri) = "image/png"

        override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
            selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
            assertEquals("content://qa.files/tree/pictures/document/pictures/children", uri.toString())
            return MatrixCursor(projection!!).apply {
                addRow(arrayOf("dir", "subfolder", "vnd.android.document/directory"))
                addRow(arrayOf("notes", "notes.txt", "text/plain"))
                for (i in 1..52) addRow(arrayOf("id$i", "shot$i.png", "image/png"))
            }
        }

        override fun insert(uri: Uri, values: ContentValues?): Uri {
            assertEquals("Pictures/Screenshots/", values!!.getAsString(MediaStore.Images.Media.RELATIVE_PATH))
            assertEquals(1, values.getAsInteger(MediaStore.Images.Media.IS_PENDING))
            calls += "insert"
            return destination
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            assertEquals(destination, uri)
            calls += "write"
            return ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_TRUNCATE)
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
            assertEquals(destination, uri)
            assertTrue(target.length() > 0)
            assertEquals(0, values!!.getAsInteger(MediaStore.Images.Media.IS_PENDING))
            calls += "publish"
            return if (allowPublish) 1 else 0
        }

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
            assertEquals(destination, uri)
            calls += "rollback"
            return 1
        }
    }

    @Test fun treeIsNonRecursiveAndPaginatesOnlyImages() = runBlocking {
        ShadowContentResolver.registerProviderInternal("qa.files", Provider(folder.newFile()))
        val inputs = Inputs(context)
        val tree = Uri.parse("content://qa.files/tree/pictures")
        val page = inputs.page(tree)
        assertEquals(MAX_BATCH, page.choices.size)
        assertTrue(page.more)
        val last = inputs.page(tree, MAX_BATCH)
        assertFalse(last.more)
        assertEquals(listOf("shot51.png", "shot52.png"), last.choices.map { it.name })
    }

    @Test fun publicationRollsBackOnlyPendingOutputOnError() {
        val file = folder.newFile().apply { writeText("fixture") }
        val output = folder.newFile()
        val provider = Provider(output)
        provider.attachInfo(context, android.content.pm.ProviderInfo().apply {
            authority = "media"
            exported = true
        })
        ShadowContentResolver.registerProviderInternal("media", provider)
        val shot = Screenshot("id", "receipt.png", "id.png", "id.jpg", 0, StorageType.TEMPORARY,
            Expiration(1, 1, 1), file.length(), 3, "image/png", 20, 20, "hash", Origin.SHARE,
            source.toString(), FileState.READY)
        val actions = OutputActions(context)
        assertEquals(destination, actions.export(shot, file))
        assertArrayEquals(file.readBytes(), output.readBytes())
        assertEquals(listOf("insert", "write", "publish"), provider.calls)
        provider.calls.clear()
        provider.allowPublish = false
        assertThrows(IOException::class.java) { actions.export(shot, file) }
        assertEquals(listOf("insert", "write", "publish", "rollback"), provider.calls)
        assertTrue(file.exists())
    }
}
