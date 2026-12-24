package dev.tempshot.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import dev.tempshot.core.ImageFormat
import dev.tempshot.core.InvalidImage
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ImageInfo(val format: ImageFormat, val width: Int, val height: Int, val previewBytes: Long)

interface ImageCodec {
    /** Verify the bytes and create a durable, bounded preview. */
    fun inspect(image: File, preview: File): ImageInfo
}

class AndroidImageCodec : ImageCodec {
    override fun inspect(image: File, preview: File): ImageInfo {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(image.path, bounds)
        val format = ImageFormat.verified(bounds.outMimeType, bounds.outWidth, bounds.outHeight)
        var width = 0
        var height = 0
        val bitmap = try {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(image)) { decoder, info, _ ->
                if (info.isAnimated || info.mimeType != format.mime) throw InvalidImage()
                width = info.size.width
                height = info.size.height
                ImageFormat.verified(info.mimeType, width, height)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setOnPartialImageListener { false }
                val scale = minOf(1.0, 800.0 / maxOf(width, height))
                decoder.setTargetSize((width * scale).roundToInt().coerceAtLeast(1), (height * scale).roundToInt().coerceAtLeast(1))
            }
        } catch (_: ImageDecoder.DecodeException) {
            throw InvalidImage()
        } catch (_: IllegalArgumentException) {
            throw InvalidImage()
        }
        try {
            // Flatten transparency for the JPEG thumbnail only. Original bytes never change.
            val flat = if (bitmap.hasAlpha()) {
                Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also { copy ->
                    Canvas(copy).apply {
                        drawColor(Color.WHITE)
                        drawBitmap(bitmap, 0f, 0f, null)
                    }
                }
            } else bitmap
            try {
                FileOutputStream(preview).use {
                    if (!flat.compress(Bitmap.CompressFormat.JPEG, 85, it)) throw IOException("Cannot write preview")
                    it.fd.sync()
                }
            } finally {
                if (flat !== bitmap) flat.recycle()
            }
        } finally {
            bitmap.recycle()
        }
        return ImageInfo(format, width, height, preview.length())
    }

    companion object {
        /** The detail surface is bounded even for long scrolling screenshots. */
        fun decodeDisplay(file: File): Bitmap =
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                ImageFormat.verified(info.mimeType, w, h)
                val scale = minOf(1.0, 8192.0 / maxOf(w, h), sqrt(5_000_000.0 / (w.toLong() * h)))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
            }
    }
}
