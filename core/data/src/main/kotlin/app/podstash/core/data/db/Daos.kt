package app.podstash.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.podstash.core.model.DownloadState
import app.podstash.core.model.PlayState
import kotlinx.coroutines.flow.Flow

@Dao
interface PodcastDao {
    @Query(
        """
        SELECT p.*,
          (SELECT COUNT(*) FROM episode e WHERE e.podcastId = p.id AND e.playState != 'PLAYED') AS unplayedCount,
          (SELECT MAX(e.publishedAt) FROM episode e WHERE e.podcastId = p.id) AS latestEpisodeAt,
          CASE WHEN p.kind = 'AUDIOBOOK' THEN (SELECT COUNT(*) FROM episode e WHERE e.podcastId = p.id) ELSE 0 END AS episodeCount,
          CASE WHEN p.kind = 'AUDIOBOOK' THEN (SELECT COALESCE(SUM(e.durationMs), 0) FROM episode e WHERE e.podcastId = p.id)
            ELSE 0 END AS totalMs,
          CASE WHEN p.kind = 'AUDIOBOOK' THEN (
            SELECT COALESCE(SUM(CASE WHEN e.playState = 'PLAYED' THEN e.durationMs
              WHEN e.positionMs < e.durationMs THEN e.positionMs ELSE e.durationMs END), 0)
            FROM episode e WHERE e.podcastId = p.id) ELSE 0 END AS listenedMs
        FROM podcast p ORDER BY p.sortIndex, p.title COLLATE NOCASE
        """,
    )
    fun observeLibrary(): Flow<List<PodcastWithCounts>>

    @Query("SELECT * FROM podcast ORDER BY sortIndex, title COLLATE NOCASE")
    suspend fun all(): List<PodcastEntity>

    /** Feed podcasts only (refresh, OPML export): audiobooks have no feed. */
    @Query("SELECT * FROM podcast WHERE kind = 'PODCAST' ORDER BY sortIndex, title COLLATE NOCASE")
    suspend fun feeds(): List<PodcastEntity>

    @Query("SELECT * FROM podcast WHERE kind = 'AUDIOBOOK' ORDER BY sortIndex, title COLLATE NOCASE")
    suspend fun audiobooks(): List<PodcastEntity>

    @Query("SELECT * FROM podcast WHERE id = :id")
    fun observe(id: String): Flow<PodcastEntity?>

    @Query("SELECT * FROM podcast WHERE id = :id")
    suspend fun get(id: String): PodcastEntity?

    @Query("SELECT * FROM podcast WHERE feedUrl = :feedUrl")
    suspend fun byFeedUrl(feedUrl: String): PodcastEntity?

    @Upsert
    suspend fun upsert(podcast: PodcastEntity)

    @Query("SELECT COALESCE(MAX(sortIndex), -1) + 1 FROM podcast")
    suspend fun nextSortIndex(): Int

    @Query("UPDATE podcast SET sortIndex = :index, updatedAt = :now WHERE id = :id")
    suspend fun setSortIndex(
        id: String,
        index: Int,
        now: Long,
    )

    @Query("DELETE FROM podcast WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM episode WHERE podcastId = :podcastId ORDER BY publishedAt DESC")
    fun observeForPodcast(podcastId: String): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episode WHERE podcastId = :podcastId ORDER BY publishedAt DESC")
    suspend fun forPodcast(podcastId: String): List<EpisodeEntity>

    @Query("SELECT * FROM episode WHERE id = :id")
    suspend fun get(id: String): EpisodeEntity?

    @Query("SELECT * FROM episode WHERE id = :id")
    fun observe(id: String): Flow<EpisodeEntity?>

    @Query("SELECT * FROM episode WHERE id IN (:ids)")
    suspend fun getAll(ids: List<String>): List<EpisodeEntity>

    @Query("SELECT id FROM episode WHERE podcastId = :podcastId")
    suspend fun idsForPodcast(podcastId: String): List<String>

    @Query("SELECT * FROM episode WHERE downloadState = :state")
    suspend fun withDownloadState(state: DownloadState): List<EpisodeEntity>

    @Query("SELECT * FROM episode WHERE downloadState = 'DOWNLOADED'")
    fun observeDownloaded(): Flow<List<EpisodeEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(episodes: List<EpisodeEntity>): List<Long>

    @Upsert
    suspend fun upsert(episode: EpisodeEntity)

    @Upsert
    suspend fun upsertAll(episodes: List<EpisodeEntity>)

    /** Refresh metadata from the feed without touching play/download state. */
    @Query(
        """
        UPDATE episode SET title = :title, durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
          audioUrl = :audioUrl, mimeType = :mimeType, sizeBytes = :sizeBytes, description = :description,
          chaptersUrl = :chaptersUrl, publishedAt = :publishedAt, updatedAt = :now
        WHERE id = :id AND (title != :title OR audioUrl != :audioUrl OR description != :description OR publishedAt != :publishedAt)
        """,
    )
    suspend fun updateMetadata(
        id: String,
        title: String,
        durationMs: Long,
        audioUrl: String,
        mimeType: String?,
        sizeBytes: Long,
        description: String,
        chaptersUrl: String?,
        publishedAt: Long,
        now: Long,
    )

    @Query("UPDATE episode SET positionMs = :positionMs, updatedAt = :now WHERE id = :id")
    suspend fun setPosition(
        id: String,
        positionMs: Long,
        now: Long,
    )

    @Query("UPDATE episode SET durationMs = :durationMs, updatedAt = :now WHERE id = :id AND durationMs != :durationMs")
    suspend fun setDuration(
        id: String,
        durationMs: Long,
        now: Long,
    )

    @Query("UPDATE episode SET playState = :state, updatedAt = :now WHERE id = :id")
    suspend fun setPlayState(
        id: String,
        state: PlayState,
        now: Long,
    )

    @Query("UPDATE episode SET downloadState = :state, localPath = :localPath, downloadedBytes = :bytes, updatedAt = :now WHERE id = :id")
    suspend fun setDownload(
        id: String,
        state: DownloadState,
        localPath: String?,
        bytes: Long,
        now: Long,
    )

    @Query("SELECT COALESCE(SUM(downloadedBytes), 0) FROM episode WHERE downloadState = 'DOWNLOADED'")
    fun observeDownloadedBytes(): Flow<Long>

    /** Storage used by audiobook chapters (copied files). */
    @Query("SELECT COALESCE(SUM(downloadedBytes), 0) FROM episode WHERE downloadState = 'LOCAL'")
    fun observeLocalBytes(): Flow<Long>

    @Query(
        """
        SELECT e.*, p.title AS podcastTitle, p.artworkUrl AS podcastArtworkUrl, p.artHue AS podcastArtHue
        FROM episode e JOIN podcast p ON p.id = e.podcastId WHERE e.downloadState = 'DOWNLOADED' ORDER BY e.publishedAt DESC
        """,
    )
    fun observeDownloadedWithPodcast(): Flow<List<EpisodeWithPodcast>>

    @Query(
        """
        SELECT e.*, p.title AS podcastTitle, p.artworkUrl AS podcastArtworkUrl, p.artHue AS podcastArtHue
        FROM episode e JOIN podcast p ON p.id = e.podcastId WHERE e.id = :id
        """,
    )
    fun observeWithPodcast(id: String): Flow<EpisodeWithPodcast?>
}

@Dao
interface QueueDao {
    @Query(
        """
        SELECT e.*, p.title AS podcastTitle, p.artworkUrl AS podcastArtworkUrl, p.artHue AS podcastArtHue
        FROM queue_entry q JOIN episode e ON e.id = q.episodeId JOIN podcast p ON p.id = e.podcastId
        ORDER BY q.position
        """,
    )
    fun observe(): Flow<List<EpisodeWithPodcast>>

    @Query("SELECT episodeId FROM queue_entry ORDER BY position")
    suspend fun ids(): List<String>

    @Query("SELECT episodeId FROM queue_entry ORDER BY position")
    fun observeIds(): Flow<List<String>>

    @Query("DELETE FROM queue_entry")
    suspend fun clear()

    @Insert
    suspend fun insertAll(entries: List<QueueEntryEntity>)

    @Query("DELETE FROM queue_entry WHERE episodeId IN (:ids)")
    suspend fun remove(ids: List<String>)

    /** Replaces the whole order in one transaction (queues are small: ≤ a few hundred rows). */
    @Transaction
    suspend fun replace(
        order: List<String>,
        now: Long,
    ) {
        clear()
        insertAll(order.distinct().mapIndexed { i, id -> QueueEntryEntity(id, i, now) })
    }
}

@Dao
interface SkipSegmentDao {
    @Query("SELECT * FROM skip_segment WHERE episodeId = :episodeId ORDER BY startMs")
    suspend fun forEpisode(episodeId: String): List<SkipSegmentEntity>

    @Insert
    suspend fun insertAll(segments: List<SkipSegmentEntity>)
}

@Dao
interface StatsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ListeningSessionEntity)

    @Query("SELECT * FROM listening_session WHERE startedAt >= :fromMs AND startedAt < :toMs ORDER BY startedAt")
    suspend fun sessionsBetween(
        fromMs: Long,
        toMs: Long,
    ): List<ListeningSessionEntity>

    @Query("SELECT * FROM listening_day WHERE date = :date")
    suspend fun day(date: String): ListeningDayEntity?

    @Upsert
    suspend fun upsertDay(day: ListeningDayEntity)

    @Query("SELECT * FROM listening_day ORDER BY date")
    fun observeDays(): Flow<List<ListeningDayEntity>>

    @Query("SELECT COUNT(DISTINCT podcastId) FROM listening_session WHERE audiobook = 0")
    suspend fun podcastsListenedTo(): Int

    @Query("SELECT COALESCE(SUM(savedBySilenceMs), 0) FROM listening_session")
    fun observeSavedBySilence(): Flow<Long>

    @Upsert
    suspend fun upsertImported(stats: ImportedStatsEntity)

    @Query("SELECT * FROM imported_stats ORDER BY asOf")
    fun observeImported(): Flow<List<ImportedStatsEntity>>

    @Query("SELECT * FROM imported_stats ORDER BY asOf")
    suspend fun imported(): List<ImportedStatsEntity>

    @Query("DELETE FROM imported_stats")
    suspend fun clearImported()

    @Query(
        """
        SELECT COALESCE(SUM(listenedMs), 0) AS listenedMs, COALESCE(SUM(skippedMs), 0) AS skippedMs,
          COALESCE(SUM(savedBySpeedMs), 0) AS savedBySpeedMs, COALESCE(SUM(savedBySilenceMs), 0) AS savedBySilenceMs,
          COALESCE(SUM(autoSkippedMs), 0) AS autoSkippedMs
        FROM listening_session
        """,
    )
    suspend fun sessionTotals(): SessionTotals
}

data class SessionTotals(
    val listenedMs: Long,
    val skippedMs: Long,
    val savedBySpeedMs: Long,
    val savedBySilenceMs: Long,
    val autoSkippedMs: Long,
)
