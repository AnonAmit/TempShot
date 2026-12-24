package dev.tempshot.storage

import dev.tempshot.core.CopyInfo
import dev.tempshot.core.Moment
import dev.tempshot.core.Origin
import dev.tempshot.core.StorageType
import dev.tempshot.core.TimeSource
import dev.tempshot.core.Unavailable
import dev.tempshot.core.copyBounded
import dev.tempshot.core.deadline
import dev.tempshot.core.safeDisplayName
import dev.tempshot.database.FileState
import dev.tempshot.database.Screenshot
import dev.tempshot.database.ScreenshotDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlin.math.abs

data class Incoming(
    val uri: String,
    val name: String?,
    val origin: Origin,
    val open: () -> InputStream
)

enum class Outcome { IMPORTED, DUPLICATE, RESTORED }

data class ImportResult(val shot: Screenshot, val outcome: Outcome)

data class CleanupReport(
    val expired: Int = 0,
    val bytes: Long = 0,
    val repaired: Int = 0,
    val failed: Int = 0
)

private object Discard : OutputStream() {
    override fun write(b: Int) = Unit
    override fun write(bytes: ByteArray, offset: Int, count: Int) = Unit
}

fun digest(input: InputStream): CopyInfo = copyBounded(input, Discard)

/**
 * One process, one instance, one writer. The mutex also spans a reader's export so
 * cleanup cannot unlink an image halfway through a copy. SQLite guards protect
 * the destructive transition independently of this in-process lock.
 */
class VaultRepository(
    private val dao: ScreenshotDao,
    private val files: VaultFiles,
    private val codec: ImageCodec,
    private val time: TimeSource
) {
    private val mutex = Mutex()
    val library = dao.observe()
    val totals = dao.totals()

    private suspend fun <T> exclusive(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { mutex.withLock { block() } }

    suspend fun import(source: Incoming, type: StorageType, duration: Long): ImportResult = exclusive {
        val id = UUID.randomUUID().toString()
        val context = currentCoroutineContext()
        var journaled = false
        try {
            val copy = source.open().use { files.stage(id, it) { context.ensureActive() } }
            val previous = dao.byDigest(copy.digest)
            if (previous != null) {
                if (previous.state == FileState.EXPIRING) throw Unavailable()
                if (previous.state == FileState.IMPORTING) {
                    val ready = finishPublication(previous)
                    return@exclusive ImportResult(ready, Outcome.RESTORED)
                }
                if (files.original(previous).isFile) {
                    files.checkedOriginal(previous)
                    return@exclusive ImportResult(repairAvailable(previous), Outcome.DUPLICATE)
                }
                // Restore missing data without changing retention. A duplicate must
                // never downgrade a user's permanent copy to temporary.
                val info = codec.inspect(files.staged(id), files.stagedThumb(id))
                val restored = previous.copy(
                    sourceUri = source.uri, origin = source.origin,
                    state = FileState.IMPORTING, thumbnailSize = info.previewBytes
                )
                withContext(NonCancellable) {
                    files.adoptStaging(id, previous.id)
                    check(dao.update(restored) == 1)
                    ImportResult(finishPublication(restored), Outcome.RESTORED)
                }
            } else {
                val info = codec.inspect(files.staged(id), files.stagedThumb(id))
                context.ensureActive()
                val now = time.now()
                val shot = newShot(id, source.name, source.origin, source.uri, info, copy, now, type, duration)
                withContext(NonCancellable) {
                    dao.insert(shot)
                    journaled = true
                    ImportResult(finishPublication(shot), Outcome.IMPORTED)
                }
            }
        } finally {
            // Preserve the only remaining copy of a partially published import.
            if (!journaled) runCatching { files.discardStaging(id) }
        }
    }

    private fun newShot(
        id: String, name: String?, origin: Origin, uri: String?, info: ImageInfo,
        copy: CopyInfo, now: Moment, type: StorageType, duration: Long
    ) = Screenshot(
        id = id,
        displayName = safeDisplayName(name, info.format),
        fileName = VaultFiles.fileName(id, info.format),
        thumbnailName = VaultFiles.thumbnailName(id),
        createdUtc = now.utc,
        type = type,
        expiration = type.deadline(now, duration),
        size = copy.size,
        thumbnailSize = info.previewBytes,
        mimeType = info.format.mime,
        width = info.width,
        height = info.height,
        digest = copy.digest,
        origin = origin,
        sourceUri = uri,
        state = FileState.IMPORTING
    )

    private suspend fun finishPublication(shot: Screenshot): Screenshot {
        files.publish(shot)
        val ready = repairAvailable(shot)
        files.discardStaging(shot.id)
        return ready
    }

    private fun needsPreview(shot: Screenshot): Boolean {
        val thumb = files.thumbnail(shot)
        return !thumb.isFile || thumb.length() != shot.thumbnailSize || thumb.length() == 0L
    }

    private suspend fun repairAvailable(shot: Screenshot): Screenshot {
        var repaired = shot.copy(state = FileState.READY)
        if (needsPreview(shot)) {
            val info = codec.inspect(files.checkedOriginal(shot), files.stagedThumb(shot.id))
            files.replacePreview(shot)
            repaired = repaired.copy(thumbnailSize = info.previewBytes)
        }
        if (repaired != shot) check(dao.update(repaired) == 1)
        return repaired
    }

    private suspend fun available(id: String): Screenshot {
        val shot = dao.get(id)?.takeIf { it.state == FileState.READY } ?: throw Unavailable()
        try {
            files.checkedOriginal(shot)
        } catch (e: Unavailable) {
            markMissing(shot)
            throw e
        }
        return shot
    }

    private suspend fun markMissing(shot: Screenshot) {
        files.deletePreview(shot)
        if (shot.state != FileState.MISSING) dao.update(shot.copy(state = FileState.MISSING))
    }

    suspend fun classify(id: String, type: StorageType, duration: Long) = exclusive {
        val updated = available(id).classified(type, time.now(), duration)
        check(dao.update(updated) == 1)
        updated
    }

    suspend fun <T> read(id: String, use: (Screenshot, File) -> T): T = exclusive {
        val shot = available(id)
        use(shot, files.checkedOriginal(shot))
    }

    suspend fun forgetSource(id: String) = exclusive {
        val shot = dao.get(id) ?: return@exclusive
        dao.update(shot.copy(sourceUri = null))
        Unit
    }

    /** Only reachable through explicit, confirmed user action. */
    suspend fun delete(id: String) = exclusive {
        val shot = dao.get(id) ?: return@exclusive
        if (shot.state != FileState.READY && shot.state != FileState.MISSING) throw Unavailable()
        withContext(NonCancellable) {
            files.removePair(shot)
            check(dao.forgetAfterUserDeletion(id) == 1)
        }
    }

    suspend fun nextDelay(): Long? = exclusive {
        val now = time.now()
        dao.temporary().mapNotNull {
            if (it.state == FileState.EXPIRING) 0L else it.expiration?.remaining(now)
        }.minOrNull()?.coerceAtLeast(0L)
    }

    suspend fun maintain(): CleanupReport = exclusive {
        var report = CleanupReport()
        for (record in dao.all()) {
            currentCoroutineContext().ensureActive()
            try {
                var shot = record
                if (shot.state == FileState.IMPORTING) {
                    if (!files.original(shot).exists() && !files.staged(shot.id).exists()) {
                        dao.abandonUncommitted(shot.id)
                        report = report.copy(repaired = report.repaired + 1)
                        continue
                    }
                    shot = finishPublication(shot)
                    report = report.copy(repaired = report.repaired + 1)
                }
                val now = time.now()
                if (shot.type == StorageType.TEMPORARY && (shot.state == FileState.EXPIRING || shot.isDue(now))) {
                    val freed = expire(shot, now) ?: continue
                    report = report.copy(expired = report.expired + 1, bytes = report.bytes + freed)
                    continue
                }
                // Fail closed on an impossible combination, even for malformed or migrated data.
                if (shot.state == FileState.EXPIRING) {
                    check(shot.type == StorageType.PERMANENT)
                    shot = shot.copy(state = FileState.READY, expiration = null)
                    dao.update(shot)
                }
                val expiration = shot.expiration
                if (expiration != null && (expiration.boot != now.boot ||
                        abs(expiration.atLocalClock(now) - expiration.utc) > 1_000L)) {
                    shot = shot.copy(expiration = expiration.rebased(now))
                    dao.update(shot)
                }
                val image = files.original(shot)
                if (!image.isFile || image.length() != shot.size) {
                    if (shot.state != FileState.MISSING) {
                        markMissing(shot)
                        report = report.copy(repaired = report.repaired + 1)
                    }
                } else if (shot.state != FileState.READY || needsPreview(shot)) {
                    repairAvailable(shot)
                    report = report.copy(repaired = report.repaired + 1)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // One failed unlink or damaged image should not block other deadlines.
                report = report.copy(failed = report.failed + 1)
            }
        }
        val live = dao.all()
        val ids = live.mapTo(hashSetOf()) { it.id }
        val importing = live.filter { it.state == FileState.IMPORTING }.mapTo(hashSetOf()) { it.id }
        report = report.copy(repaired = report.repaired + files.pruneAuxiliary(ids, importing))
        // A full-size file without a row has no reliable retention metadata.
        // Recover validated images as permanent rather than guessing a deletion deadline.
        for ((id, file) in files.unindexedImages(ids)) {
            currentCoroutineContext().ensureActive()
            try {
                val copy = file.inputStream().use(::digest)
                if (dao.byDigest(copy.digest) != null) continue
                val info = codec.inspect(file, files.stagedThumb(id))
                val recovered = newShot(
                    id, "Recovered screenshot", Origin.RECOVERED, null, info, copy,
                    time.now(), StorageType.PERMANENT, 0
                )
                if (file.name != recovered.fileName) throw IOException("Unexpected file type")
                dao.insert(recovered)
                finishPublication(recovered)
                report = report.copy(repaired = report.repaired + 1)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                report = report.copy(failed = report.failed + 1)
            }
        }
        report
    }

    /** A committed EXPIRING claim is the point of no return and is replayable after a crash. */
    private suspend fun expire(shot: Screenshot, now: Moment): Long? {
        if (shot.type != StorageType.TEMPORARY) return null
        if (shot.state != FileState.EXPIRING) {
            val end = shot.expiration ?: return null
            if (!shot.isDue(now) || dao.claimExpired(shot.id, end.utc, end.elapsed, end.boot) != 1) return null
        }
        val claimed = dao.get(shot.id) ?: return null
        if (claimed.type != StorageType.TEMPORARY || claimed.state != FileState.EXPIRING) return null
        val size = files.original(claimed).length() + files.thumbnail(claimed).length()
        files.removePair(claimed)
        dao.recordExpiry(claimed.id, size, now.utc)
        return size
    }
}
