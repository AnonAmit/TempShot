package dev.tempshot.storage

import dev.tempshot.core.CopyInfo
import dev.tempshot.core.ImageFormat
import dev.tempshot.core.NoSpace
import dev.tempshot.core.Unavailable
import dev.tempshot.core.copyBounded
import dev.tempshot.database.Screenshot
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** No path is derived from the original URI or its display name. */
class VaultFiles(private val root: File) {
    private val originals get() = directory("managed")
    private val previews get() = directory("previews")
    private val staging get() = directory("staging")

    private fun directory(name: String) = File(root, name).also {
        if (!it.isDirectory && !it.mkdirs() && !it.isDirectory) throw IOException("Storage unavailable")
        require(!Files.isSymbolicLink(it.toPath()))
    }

    private fun child(directory: File, name: String): File = File(directory, name).also {
        require(it.parentFile == directory && !Files.isSymbolicLink(it.toPath()))
    }

    fun original(shot: Screenshot): File {
        require(shot.fileName == fileName(shot.id, shot.format))
        return child(originals, shot.fileName)
    }

    fun thumbnail(shot: Screenshot): File {
        require(shot.thumbnailName == thumbnailName(shot.id))
        return child(previews, shot.thumbnailName)
    }

    fun checkedOriginal(shot: Screenshot): File = original(shot).also {
        if (!it.isFile || it.length() != shot.size) throw Unavailable()
    }

    fun staged(id: String): File = child(staging, "${checkedId(id)}.part")
    fun stagedThumb(id: String): File = child(staging, "${checkedId(id)}.preview")

    fun stage(id: String, input: InputStream, checkActive: () -> Unit): CopyInfo {
        val target = staged(id)
        // Reserve space for the thumbnail, database journal and rollback.
        val free = staging.usableSpace - RESERVE
        if (free <= 0) throw NoSpace()
        return try {
            FileOutputStream(target).use { out ->
                val info = copyBounded(input, out, minOf(free, dev.tempshot.core.MAX_BYTES), checkActive)
                out.fd.sync()
                info
            }
        } catch (e: dev.tempshot.core.TooLarge) {
            if (free < dev.tempshot.core.MAX_BYTES) throw NoSpace()
            throw e
        } catch (e: IOException) {
            if (staging.usableSpace <= RESERVE) throw NoSpace()
            throw e
        }
    }

    /** Called only for journaled imports. Finishing a half-published pair is idempotent. */
    fun publish(shot: Screenshot) {
        val image = original(shot)
        if (!image.exists()) move(staged(shot.id), image)
        checkedOriginal(shot)
        val preview = thumbnail(shot)
        if (!preview.exists() && stagedThumb(shot.id).exists()) move(stagedThumb(shot.id), preview)
    }

    fun adoptStaging(from: String, to: String) {
        move(staged(from), staged(to))
        move(stagedThumb(from), stagedThumb(to))
    }

    fun replacePreview(shot: Screenshot) = move(stagedThumb(shot.id), thumbnail(shot))

    private fun move(from: File, to: File) {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    }

    fun removePair(shot: Screenshot) {
        // Keep the database journal until BOTH unlinks have succeeded.
        Files.deleteIfExists(thumbnail(shot).toPath())
        Files.deleteIfExists(original(shot).toPath())
    }

    fun discardStaging(id: String) {
        Files.deleteIfExists(staged(id).toPath())
        Files.deleteIfExists(stagedThumb(id).toPath())
    }

    fun deletePreview(shot: Screenshot) {
        Files.deleteIfExists(thumbnail(shot).toPath())
    }

    /** This method cannot remove a full-size original, even if the DB is empty. */
    fun pruneAuxiliary(liveIds: Set<String>, importing: Set<String>): Int {
        var removed = 0
        fun prune(dir: File, expected: Regex, keep: Set<String>) {
            val files = dir.listFiles() ?: throw IOException("Could not list managed files")
            for (file in files) {
                val id = expected.matchEntire(file.name)?.groupValues?.get(1) ?: continue
                if (id !in keep && file.isFile && Files.deleteIfExists(child(dir, file.name).toPath())) removed++
            }
        }
        prune(staging, STAGE, importing)
        prune(previews, PREVIEW, liveIds)
        return removed
    }

    fun unindexedImages(ids: Set<String>): List<Pair<String, File>> {
        val files = originals.listFiles() ?: throw IOException("Could not list screenshots")
        return files.mapNotNull { file ->
            val id = ORIGINAL.matchEntire(file.name)?.groupValues?.get(1) ?: return@mapNotNull null
            if (id in ids || !file.isFile) null else id to child(originals, file.name)
        }
    }

    companion object {
        private const val RESERVE = 4L * 1024 * 1024
        private const val ID = "[a-f0-9]{8}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{4}-[a-f0-9]{12}"
        private val UUID = Regex(ID)
        private val ORIGINAL = Regex("($ID)\\.(png|jpg|webp)")
        private val PREVIEW = Regex("($ID)\\.jpg")
        private val STAGE = Regex("($ID)\\.(part|preview)")

        private fun checkedId(id: String) = id.also { require(UUID.matches(id)) }
        fun fileName(id: String, format: ImageFormat) = "${checkedId(id)}.${format.extension}"
        fun thumbnailName(id: String) = "${checkedId(id)}.jpg"
    }
}
