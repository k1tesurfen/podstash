package app.podstash.core.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * The podstash database. Schema JSON is exported to `core/data/schemas/` and checked by migration tests.
 * Bump [version] together with an exported schema and a tested migration; never use destructive migrations.
 */
@Database(
    entities = [
        PodcastEntity::class,
        EpisodeEntity::class,
        QueueEntryEntity::class,
        SkipSegmentEntity::class,
        ListeningSessionEntity::class,
        ListeningDayEntity::class,
        ImportedStatsEntity::class,
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [
        // v2: podcast.lastRefreshError, imported_stats
        AutoMigration(from = 1, to = 2),
        // v3: audiobooks (podcast.kind/narrator/series/seriesNumber/year, episode.chapterNumber,
        // listening_session.audiobook, listening_day.audiobookListenedMs)
        AutoMigration(from = 2, to = 3),
        // v4: podcast.episodeSort/episodeGroup (podcast page ⋮ menu)
        AutoMigration(from = 3, to = 4),
    ],
)
@TypeConverters(Converters::class)
abstract class PodstashDatabase : RoomDatabase() {
    abstract fun podcastDao(): PodcastDao

    abstract fun episodeDao(): EpisodeDao

    abstract fun queueDao(): QueueDao

    abstract fun skipSegmentDao(): SkipSegmentDao

    abstract fun statsDao(): StatsDao

    companion object {
        const val NAME = "podstash.db"

        /** Migrations go here as the schema evolves (v1 → v2, …). */
        val MIGRATIONS = arrayOf<androidx.room.migration.Migration>()
    }
}
