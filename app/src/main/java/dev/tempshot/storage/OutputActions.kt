package dev.tempshot.storage

import android.app.PendingIntent
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.FileProvider
import dev.tempshot.core.Unavailable
import dev.tempshot.database.Screenshot
import java.io.File
import java.io.IOException

class OutputActions(private val context: Context) {
    private val resolver = context.contentResolver

    fun share(shot: Screenshot, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file, shot.displayName)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = shot.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(resolver, "Screenshot", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(intent, "Share screenshot")
    }

    /** Publish only after all bytes have been written. Pending rows stay hidden in the gallery. */
    fun export(shot: Screenshot, file: File): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, shot.displayName)
            put(MediaStore.Images.Media.MIME_TYPE, shot.mimeType)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Screenshots/")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: throw IOException("Gallery unavailable")
        try {
            val target = resolver.openOutputStream(uri, "w") ?: throw IOException("Gallery is read only")
            target.use { output ->
                file.inputStream().use { input ->
                    if (input.copyTo(output) != shot.size) throw IOException("Incomplete export")
                }
            }
            val publish = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            if (resolver.update(uri, publish, null, null) != 1) throw IOException("Could not publish export")
            return uri
        } catch (e: Exception) {
            // This URI is the pending output inserted above, never the imported source.
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    fun requestOriginalRemoval(shot: Screenshot, privateFile: File): PendingIntent {
        val uri = originalMediaUri(shot.sourceUri) ?: throw Unavailable()
        // A provider can recycle IDs. Refuse the request unless both copies still match.
        val original = resolver.openInputStream(uri)?.use(::digest) ?: throw Unavailable()
        if (original.digest != shot.digest || privateFile.inputStream().use(::digest) != original) throw Unavailable()
        return MediaStore.createDeleteRequest(resolver, listOf(uri))
    }

    companion object {
        /** Only concrete, local MediaStore image items can be sent to the system confirmation UI. */
        fun originalMediaUri(raw: String?): Uri? {
            val uri = raw?.let(Uri::parse) ?: return null
            val segments = uri.pathSegments
            if (uri.scheme != "content" || uri.authority != MediaStore.AUTHORITY ||
                uri.query != null || uri.fragment != null || segments.size != 4 ||
                segments[0] !in listOf("external", "external_primary") ||
                segments[1] != "images" || segments[2] != "media" ||
                (segments[3].toLongOrNull() ?: 0) <= 0L
            ) return null
            return uri
        }
    }
}
