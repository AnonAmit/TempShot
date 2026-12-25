package dev.tempshot.storage

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import dev.tempshot.core.MAX_BATCH
import dev.tempshot.core.Origin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException
import java.io.IOException

data class Candidate(val uri: Uri, val name: String?)
data class FolderPage(val tree: Uri, val offset: Int, val choices: List<Candidate>, val more: Boolean)

object SharePayload {
    fun read(intent: Intent, ownAuthority: String): List<Uri> {
        if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) return emptyList()
        if (intent.type?.startsWith("image/") != true) return emptyList()
        return try {
            val streams = when (intent.action) {
                Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
                else -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            }
            val candidates = if (streams.isNotEmpty()) streams.take(MAX_BATCH + 1) else {
                val clip = intent.clipData ?: return emptyList()
                (0 until minOf(clip.itemCount, MAX_BATCH + 1)).mapNotNull { clip.getItemAt(it).uri }
            }
            if (candidates.any { !allowed(it, ownAuthority) }) emptyList() else candidates.distinct()
        } catch (_: RuntimeException) {
            // An exported activity must tolerate malformed parcelables.
            emptyList()
        }
    }

    fun allowed(uri: Uri, ownAuthority: String) =
        uri.scheme == ContentResolver.SCHEME_CONTENT &&
            !uri.authority.isNullOrBlank() && uri.authority != ownAuthority &&
            uri.userInfo == null && uri.toString().length <= 8_192
}

class Inputs(context: Context) {
    private val resolver = context.contentResolver
    private val ownAuthority = "${context.packageName}.files"

    private fun checked(uri: Uri): Uri = uri.also {
        if (!SharePayload.allowed(it, ownAuthority)) throw SecurityException("Unsupported content URI")
    }

    suspend fun describe(uris: List<Uri>): List<Candidate> = withContext(Dispatchers.IO) {
        require(uris.size in 1..MAX_BATCH)
        uris.distinct().map { uri ->
            checked(uri)
            val name = runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull()
            Candidate(uri, cleanLabel(name))
        }
    }

    /** Only immediate children are listed. Never walk an entire tree or retain a persistable grant. */
    suspend fun page(tree: Uri, offset: Int = 0): FolderPage = withContext(Dispatchers.IO) {
        checked(tree)
        require(offset >= 0)
        val root = DocumentsContract.getTreeDocumentId(tree)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, root)
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val items = mutableListOf<Candidate>()
        var skipped = 0
        val cursor = resolver.query(children, columns, null, null, null) ?: throw IOException("Folder unavailable")
        cursor.use {
            while (it.moveToNext() && items.size <= MAX_BATCH) {
                val mime = it.getString(2)
                if (mime?.startsWith("image/") != true) continue
                if (skipped++ < offset) continue
                val uri = DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0))
                items += Candidate(checked(uri), cleanLabel(it.getString(1)))
            }
        }
        FolderPage(tree, offset, items.take(MAX_BATCH).distinctBy { it.uri }, items.size > MAX_BATCH)
    }

    fun incoming(item: Candidate, origin: Origin) =
        Incoming(checked(item.uri).toString(), item.name, origin) {
            resolver.openInputStream(item.uri) ?: throw FileNotFoundException()
        }

    private fun cleanLabel(label: String?) =
        label?.take(128)?.replace(Regex("[\\p{C}]"), "")?.trim()?.takeIf { it.isNotEmpty() }
}
