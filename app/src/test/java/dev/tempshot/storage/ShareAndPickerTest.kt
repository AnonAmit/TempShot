package dev.tempshot.storage

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.core.app.ApplicationProvider
import dev.tempshot.core.MAX_BATCH
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShareAndPickerTest {
    private val own = "dev.tempshot.files"
    private val first = Uri.parse("content://photos/image/1")
    private val second = Uri.parse("content://photos/image/2")
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun singleAndMultipleShareStreamsKeepOrderAndRejectDuplicates() {
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, first)
        assertEquals(listOf(first), SharePayload.read(send, own))
        val multiple = Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, arrayListOf(first, second, first))
        assertEquals(listOf(first, second), SharePayload.read(multiple, own))
        assertEquals(listOf(first, second), SharePayload.read(Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "image/jpeg"
            clipData = ClipData.newRawUri("first", first).apply { addItem(ClipData.Item(second)) }
        }, own))
    }

    @Test fun exportedActivityRejectsPrivateFilesSelfGrantsAndWrongTypes() {
        for (uri in listOf("file:///etc/passwd", "https://example.org", "content://$own/managed/a",
            "content://0@$own/managed/b", "content:///no-authority")) {
            val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
            assertTrue(SharePayload.read(send, own).isEmpty())
        }
        assertTrue(SharePayload.read(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, first), own).isEmpty())
        assertTrue(SharePayload.read(Intent(Intent.ACTION_VIEW).setType("image/*").putExtra(Intent.EXTRA_STREAM, first), own).isEmpty())
        assertTrue(SharePayload.read(Intent(Intent.ACTION_SEND).setType("image/*").putExtra(Intent.EXTRA_STREAM, "invalid"), own).isEmpty())
    }

    @Test fun onlyExplicitMediaStoreImageUrisAreCandidatesForOriginalDeletion() {
        val allowed = "content://media/external_primary/images/media/512"
        assertEquals(Uri.parse(allowed), OutputActions.originalMediaUri(allowed))
        listOf(null, "content://media/picker/0/images/media/512", "content://documents/tree/1",
            "content://media/external/images/media", "content://media/external/images/media/0",
            "content://media/external/video/media/5", "$allowed?token=123"
        ).forEach { assertNull(OutputActions.originalMediaUri(it)) }
    }

    @Test fun nativeImagePickerContractAndResultHandling() {
        val picker = ActivityResultContracts.PickMultipleVisualMedia(MAX_BATCH)
        val intent = picker.createIntent(context, PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        assertEquals(MediaStore.ACTION_PICK_IMAGES, intent.action)
        assertEquals("image/*", intent.type)
        assertEquals(MAX_BATCH, intent.getIntExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 0))
        val selected = Intent().apply {
            clipData = ClipData.newRawUri("picked", first).apply { addItem(ClipData.Item(second)) }
        }
        assertEquals(listOf(first, second), picker.parseResult(Activity.RESULT_OK, selected))
        assertTrue(picker.parseResult(Activity.RESULT_CANCELED, selected).isEmpty())
    }

    @Test fun storageAccessFrameworkUsesDocumentAndExplicitTreeContracts() {
        val open = ActivityResultContracts.OpenMultipleDocuments().createIntent(context, arrayOf("image/*"))
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, open.action)
        assertTrue(open.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
        assertArrayEquals(arrayOf("image/*"), open.getStringArrayExtra(Intent.EXTRA_MIME_TYPES))
        val tree = ActivityResultContracts.OpenDocumentTree().createIntent(context, null)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, tree.action)
    }
}
