package app.podstash.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import app.podstash.core.model.AutoQueueMode
import app.podstash.core.model.DownloadState
import app.podstash.core.model.EpisodeGroup
import app.podstash.core.model.EpisodeSort
import app.podstash.core.model.PlayState
import app.podstash.core.model.PodcastKind
import app.podstash.core.model.SkipSegmentKind
import app.podstash.core.model.SkipSegmentSource
import app.podstash.core.model.TrimSilence

/*
 * Room schema (ARCHITECTURE.md §5). Every mutable row carries `updatedAt` (epoch ms) so a future
 * phone ↔ watch ↔ server sync can merge state. Times are epoch milliseconds (UTC).
 */

@Entity(tableName = "podcast", indices = [Index(value = ["feedUrl"], unique = true)])
data class PodcastEntity(
    @PrimaryKey val id: String,
    val feedUrl: String,
    val title: String,
    val author: String = "",
    val artworkUrl: String? = null,
    val description: String = "",
    val websiteUrl: String? = null,
    val category: String? = null,
    val artHue: Float? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val lastRefreshedAt: Long? = null,
    val autoQueueMode: AutoQueueMode = AutoQueueMode.BOTTOM,
    val introSkipMs: Long = 0,
    val outroSkipMs: Long = 0,
    /** ISO date (yyyy-MM-dd) of the played-through cutoff, or null. */
    val cutoffDate: String? = null,
    val cutoffTitle: String? = null,
    // per-podcast overrides (null = global default)
    val speed: Float? = null,
    val trimSilence: TrimSilence? = null,
    val volumeBoost: Boolean? = null,
    val skipBackSec: Int? = null,
    val skipForwardSec: Int? = null,
    val autoDownload: Boolean? = null,
    val sortIndex: Int = 0,
    /** Why the last refresh failed, or null when it worked (schema v2). */
    val lastRefreshError: String? = null,
    val subscribedAt: Long,
    val updatedAt: Long,
    // schema v3: audiobooks are podcasts of kind AUDIOBOOK (feedUrl is a placeholder, chapters are local files)
    @ColumnInfo(defaultValue = "PODCAST") val kind: PodcastKind = PodcastKind.PODCAST,
    @ColumnInfo(defaultValue = "") val narrator: String = "",
    val series: String? = null,
    val seriesNumber: Double? = null,
    val year: Int? = null,
    // schema v4: podcast page ⋮ → Sort / Group episodes
    @ColumnInfo(defaultValue = "NEWEST") val episodeSort: EpisodeSort = EpisodeSort.NEWEST,
    @ColumnInfo(defaultValue = "NONE") val episodeGroup: EpisodeGroup = EpisodeGroup.NONE,
)

@Entity(
    tableName = "episode",
    foreignKeys = [
        ForeignKey(
            entity = PodcastEntity::class,
            parentColumns = ["id"],
            childColumns = ["podcastId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("podcastId"), Index("publishedAt"), Index("playState"), Index("downloadState")],
)
data class EpisodeEntity(
    @PrimaryKey val id: String,
    val podcastId: String,
    val guid: String,
    val title: String,
    val publishedAt: Long,
    val durationMs: Long = 0,
    val audioUrl: String,
    val mimeType: String? = null,
    val sizeBytes: Long = 0,
    val description: String = "",
    val chaptersUrl: String? = null,
    val playState: PlayState = PlayState.NEW,
    val positionMs: Long = 0,
    val downloadState: DownloadState = DownloadState.NONE,
    val localPath: String? = null,
    val downloadedBytes: Long = 0,
    val playedAt: Long? = null,
    /** When this episode first appeared in a refresh (used to tell new releases from back catalogue). */
    val firstSeenAt: Long,
    val updatedAt: Long,
    /** Audiobook chapters: 1-based position in the book (schema v3). */
    val chapterNumber: Int? = null,
)

@Entity(
    tableName = "queue_entry",
    foreignKeys = [
        ForeignKey(
            entity = EpisodeEntity::class,
            parentColumns = ["id"],
            childColumns = ["episodeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("position")],
)
data class QueueEntryEntity(
    @PrimaryKey val episodeId: String,
    val position: Int,
    val updatedAt: Long,
)

/** Table exists in v1, filled in v2 by the home-lab ad detector (ARCHITECTURE.md §8). */
@Entity(
    tableName = "skip_segment",
    foreignKeys = [
        ForeignKey(
            entity = EpisodeEntity::class,
            parentColumns = ["id"],
            childColumns = ["episodeId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("episodeId")],
)
data class SkipSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val episodeId: String,
    val startMs: Long,
    val endMs: Long,
    val kind: SkipSegmentKind,
    val source: SkipSegmentSource,
    val updatedAt: Long,
)

/** Raw listening log. No foreign keys on purpose: it must outlive unfollowed podcasts (ARCHITECTURE.md §4.8). */
@Entity(tableName = "listening_session", indices = [Index("startedAt"), Index("podcastId")])
data class ListeningSessionEntity(
    @PrimaryKey val id: String,
    val episodeId: String,
    val podcastId: String,
    val podcastTitle: String,
    val episodeTitle: String,
    val startedAt: Long,
    val endedAt: Long,
    val listenedMs: Long,
    val contentMs: Long,
    val savedBySpeedMs: Long,
    val savedBySilenceMs: Long,
    val skippedMs: Long,
    val autoSkippedMs: Long,
    val updatedAt: Long,
    /** Listening to an audiobook chapter (schema v3). */
    @ColumnInfo(defaultValue = "0") val audiobook: Boolean = false,
)

/** Cached per-day rollup of listening sessions (local date, yyyy-MM-dd). */
@Entity(tableName = "listening_day")
data class ListeningDayEntity(
    @PrimaryKey val date: String,
    val listenedMs: Long,
    val contentMs: Long,
    val savedBySpeedMs: Long,
    val savedBySilenceMs: Long,
    val skippedMs: Long,
    val autoSkippedMs: Long,
    val sessionCount: Int,
    val updatedAt: Long,
    /** Part of [listenedMs] spent on audiobooks (schema v3). */
    @ColumnInfo(defaultValue = "0") val audiobookListenedMs: Long = 0,
)

/** Episode row joined with what list screens need from its podcast. */
data class EpisodeWithPodcast(
    @androidx.room.Embedded val episode: EpisodeEntity,
    @ColumnInfo(name = "podcastTitle") val podcastTitle: String,
    @ColumnInfo(name = "podcastArtworkUrl") val podcastArtworkUrl: String?,
    @ColumnInfo(name = "podcastArtHue") val podcastArtHue: Float?,
)

/** Library tile: podcast + unplayed count + latest episode date (+ book progress for audiobooks). */
data class PodcastWithCounts(
    @androidx.room.Embedded val podcast: PodcastEntity,
    @ColumnInfo(name = "unplayedCount") val unplayedCount: Int,
    @ColumnInfo(name = "latestEpisodeAt") val latestEpisodeAt: Long?,
    @ColumnInfo(name = "episodeCount") val episodeCount: Int = 0,
    @ColumnInfo(name = "totalMs") val totalMs: Long = 0,
    @ColumnInfo(name = "listenedMs") val listenedMs: Long = 0,
)

/** Lifetime totals imported from another app (schema v2). One row per source; importing again replaces it. */
@Entity(tableName = "imported_stats")
data class ImportedStatsEntity(
    @PrimaryKey val source: String,
    val asOf: String,
    val listenedMs: Long,
    val skippedMs: Long,
    val savedBySpeedMs: Long,
    val savedBySilenceMs: Long,
    val autoSkippedMs: Long,
    val updatedAt: Long,
)
