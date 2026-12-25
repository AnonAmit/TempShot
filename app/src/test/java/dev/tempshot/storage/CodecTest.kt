package dev.tempshot.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import dev.tempshot.core.ImageFormat
import dev.tempshot.core.InvalidImage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CodecTest {
    @get:Rule val folder = TemporaryFolder()
    private val codec = AndroidImageCodec()

    @Test fun checksRealPngBytesIgnoresFalseExtensionAndProducesBoundedJpeg() {
        val file = folder.newFile("image.jpg")
        val preview = folder.newFile()
        val original = Bitmap.createBitmap(910, 1550, Bitmap.Config.ARGB_8888)
        original.eraseColor(Color.CYAN)
        file.outputStream().use { assertTrue(original.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        val before = file.readBytes()
        val result = codec.inspect(file, preview)
        assertEquals(ImageFormat.PNG, result.format)
        assertEquals(910, result.width)
        assertEquals(1550, result.height)
        assertEquals(preview.length(), result.previewBytes)
        val image = BitmapFactory.decodeFile(preview.absolutePath)
        assertEquals(800, image.height)
        assertTrue(image.width < 800)
        assertArrayEquals(before, file.readBytes())
    }

    @Test fun arbitraryTextWithAnImageExtensionIsRejected() {
        val file = folder.newFile("pretend.png").apply { writeText("This is not a PNG") }
        assertThrows(InvalidImage::class.java) { codec.inspect(file, folder.newFile()) }
    }
}
