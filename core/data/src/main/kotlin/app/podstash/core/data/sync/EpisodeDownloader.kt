package app.podstash.core.data.sync

import app.podstash.core.data.db.EpisodeEntity
import app.podstash.core.data.db.PodstashDatabase
import app.podstash.core.data.repository.EpisodeFiles
import app.podstash.core.model.DownloadState
import app.podstash.core.model.PlayState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

sealed interface DownloadOutcome {
    data object Done : DownloadOutcome

    /** Network trouble or stopped by the system: keep the partial file, try again later. */
    data class Retry(
        val reason: String,
    ) : DownloadOutcome

    /** The server says no (4xx) or there is not enough space: give up on this episode. */
    data class Failed(
        val reason: String,
    ) : DownloadOutcome

    /** Played or removed while waiting: nothing to do. */
    data object Skipped : DownloadOutcome
}

/**
 * Downloads one episode to app storage, resuming a partial `.part` file with an HTTP Range request.
 * The worker calls this in a loop; being stopped mid-way is normal (WorkManager time limits) and resumes later.
 */
@Singleton
class EpisodeDownloader
    @Inject
    constructor(
        private val db: PodstashDatabase,
        private val http: OkHttpClient,
        private val files: EpisodeFiles,
        private val clock: Clock,
    ) {
        /** Next episode waiting for download: Up Next order first, then newest. */
        suspend fun next(): String? {
            val queued =
                db.episodeDao().withDownloadState(DownloadState.QUEUED) + db.episodeDao().withDownloadState(DownloadState.DOWNLOADING)
            if (queued.isEmpty()) return null
            val order = db.queueDao().ids().withIndex().associate { it.value to it.index }
            return queued.sortedWith(
                compareBy<app.podstash.core.data.db.EpisodeEntity> {
                    order[it.id] ?: Int.MAX_VALUE
                }.thenByDescending { it.publishedAt },
            ).first().id
        }

        suspend fun download(
            episodeId: String,
            requireFreeBytes: Long?,
            onProgress: (title: String, done: Long, total: Long) -> Unit,
        ): DownloadOutcome =
            withContext(Dispatchers.IO) {
                val e = db.episodeDao().get(episodeId)
                when {
                    e == null || !e.wantsDownload() -> {
                        DownloadOutcome.Skipped
                    }

                    requireFreeBytes != null && files.freeBytes() < requireFreeBytes + e.sizeBytes -> {
                        DownloadOutcome.Retry("Not enough free storage")
                    }

                    else -> {
                        try {
                            transfer(e, onProgress)
                        } catch (ex: IOException) {
                            retry(e.id, ex.message ?: "Network error")
                        } catch (ex: IllegalArgumentException) {
                            fail(e.id, ex.message ?: "Bad URL")
                        }
                    }
                }
            }

        private fun EpisodeEntity.wantsDownload() = playState != PlayState.PLAYED && downloadState in WANTED

        private suspend fun transfer(
            e: EpisodeEntity,
            onProgress: (title: String, done: Long, total: Long) -> Unit,
        ): DownloadOutcome {
            val part = files.partFileFor(e.id)
            val already = if (part.exists()) part.length() else 0L
            db.episodeDao().setDownload(e.id, DownloadState.DOWNLOADING, null, already, clock.millis())
            val request = Request.Builder().url(e.audioUrl).apply { if (already > 0) header("Range", "bytes=$already-") }.build()
            http.newCall(request).execute().use { response ->
                if (response.code in 400..499 && response.code != 408 && response.code != 429) {
                    part.delete()
                    return fail(e.id, "HTTP ${response.code}")
                }
                if (!response.isSuccessful) return retry(e.id, "HTTP ${response.code}")
                val append = response.code == 206 && already > 0
                val start = if (append) already else 0L
                val total = start + response.body.contentLength().coerceAtLeast(0)
                val written = copy(response.body.byteStream(), part, append, start) { done -> onProgress(e.title, done, total) }
                return finish(e, part, written, onProgress)
            }
        }

        private suspend fun copy(
            input: InputStream,
            part: File,
            append: Boolean,
            start: Long,
            onProgress: (Long) -> Unit,
        ): Long {
            var written = start
            var lastReport = start
            val buf = ByteArray(64 * 1024)
            FileOutputStream(part, append).use { out ->
                input.use {
                    var n = it.read(buf)
                    while (n >= 0) {
                        currentCoroutineContext().ensureActive()
                        out.write(buf, 0, n)
                        written += n
                        if (written - lastReport > PROGRESS_STEP_BYTES) lastReport = written.also(onProgress)
                        n = it.read(buf)
                    }
                }
            }
            return written
        }

        /** Moves the finished file into place, unless the episode was played or removed meanwhile. */
        private suspend fun finish(
            e: EpisodeEntity,
            part: File,
            written: Long,
            onProgress: (title: String, done: Long, total: Long) -> Unit,
        ): DownloadOutcome {
            val current = db.episodeDao().get(e.id)
            if (current == null || current.playState == PlayState.PLAYED || current.downloadState != DownloadState.DOWNLOADING) {
                part.delete()
                return DownloadOutcome.Skipped
            }
            val target = files.fileFor(e.id, extensionFor(e.mimeType, e.audioUrl))
            if (!part.renameTo(target)) throw IOException("Could not move download into place")
            db.episodeDao().setDownload(e.id, DownloadState.DOWNLOADED, target.path, target.length(), clock.millis())
            onProgress(e.title, written, written)
            return DownloadOutcome.Done
        }

        private suspend fun fail(
            id: String,
            reason: String,
        ): DownloadOutcome {
            db.episodeDao().setDownload(id, DownloadState.FAILED, null, 0, clock.millis())
            return DownloadOutcome.Failed(reason)
        }

        private suspend fun retry(
            id: String,
            reason: String,
        ): DownloadOutcome {
            val part: File = files.partFileFor(id)
            db.episodeDao().setDownload(id, DownloadState.QUEUED, null, if (part.exists()) part.length() else 0, clock.millis())
            return DownloadOutcome.Retry(reason)
        }

        /** Deletes files in the episodes folder that no DOWNLOADED/DOWNLOADING row refers to. */
        suspend fun cleanupOrphans() =
            withContext(Dispatchers.IO) {
                val keep =
                    (
                        db.episodeDao().withDownloadState(DownloadState.DOWNLOADED).mapNotNull {
                            it.localPath
                        }
                    ).map { File(it).name }.toSet() +
                        (
                            db.episodeDao().withDownloadState(
                                DownloadState.QUEUED,
                            ) + db.episodeDao().withDownloadState(DownloadState.DOWNLOADING)
                        ).map {
                            "${it.id}.part"
                        }
                files.dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
            }

        companion object {
            private val WANTED = setOf(DownloadState.QUEUED, DownloadState.DOWNLOADING)
            private const val PROGRESS_STEP_BYTES = 256 * 1024

            fun extensionFor(
                mime: String?,
                url: String,
            ): String {
                val fromUrl = url.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "").lowercase()
                if (fromUrl in setOf("mp3", "m4a", "aac", "ogg", "opus", "mp4", "wav", "flac")) return fromUrl
                return when (mime?.lowercase()) {
                    "audio/mp4", "audio/x-m4a", "audio/m4a" -> "m4a"
                    "audio/aac" -> "aac"
                    "audio/ogg" -> "ogg"
                    "audio/opus" -> "opus"
                    "video/mp4" -> "mp4"
                    else -> "mp3"
                }
            }
        }
    }
