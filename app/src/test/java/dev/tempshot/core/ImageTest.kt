package dev.tempshot.core

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream

class ImageTest {
    @Test fun contentIdentityHasNoDependencyOnPathOrLabel() {
        fun copy(bytes: ByteArray): CopyInfo {
            val sink = ByteArrayOutputStream()
            return copyBounded(bytes.inputStream(), sink).also {
                assertArrayEquals(bytes, sink.toByteArray())
                assertEquals(bytes.size.toLong(), it.size)
            }
        }
        val a = ByteArray(145_327) { it.toByte() }
        assertEquals(copy(a), copy(a.copyOf()))
        assertNotEquals(copy(a), copy(a.copyOf().apply { this[lastIndex]++ }))
        assertEquals(64, copy(a).digest.length)
    }

    @Test fun neverWritesBeyondBoundAndRejectsTruncatedStreams() {
        val sink = ByteArrayOutputStream()
        assertThrows(TooLarge::class.java) { copyBounded(ByteArray(65537).inputStream(), sink, 65536) }
        assertEquals(65536, sink.size())
        assertThrows(InvalidImage::class.java) { copyBounded(ByteArray(0).inputStream(), sink) }
        assertThrows(IOException::class.java) {
            copyBounded(object : InputStream() {
                override fun read(): Int = throw IOException()
            }, sink)
        }
    }

    @Test fun untrustedDisplayNameCannotIntroduceAPathOrSpoofAnExtension() {
        assertEquals("receipt.png", safeDisplayName("../../receipt.exe", ImageFormat.PNG))
        assertEquals("Screenshot.webp", safeDisplayName(null, ImageFormat.WEBP))
        assertEquals("image.jpg", safeDisplayName("im\u202Eage.cmd", ImageFormat.JPEG))
        assertTrue(safeDisplayName("a".repeat(400), ImageFormat.PNG).length <= 84)
    }

    @Test fun boundsAndFormatAreValidatedBeforeDecoding() {
        assertEquals(ImageFormat.PNG, ImageFormat.verified("image/png", 1080, 48000))
        assertThrows(InvalidImage::class.java) { ImageFormat.verified("image/gif", 400, 300) }
        assertThrows(InvalidImage::class.java) { ImageFormat.verified("image/png", 0, 500) }
        assertThrows(TooLarge::class.java) { ImageFormat.verified("image/jpeg", Int.MAX_VALUE, Int.MAX_VALUE) }
    }
}
