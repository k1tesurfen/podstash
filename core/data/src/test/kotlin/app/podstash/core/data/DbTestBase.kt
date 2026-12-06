package app.podstash.core.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.podstash.core.data.db.EpisodeEntity
import app.podstash.core.data.db.PodcastEntity
import app.podstash.core.data.db.PodstashDatabase
import app.podstash.core.data.repository.EpisodeFiles
import app.podstash.core.model.DownloadState
import app.podstash.core.model.PlayState
import org.junit.After
import org.junit.Before
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

abstract class DbTestBase {
    protected lateinit var db: PodstashDatabase
    protected val clock: Clock = Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC)
    protected val now: Long get() = clock.millis()
    protected val files = EpisodeFiles(ApplicationProvider.getApplicationContext())
    protected val books =
        app.podstash.core.data.repository.AudiobookFiles(
            java.io.File(ApplicationProvider.getApplicationContext<android.content.Context>().filesDir, "audiobooks"),
        )

    @Before
    fun openDb() {
        db =
            Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), PodstashDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }

    @After
    fun closeDb() = db.close()

    protected fun podcastRow(
        id: String,
        title: String = "Podcast $id",
        sortIndex: Int = 0,
    ) = PodcastEntity(
        id = id,
        feedUrl = "https://example.com/$id.xml",
        title = title,
        sortIndex = sortIndex,
        subscribedAt = now,
        updatedAt = now,
    )

    protected fun episodeRow(
        id: String,
        podcastId: String = "p1",
        publishedAt: Long = now,
        playState: PlayState = PlayState.NEW,
        localPath: String? = null,
    ) = EpisodeEntity(
        id = id,
        podcastId = podcastId,
        guid = id,
        title = "Episode $id",
        publishedAt = publishedAt,
        durationMs = 3_600_000,
        audioUrl = "https://example.com/$id.mp3",
        playState = playState,
        downloadState = if (localPath != null) DownloadState.DOWNLOADED else DownloadState.NONE,
        localPath = localPath,
        downloadedBytes = if (localPath != null) 1_000 else 0,
        firstSeenAt = now,
        updatedAt = now,
    )
}
