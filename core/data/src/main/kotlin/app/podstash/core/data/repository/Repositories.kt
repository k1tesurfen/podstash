package app.podstash.core.data.repository

import androidx.room.withTransaction
import app.podstash.core.data.db.PodstashDatabase
import app.podstash.core.data.db.toEntity
import app.podstash.core.data.db.toModel
import app.podstash.core.data.db.withSettingsFrom
import app.podstash.core.data.sync.DownloadScheduler
import app.podstash.core.model.DownloadState
import app.podstash.core.model.Episode
import app.podstash.core.model.EpisodeItem
import app.podstash.core.model.ImportedStats
import app.podstash.core.model.LibraryItem
import app.podstash.core.model.Lifecycle
import app.podstash.core.model.ListeningDay
import app.podstash.core.model.ListeningSession
import app.podstash.core.model.Podcast
import app.podstash.core.model.SkipSegment
import app.podstash.core.model.UnfollowPlan
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PodcastRepository
    @Inject
    constructor(
        private val db: PodstashDatabase,
        private val files: EpisodeFiles,
        private val books: AudiobookFiles,
        private val clock: Clock,
    ) {
        private val dao get() = db.podcastDao()

        fun observeLibrary(): Flow<List<LibraryItem>> = dao.observeLibrary().map { rows -> rows.map { it.toModel() } }

        fun observe(id: String): Flow<Podcast?> = dao.observe(id).map { it?.toModel() }

        suspend fun get(id: String): Podcast? = dao.get(id)?.toModel()

        suspend fun all(): List<Podcast> = dao.all().map { it.toModel() }

        /** Saves the user-editable settings of [podcast] (overrides, auto-queue, intro/outro, cutoff). */
        suspend fun saveSettings(podcast: Podcast) {
            val row = dao.get(podcast.id) ?: return
            dao.upsert(row.withSettingsFrom(podcast, clock.millis()))
        }

        suspend fun update(
            id: String,
            transform: (Podcast) -> Podcast,
        ) {
            val row = dao.get(id) ?: return
            dao.upsert(row.withSettingsFrom(transform(row.toModel()), clock.millis()))
        }

        suspend fun audiobooks(): List<Podcast> = dao.audiobooks().map { it.toModel() }

        /** Library "drag & drop" order. */
        suspend fun reorder(idsInOrder: List<String>) =
            db.withTransaction {
                val now = clock.millis()
                idsInOrder.forEachIndexed { i, id -> dao.setSortIndex(id, i, now) }
            }

        /**
         * Unfollow (ARCHITECTURE.md §4.8): deletes downloads, removes episodes from Up Next, forgets the feed.
         * Listening sessions are kept (no foreign key). Returns the plan so the caller can stop playback if needed.
         * For an audiobook this is "Remove audiobook": its copied files are deleted.
         */
        suspend fun unfollow(
            id: String,
            nowPlayingEpisodeId: String?,
        ): UnfollowPlan {
            val episodes = db.episodeDao().forPodcast(id).map { it.toModel() }
            val plan = UnfollowPlan.of(id, episodes, db.queueDao().ids(), nowPlayingEpisodeId)
            db.withTransaction {
                if (plan.episodesToDequeue.isNotEmpty()) db.queueDao().remove(plan.episodesToDequeue)
                dao.delete(id) // cascades to episodes, queue entries and skip segments
            }
            plan.filesToDelete.forEach(files::delete)
            books.deleteBook(id)
            return plan
        }
    }

@Singleton
class EpisodeRepository
    @Inject
    constructor(
        private val db: PodstashDatabase,
        private val files: EpisodeFiles,
        private val clock: Clock,
        private val downloads: DownloadScheduler,
    ) {
        private val dao get() = db.episodeDao()

        fun observeForPodcast(podcastId: String): Flow<List<Episode>> = dao.observeForPodcast(podcastId).map { r -> r.map { it.toModel() } }

        fun observeItem(id: String): Flow<EpisodeItem?> = dao.observeWithPodcast(id).map { it?.toModel() }

        suspend fun get(id: String): Episode? = dao.get(id)?.toModel()

        suspend fun forPodcast(podcastId: String): List<Episode> = dao.forPodcast(podcastId).map { it.toModel() }

        suspend fun skipSegments(episodeId: String): List<SkipSegment> = db.skipSegmentDao().forEpisode(episodeId).map { it.toModel() }

        fun observeDownloadedBytes(): Flow<Long> = dao.observeDownloadedBytes()

        fun observeAudiobookBytes(): Flow<Long> = dao.observeLocalBytes()

        fun observeDownloadedCount(): Flow<Int> = dao.observeDownloaded().map { it.size }

        fun observeDownloadedItems(): Flow<List<EpisodeItem>> = dao.observeDownloadedWithPodcast().map { r -> r.map { it.toModel() } }

        suspend fun savePosition(
            id: String,
            positionMs: Long,
        ) = dao.setPosition(id, positionMs.coerceAtLeast(0), clock.millis())

        suspend fun saveDuration(
            id: String,
            durationMs: Long,
        ) {
            if (durationMs > 0) dao.setDuration(id, durationMs, clock.millis())
        }

        suspend fun startPlayback(id: String) {
            val e = dao.get(id) ?: return
            val r = Lifecycle.startPlayback(e.toModel(), clock.instant())
            if (r.episode != e.toModel()) dao.upsert(r.episode.toEntity(e.firstSeenAt, e.downloadedBytes))
        }

        /** Finished or marked played (ARCHITECTURE.md §4.1/§4.4): PLAYED, out of the queue, file deleted. */
        suspend fun markPlayed(ids: Collection<String>) {
            val now = clock.instant()
            val rows = dao.getAll(ids.toList())
            val toDelete = mutableListOf<String>()
            db.withTransaction {
                val dequeue = mutableListOf<String>()
                rows.forEach { row ->
                    val r = Lifecycle.markPlayed(row.toModel(), now)
                    dao.upsert(r.episode.toEntity(row.firstSeenAt))
                    if (r.removeFromQueue) dequeue += row.id
                    if (r.deleteFile) row.localPath?.let(toDelete::add)
                }
                if (dequeue.isNotEmpty()) db.queueDao().remove(dequeue)
            }
            toDelete.forEach(files::delete)
            rows.forEach { files.partFileFor(it.id).delete() }
        }

        suspend fun markUnplayed(ids: Collection<String>) {
            val now = clock.instant()
            db.withTransaction {
                dao.getAll(ids.toList()).forEach { row ->
                    dao.upsert(Lifecycle.markUnplayed(row.toModel(), now).episode.toEntity(row.firstSeenAt, row.downloadedBytes))
                }
            }
        }

        /** "Mark this and all older as played". */
        suspend fun markThisAndOlderPlayed(id: String) {
            val target = dao.get(id)?.toModel() ?: return
            markPlayed(Lifecycle.thisAndOlder(target, forPodcast(target.podcastId)).map { it.id })
        }

        /** Removes the local file but keeps the play state (player menu / multi-select "Remove download"). Not for chapters. */
        suspend fun removeDownload(ids: Collection<String>) {
            val rows = dao.getAll(ids.toList()).filter { it.downloadState != DownloadState.LOCAL }
            val now = clock.millis()
            rows.forEach { row ->
                files.delete(row.localPath)
                files.partFileFor(row.id).delete()
                dao.setDownload(row.id, DownloadState.NONE, null, 0, now)
            }
        }

        /** Queue episodes for download (e.g. when streaming is off and the user taps play). */
        suspend fun requestDownload(ids: Collection<String>) {
            val now = clock.millis()
            dao.getAll(ids.toList()).filter { it.downloadState in setOf(DownloadState.NONE, DownloadState.FAILED) }.forEach {
                dao.setDownload(it.id, DownloadState.QUEUED, null, 0, now)
            }
            downloads.schedule()
        }

        /** Settings → Storage → Delete all downloads: episodes stay unplayed and download again on demand. */
        suspend fun deleteAllDownloads() {
            val rows =
                dao.withDownloadState(DownloadState.DOWNLOADED) +
                    dao.withDownloadState(DownloadState.FAILED)
            removeDownload(rows.map { it.id })
            files.dir.listFiles()?.forEach { it.delete() }
        }
    }

@Singleton
class QueueRepository
    @Inject
    constructor(
        private val db: PodstashDatabase,
        private val clock: Clock,
    ) {
        private val dao get() = db.queueDao()

        fun observe(): Flow<List<EpisodeItem>> = dao.observe().map { r -> r.map { it.toModel() } }

        fun observeIds(): Flow<List<String>> = dao.observeIds()

        suspend fun ids(): List<String> = dao.ids()

        suspend fun setOrder(ids: List<String>) = dao.replace(ids, clock.millis())

        suspend fun addToTop(ids: List<String>) =
            db.withTransaction {
                val add = withoutChapters(ids)
                val current = dao.ids()
                dao.replace(add + current.filterNot { it in add }, clock.millis())
            }

        suspend fun addToBottom(ids: List<String>) =
            db.withTransaction {
                val add = withoutChapters(ids)
                val current = dao.ids()
                dao.replace(current + add.filterNot { it in current }, clock.millis())
            }

        /** Audiobook chapters are never added to Up Next: a book plays its chapters in order by itself. */
        private suspend fun withoutChapters(ids: List<String>): List<String> {
            val chapters = db.episodeDao().getAll(ids).filter { it.chapterNumber != null }.map { it.id }.toSet()
            return ids.filterNot { it in chapters }
        }

        suspend fun remove(ids: List<String>) = dao.remove(ids)

        suspend fun move(
            from: Int,
            to: Int,
        ) = db.withTransaction {
            val list = dao.ids().toMutableList()
            if (from !in list.indices || to !in list.indices) return@withTransaction
            list.add(to, list.removeAt(from))
            dao.replace(list, clock.millis())
        }

        suspend fun clear() = dao.clear()

        /** Takes the first queued episode off the queue and returns it (auto-advance). */
        suspend fun pollNext(): String? =
            db.withTransaction {
                val first = dao.ids().firstOrNull()
                if (first != null) dao.remove(listOf(first))
                first
            }
    }

/**
 * Listening statistics (ARCHITECTURE.md §4.9). Every session is stored raw and folded into the per-day rollup
 * in the same transaction, so the stats screen never has to scan the whole log.
 */
@Singleton
class StatsRepository
    @Inject
    constructor(
        private val db: PodstashDatabase,
        private val clock: Clock,
    ) {
        private val dao get() = db.statsDao()

        suspend fun record(
            session: ListeningSession,
            zone: ZoneId = clock.zone,
        ) = db.withTransaction {
            val now = clock.millis()
            dao.insertSession(session.toEntity(now))
            val date = session.startedAt.atZone(zone).toLocalDate()
            val day = dao.day(date.toString())?.toModel() ?: ListeningDay(date)
            dao.upsertDay((day + session).toEntity(now))
        }

        fun observeDays(): Flow<List<ListeningDay>> = dao.observeDays().map { r -> r.map { it.toModel() } }

        fun observeSavedBySilenceMs(): Flow<Long> = dao.observeSavedBySilence()

        fun observeImported(): Flow<List<ImportedStats>> = dao.observeImported().map { r -> r.map { it.toModel() } }

        /** Stores (or replaces, per source) lifetime totals brought over from another app. */
        suspend fun importBaseline(stats: ImportedStats) = dao.upsertImported(stats.toEntity(clock.millis()))
    }
