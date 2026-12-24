package dev.tempshot.storage

import dev.tempshot.core.ImageFormat
import dev.tempshot.core.Origin
import dev.tempshot.core.StorageType
import dev.tempshot.database.FileState
import dev.tempshot.database.Screenshot
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

class VaultFilesTest {
    @get:Rule val folder = TemporaryFolder()
    private val files get() = VaultFiles(folder.root)
    private val id = UUID.randomUUID().toString()
    private val shot = Screenshot(
        id, "screenshot.png", "$id.png", "$id.jpg", 0L, StorageType.PERMANENT,
        null, 3, 2, "image/png", 16, 16, "hash", Origin.DOCUMENT, null, FileState.IMPORTING
    )

    @Test fun publishRecoversAfterFirstMoveAndIsIdempotent() {
        files.stage(id, byteArrayOf(1, 2, 3).inputStream()) {}
        files.stagedThumb(id).writeBytes(byteArrayOf(4, 5))
        assertTrue(files.staged(id).renameTo(files.original(shot)))
        files.publish(shot)
        files.publish(shot)
        assertArrayEquals(byteArrayOf(1, 2, 3), files.checkedOriginal(shot).readBytes())
        assertEquals(2L, files.thumbnail(shot).length())
    }

    @Test fun maliciousPathsAreRejectedEvenInDatabaseFields() {
        val outside = File(folder.root, "outside.png").apply { writeText("important") }
        assertThrows(IllegalArgumentException::class.java) { files.staged("../outside") }
        assertThrows(IllegalArgumentException::class.java) { files.removePair(shot.copy(fileName = "../outside.png")) }
        assertThrows(IllegalArgumentException::class.java) { files.removePair(shot.copy(thumbnailName = "../outside.png")) }
        assertTrue(outside.isFile)
    }

    @Test fun orphanCleanupOnlyTouchesKnownAuxiliaryFiles() {
        files.staged(id).writeText("abandoned")
        files.original(shot).writeText("abc")
        files.thumbnail(shot).writeText("xx")
        val unknown = File(files.staged(id).parentFile, "keep.txt").apply { writeText("unknown") }
        val pending = UUID.randomUUID().toString()
        files.staged(pending).writeText("pending")
        assertEquals(2, files.pruneAuxiliary(emptySet(), setOf(pending)))
        assertEquals(id, files.unindexedImages(emptySet()).single().first)
        assertEquals("abc", files.checkedOriginal(shot).readText())
        assertTrue(unknown.exists())
        assertTrue(files.staged(pending).exists())
    }
}
