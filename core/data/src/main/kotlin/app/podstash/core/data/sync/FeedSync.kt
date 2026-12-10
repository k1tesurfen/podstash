package app.podstash.core.data.sync

import androidx.room.withTransaction
import app.podstash.core.data.db.EpisodeEntity
import app.podstash.core.data.db.ImportedStatsEntity
import app.podstash.core.data.db.PodcastEntity
import app.podstash.core.data.db.PodstashDatabase
import app.podstash.core.data.db.toModel
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.feed.FeedClient
import app.podstash.core.feed.FetchResult
import app.podstash.core.feed.Opml
import app.podstash.core.feed.OpmlEntry
import app.podstash.core.feed.OpmlStats
import app.podstash.core.feed.ParsedEpisode
import app.podstash.core.feed.ParsedFeed
import app.podstash.core.model.AutoQueue
import app.podstash.core.model.DownloadState
import app.podstash.core.model.EpisodeGroup
import app.podstash.core.model.EpisodeSort
import app.podstash.core.model.ImportCutoff
import app.podstash.core.model.PlayState
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.model.StableIds
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SubscribeResult {
    data class Subscribed(
        val podcastId: String,
        val episodes: Int,
        val markedPlayed: Int,
    ) : SubscribeResult

    data class AlreadySubscribed(
        val podcastId: String,
    ) : SubscribeResult

    data class Failed(
        val reason: String,
    ) : SubscribeResult
}

data class RefreshResult(
    val podcastId: String,
    val notModified: Boolean = false,
    val newEpisodes: Int = 0,
    val queued: Int = 0,
    val downloadsRequested: Int = 0,
    val error: String? = null,
)

data class ImportSummary(
    val subscribed: Int,
    val alreadySubscribed: Int,
    val failed: List<Pair<String, String>>,
)

/** Something that downloads episodes later (WorkManager in the app; a fake in tests). */
interface DownloadScheduler {
    suspend fun schedule()
}

/**
 * Subscribing, refreshing and OPML import/export (ARCHITECTURE.md §4.1, §4.2, §4.6, §4.7).
 *
 * - A new subscription's back catalogue stays NEW (or PLAYED up to the import cutoff) and is never auto-queued
 *   or auto-downloaded. Only episodes that appear in later refreshes count as new releases.
 * - New releases are placed in Up Next by [AutoQueue] and marked for download when auto-download applies.
 */
@Singleton
class FeedSync
    @Inject
    constructor(
        private val db: PodstashDatabase,
        private val client: FeedClient,
        private val settings: SettingsRepository,
        private val downloads: DownloadScheduler,
        private val clock: Clock,
    ) {
        suspend fun subscribe(
            feedUrl: String,
            cutoff: ImportCutoff? = null,
            sort: EpisodeSort = EpisodeSort.NEWEST,
            group: EpisodeGroup = EpisodeGroup.NONE,
        ): SubscribeResult {
            val url = feedUrl.trim()
            val id = StableIds.podcastId(url)
            if (db.podcastDao().get(id) != null || db.podcastDao().byFeedUrl(url) != null) return SubscribeResult.AlreadySubscribed(id)
            val fetched =
                when (val r = client.fetch(url)) {
                    is FetchResult.Fetched -> r
                    is FetchResult.Failed -> return SubscribeResult.Failed(r.reason)
                    FetchResult.NotModified -> return SubscribeResult.Failed("Unexpected 304")
                }
            val now = clock.millis()
            val podcast =
                PodcastEntity(
                    id = id,
                    feedUrl = url,
                    title = fetched.feed.title.ifBlank { url },
                    subscribedAt = now,
                    updatedAt = now,
                    sortIndex = db.podcastDao().nextSortIndex(),
                    cutoffDate = (cutoff as? ImportCutoff.ByDate)?.date?.toString(),
                    cutoffTitle = (cutoff as? ImportCutoff.ByTitle)?.title,
                    episodeSort = sort,
                    episodeGroup = group,
                ).withFeed(fetched.feed, fetched.etag, fetched.lastModified, now)
            val rows = fetched.feed.episodes.map { it.toEntity(url, id, now) }.distinctBy { it.id }
            val played = cutoff?.episodesToMarkPlayed(rows.map { it.toModel() }, clock.zone) ?: emptySet()
            db.withTransaction {
                db.podcastDao().upsert(podcast)
                db.episodeDao().insertNew(rows.map { if (it.id in played) it.copy(playState = PlayState.PLAYED, playedAt = now) else it })
            }
            return SubscribeResult.Subscribed(id, rows.size, played.size)
        }

        suspend fun refresh(podcastId: String): RefreshResult {
            val podcast = db.podcastDao().get(podcastId) ?: return RefreshResult(podcastId, error = "Unknown podcast")
            if (podcast.kind == app.podstash.core.model.PodcastKind.AUDIOBOOK) return RefreshResult(podcastId, notModified = true)
            val now = clock.millis()
            val fetched =
                when (val r = client.fetch(podcast.feedUrl, podcast.etag, podcast.lastModified)) {
                    FetchResult.NotModified -> {
                        db.podcastDao().upsert(podcast.copy(lastRefreshedAt = now, lastRefreshError = null))
                        return RefreshResult(podcastId, notModified = true)
                    }

                    is FetchResult.Failed -> {
                        db.podcastDao().upsert(podcast.copy(lastRefreshError = r.reason))
                        return RefreshResult(podcastId, error = r.reason)
                    }

                    is FetchResult.Fetched -> {
                        r
                    }
                }
            val known = db.episodeDao().idsForPodcast(podcastId).toHashSet()
            val parsed = fetched.feed.episodes.map { it.toEntity(podcast.feedUrl, podcastId, now) }.distinctBy { it.id }
            val fresh = parsed.filter { it.id !in known }
            val existing = parsed.filter { it.id in known }

            // Only recent appearances count as releases; a feed that suddenly re-publishes its archive must not flood Up Next.
            val releaseCutoff = (podcast.lastRefreshedAt ?: podcast.subscribedAt) - RELEASE_WINDOW.toMillis()
            val cutoff = podcast.toModel().playedThroughCutoff
            val cutoffPlayed = cutoff?.episodesToMarkPlayed(fresh.map { it.toModel() }, clock.zone) ?: emptySet()
            val releases = fresh.filter { it.id !in cutoffPlayed && it.publishedAt >= releaseCutoff }

            val global = settings.current()
            val effective = SettingsPrecedence.resolve(global.playback, podcast.toModel())
            val wantDownload = effective.autoDownload
            var queued = 0
            db.withTransaction {
                db.podcastDao().upsert(podcast.withFeed(fetched.feed, fetched.etag, fetched.lastModified, now))
                db.episodeDao().insertNew(
                    fresh.map { e ->
                        when {
                            e.id in cutoffPlayed -> e.copy(playState = PlayState.PLAYED, playedAt = now)
                            wantDownload && releases.any { it.id == e.id } -> e.copy(downloadState = DownloadState.QUEUED)
                            else -> e
                        }
                    },
                )
                existing.forEach { e ->
                    db.episodeDao().updateMetadata(
                        e.id,
                        e.title,
                        e.durationMs,
                        e.audioUrl,
                        e.mimeType,
                        e.sizeBytes,
                        e.description,
                        e.chaptersUrl,
                        e.publishedAt,
                        now,
                    )
                }
                if (releases.isNotEmpty()) {
                    val before = db.queueDao().ids()
                    val after =
                        AutoQueue.apply(
                            queue = before,
                            candidates =
                                releases.map {
                                    AutoQueue.Candidate(it.id, podcast.autoQueueMode, it.publishedAt.let(java.time.Instant::ofEpochMilli))
                                },
                            limit = global.queueLimit,
                            limitAction = global.queueLimitAction,
                        )
                    queued = after.size - before.size
                    if (queued > 0) db.queueDao().replace(after, now)
                }
            }
            val downloadsRequested = if (wantDownload) releases.size else 0
            if (downloadsRequested > 0) downloads.schedule()
            return RefreshResult(podcastId, newEpisodes = fresh.size, queued = queued, downloadsRequested = downloadsRequested)
        }

        suspend fun refreshAll(parallelism: Int = 4): List<RefreshResult> =
            coroutineScope {
                val gate = Semaphore(parallelism)
                db.podcastDao().feeds().map { p -> async { gate.withPermit { refresh(p.id) } } }.map { it.await() }
            }

        suspend fun importOpml(
            entries: List<OpmlEntry>,
            parallelism: Int = 4,
            onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
        ): ImportSummary =
            coroutineScope {
                val gate = Semaphore(parallelism)
                var done = 0
                val results =
                    entries.map { e ->
                        async {
                            gate.withPermit {
                                val r =
                                    subscribe(
                                        e.feedUrl,
                                        ImportCutoff.fromOpml(e.playedThrough, e.playedThroughTitle),
                                        enumOrNull<EpisodeSort>(e.episodeSort) ?: EpisodeSort.NEWEST,
                                        enumOrNull<EpisodeGroup>(e.episodeGroup) ?: EpisodeGroup.NONE,
                                    )
                                synchronized(this@FeedSync) { onProgress(++done, entries.size) }
                                e to r
                            }
                        }
                    }.map { it.await() }
                ImportSummary(
                    subscribed = results.count { it.second is SubscribeResult.Subscribed },
                    alreadySubscribed = results.count { it.second is SubscribeResult.AlreadySubscribed },
                    failed = results.mapNotNull { (e, r) -> (r as? SubscribeResult.Failed)?.let { e.title to it.reason } },
                )
            }

        /**
         * OPML with everything needed to move to another install: each podcast marked with its newest played episode
         * (falls back to the stored cutoff) and a `podstash:stats` block with the lifetime totals.
         */
        suspend fun exportOpml(): String {
            val entries =
                db.podcastDao().feeds().map { p ->
                    val newestPlayed =
                        db.episodeDao().forPodcast(p.id).filter {
                            it.playState == PlayState.PLAYED
                        }.maxByOrNull { it.publishedAt }
                    val entry =
                        if (newestPlayed != null) {
                            OpmlEntry(p.title, p.feedUrl, p.websiteUrl, playedThroughTitle = newestPlayed.title)
                        } else {
                            OpmlEntry(p.title, p.feedUrl, p.websiteUrl, playedThrough = p.cutoffDate, playedThroughTitle = p.cutoffTitle)
                        }
                    // only non-default choices, so a plain export stays plain
                    entry.copy(
                        episodeSort = p.episodeSort.takeIf { it != EpisodeSort.NEWEST }?.name,
                        episodeGroup = p.episodeGroup.takeIf { it != EpisodeGroup.NONE }?.name,
                    )
                }
            val t = db.statsDao().sessionTotals()
            val imported = db.statsDao().imported()
            val stats =
                OpmlStats(
                    source = "podstash",
                    asOf = LocalDate.now(clock).toString(),
                    listenedMs = t.listenedMs + imported.sumOf { it.listenedMs },
                    skippingMs = t.skippedMs + imported.sumOf { it.skippedMs },
                    speedMs = t.savedBySpeedMs + imported.sumOf { it.savedBySpeedMs },
                    trimSilenceMs = t.savedBySilenceMs + imported.sumOf { it.savedBySilenceMs },
                    autoSkippingMs = t.autoSkippedMs + imported.sumOf { it.autoSkippedMs },
                )
            return Opml.write(entries, stats = stats.takeIf { it.listenedMs > 0 })
        }

        /**
         * Lifetime totals from an OPML `podstash:stats` block. Stored per source, so importing the same file again
         * replaces instead of doubling. A block exported by podstash itself replaces every earlier baseline: it
         * already contains them.
         */
        suspend fun importStats(stats: OpmlStats) {
            val date = stats.asOf?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: LocalDate.now(clock)
            db.withTransaction {
                if (stats.source == "podstash") db.statsDao().clearImported()
                db.statsDao().upsertImported(
                    ImportedStatsEntity(
                        stats.source,
                        date.toString(),
                        stats.listenedMs,
                        stats.skippingMs,
                        stats.speedMs,
                        stats.trimSilenceMs,
                        stats.autoSkippingMs,
                        clock.millis(),
                    ),
                )
            }
        }

        private fun PodcastEntity.withFeed(
            feed: ParsedFeed,
            etag: String?,
            lastModified: String?,
            now: Long,
        ) = copy(
            title = feed.title.ifBlank { title },
            author = feed.author,
            artworkUrl = feed.artworkUrl ?: artworkUrl,
            artHue = if (feed.artworkUrl != null && feed.artworkUrl != artworkUrl) null else artHue,
            description = feed.description,
            websiteUrl = feed.websiteUrl,
            category = feed.category,
            etag = etag,
            lastModified = lastModified,
            lastRefreshedAt = now,
            lastRefreshError = null,
            updatedAt = now,
        )

        private fun ParsedEpisode.toEntity(
            feedUrl: String,
            podcastId: String,
            now: Long,
        ) = EpisodeEntity(
            id = StableIds.episodeId(feedUrl, guid),
            podcastId = podcastId,
            guid = guid,
            title = title,
            publishedAt = (publishedAt?.toEpochMilli() ?: now),
            durationMs = durationMs,
            audioUrl = audioUrl,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            description = description,
            chaptersUrl = chaptersUrl,
            firstSeenAt = now,
            updatedAt = now,
        )

        companion object {
            val RELEASE_WINDOW: Duration = Duration.ofDays(7)
        }
    }

private inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
    name?.trim()?.uppercase()?.let { n -> enumValues<T>().firstOrNull { it.name == n } }
