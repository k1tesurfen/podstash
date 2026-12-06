package app.podstash.core.data.db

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
    ],
    version = 1,
    exportSchema = true,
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
