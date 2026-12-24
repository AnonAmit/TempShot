package dev.tempshot.core

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale

const val MAX_BYTES = 64L * 1024 * 1024
const val MAX_BATCH = 50
private const val MAX_PIXELS = 100_000_000L

class InvalidImage : IOException("This is not a supported still image.")
class TooLarge : IOException("Image exceeds the size limit.")
class NoSpace : IOException("Not enough local storage.")
class Unavailable : IOException("The private file is not available.")

enum class ImageFormat(val mime: String, val extension: String) {
    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg"),
    WEBP("image/webp", "webp");

    companion object {
        fun verified(mime: String?, width: Int, height: Int): ImageFormat {
            if (width <= 0 || height <= 0) throw InvalidImage()
            if (width.toLong() * height > MAX_PIXELS || maxOf(width, height) > 65_535) throw TooLarge()
            return entries.firstOrNull { it.mime == mime } ?: throw InvalidImage()
        }
    }
}

data class CopyInfo(val size: Long, val digest: String)

/** Stream once and hash the actual bytes. A provider's size, name and MIME are only hints. */
fun copyBounded(
    input: InputStream,
    output: OutputStream,
    limit: Long = MAX_BYTES,
    checkActive: () -> Unit = {}
): CopyInfo {
    val hash = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        checkActive()
        val read = input.read(buffer)
        if (read == -1) break
        if (read == 0) throw IOException("Stream made no progress")
        total += read
        if (total > limit) throw TooLarge()
        hash.update(buffer, 0, read)
        output.write(buffer, 0, read)
    }
    if (total == 0L) throw InvalidImage()
    return CopyInfo(total, hash.digest().joinToString("") { "%02x".format(Locale.ROOT, it) })
}

private val unsafeName = Regex("[\\p{C}\\\\/:*?\"<>|]")
fun safeDisplayName(label: String?, format: ImageFormat): String {
    val base = label.orEmpty().substringBeforeLast('.')
        .replace(unsafeName, "").trim(' ', '.').take(80).trim()
        .ifBlank { "Screenshot" }
    return "$base.${format.extension}"
}
