package app.podstash.core.data

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import app.podstash.core.data.db.PodstashDatabase
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Schema/migration safety net (ARCHITECTURE.md §3). For every exported schema version, the database created
 * from that JSON must migrate to the current version and validate. With only v1 today this checks that the
 * exported schema matches the entities; each new version adds a migration and gets covered automatically.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), PodstashDatabase::class.java)

    private val currentVersion = 4

    @Test fun `exported schema exists for the current version`() {
        assertThat(File("schemas/${PodstashDatabase::class.java.name}/$currentVersion.json").exists()).isTrue()
    }

    @Test fun `every version migrates to the current one and validates`() {
        for (from in 1..currentVersion) {
            helper.createDatabase(name, from).close()
            helper.runMigrationsAndValidate(name, currentVersion, true, *PodstashDatabase.MIGRATIONS).close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(name)
        }
    }

    @Test fun `v1 data survives the migration to v2`() {
        helper.createDatabase(name, 1).apply {
            execSQL(
                "INSERT INTO podcast (id, feedUrl, title, author, description, autoQueueMode, introSkipMs, outroSkipMs, sortIndex, " +
                    "subscribedAt, updatedAt) VALUES ('p1', 'https://e.com/f', 'Show', '', '', 'BOTTOM', 0, 0, 0, 1, 1)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(name, currentVersion, true, *PodstashDatabase.MIGRATIONS)
        db.query("SELECT title, lastRefreshError FROM podcast").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("Show")
            assertThat(c.isNull(1)).isTrue()
        }
        db.query("SELECT COUNT(*) FROM imported_stats").use { c ->
            c.moveToFirst()
            assertThat(c.getInt(0)).isEqualTo(0)
        }
        db.close()
    }

    /** The architect's phone has a v2 database with real podcasts, play state, queue and stats: all of it must survive. */
    @Test fun `v2 data survives the migration to v3 and becomes podcasts of kind PODCAST`() {
        helper.createDatabase(name, 2).apply {
            execSQL(
                "INSERT INTO podcast (id, feedUrl, title, author, description, autoQueueMode, introSkipMs, outroSkipMs, sortIndex, " +
                    "subscribedAt, updatedAt, speed, trimSilence, lastRefreshError) VALUES " +
                    "('p1', 'https://e.com/f', 'Show', 'Host', 'd', 'TOP', 15000, 0, 3, 1, 2, 1.3, 'MEDIUM', 'HTTP 404')",
            )
            execSQL(
                "INSERT INTO episode (id, podcastId, guid, title, publishedAt, durationMs, audioUrl, sizeBytes, description, " +
                    "playState, positionMs, downloadState, localPath, downloadedBytes, firstSeenAt, updatedAt) VALUES " +
                    "('e1', 'p1', 'g1', 'Ep 1', 100, 3600000, 'https://e.com/1.mp3', 0, '', 'IN_PROGRESS', 1234, 'DOWNLOADED', " +
                    "'/data/e1.mp3', 99, 100, 100)",
            )
            execSQL("INSERT INTO queue_entry (episodeId, position, updatedAt) VALUES ('e1', 0, 1)")
            execSQL(
                "INSERT INTO listening_session (id, episodeId, podcastId, podcastTitle, episodeTitle, startedAt, endedAt, listenedMs, " +
                    "contentMs, savedBySpeedMs, savedBySilenceMs, skippedMs, autoSkippedMs, updatedAt) VALUES " +
                    "('s1', 'e1', 'p1', 'Show', 'Ep 1', 10, 20, 600000, 700000, 100000, 5000, 1000, 0, 20)",
            )
            execSQL(
                "INSERT INTO listening_day (date, listenedMs, contentMs, savedBySpeedMs, savedBySilenceMs, skippedMs, autoSkippedMs, " +
                    "sessionCount, updatedAt) VALUES ('2026-12-06', 600000, 700000, 100000, 5000, 1000, 0, 1, 20)",
            )
            execSQL(
                "INSERT INTO imported_stats (source, asOf, listenedMs, skippedMs, savedBySpeedMs, savedBySilenceMs, autoSkippedMs, " +
                    "updatedAt) VALUES ('Pocket Casts', '2026-12-06', 25000000000, 1, 2, 3, 4, 5)",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 3, true, *PodstashDatabase.MIGRATIONS)
        val columns = "title, author, kind, narrator, series, seriesNumber, year, speed, trimSilence, lastRefreshError, sortIndex"
        db.query("SELECT $columns FROM podcast")
            .use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("Show")
                assertThat(c.getString(1)).isEqualTo("Host")
                assertThat(c.getString(2)).isEqualTo("PODCAST")
                assertThat(c.getString(3)).isEqualTo("")
                assertThat(c.isNull(4)).isTrue()
                assertThat(c.isNull(5)).isTrue()
                assertThat(c.isNull(6)).isTrue()
                assertThat(c.getFloat(7)).isEqualTo(1.3f)
                assertThat(c.getString(8)).isEqualTo("MEDIUM")
                assertThat(c.getString(9)).isEqualTo("HTTP 404")
                assertThat(c.getInt(10)).isEqualTo(3)
            }
        db.query("SELECT playState, positionMs, downloadState, localPath, chapterNumber FROM episode WHERE id = 'e1'").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("IN_PROGRESS")
            assertThat(c.getLong(1)).isEqualTo(1234)
            assertThat(c.getString(2)).isEqualTo("DOWNLOADED")
            assertThat(c.getString(3)).isEqualTo("/data/e1.mp3")
            assertThat(c.isNull(4)).isTrue()
        }
        db.query("SELECT COUNT(*) FROM queue_entry").use { c ->
            c.moveToFirst()
            assertThat(c.getInt(0)).isEqualTo(1)
        }
        db.query("SELECT listenedMs, audiobook FROM listening_session").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getLong(0)).isEqualTo(600_000)
            assertThat(c.getInt(1)).isEqualTo(0)
        }
        db.query("SELECT listenedMs, audiobookListenedMs FROM listening_day").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getLong(0)).isEqualTo(600_000)
            assertThat(c.getLong(1)).isEqualTo(0)
        }
        db.query("SELECT listenedMs FROM imported_stats").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getLong(0)).isEqualTo(25_000_000_000)
        }
        db.close()
    }

    /** v3 podcasts get the default order (newest first, not grouped); books and settings stay as they were. */
    @Test fun `v3 podcasts migrate to v4 with the default episode order`() {
        helper.createDatabase(name, 3).apply {
            execSQL(
                "INSERT INTO podcast (id, feedUrl, title, author, description, autoQueueMode, introSkipMs, outroSkipMs, sortIndex, " +
                    "subscribedAt, updatedAt, speed, kind, narrator) VALUES " +
                    "('p1', 'https://e.com/f', 'Show', 'Host', 'd', 'TOP', 15000, 0, 3, 1, 2, 1.3, 'PODCAST', ''), " +
                    "('b1', 'podstash-audiobook:b1', 'Book', 'Author', '', 'OFF', 0, 0, 4, 1, 2, NULL, 'AUDIOBOOK', 'Reader')",
            )
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 4, true, *PodstashDatabase.MIGRATIONS)
        db.query("SELECT id, episodeSort, episodeGroup, speed, kind FROM podcast ORDER BY id DESC").use { c ->
            assertThat(c.moveToFirst()).isTrue()
            assertThat(c.getString(0)).isEqualTo("p1")
            assertThat(c.getString(1)).isEqualTo("NEWEST")
            assertThat(c.getString(2)).isEqualTo("NONE")
            assertThat(c.getFloat(3)).isEqualTo(1.3f)
            assertThat(c.moveToNext()).isTrue()
            assertThat(c.getString(4)).isEqualTo("AUDIOBOOK")
            assertThat(c.getString(1)).isEqualTo("NEWEST")
        }
        db.close()
    }

    @Test fun `migrated v2 rows read back through Room as podcasts`() =
        kotlinx.coroutines.test.runTest {
            helper.createDatabase(name, 2).apply {
                execSQL(
                    "INSERT INTO podcast (id, feedUrl, title, author, description, autoQueueMode, introSkipMs, outroSkipMs, sortIndex, " +
                        "subscribedAt, updatedAt) VALUES ('p1', 'https://e.com/f', 'Show', '', '', 'BOTTOM', 0, 0, 0, 1, 1)",
                )
                close()
            }
            val db =
                Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PodstashDatabase::class.java, name)
                    .addMigrations(*PodstashDatabase.MIGRATIONS)
                    .allowMainThreadQueries()
                    .build()
            val p = db.podcastDao().get("p1")!!
            assertThat(p.kind).isEqualTo(app.podstash.core.model.PodcastKind.PODCAST)
            assertThat(db.podcastDao().feeds().map { it.id }).containsExactly("p1")
            assertThat(db.podcastDao().audiobooks()).isEmpty()
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(name)
        }

    @Test fun `database opens with the registered migrations`() {
        val db =
            Room.databaseBuilder(ApplicationProvider.getApplicationContext(), PodstashDatabase::class.java, name)
                .addMigrations(*PodstashDatabase.MIGRATIONS)
                .allowMainThreadQueries()
                .build()
        db.openHelper.writableDatabase.version.let { assertThat(it).isEqualTo(currentVersion) }
        db.close()
    }
}
