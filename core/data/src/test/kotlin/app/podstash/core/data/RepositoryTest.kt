package app.podstash.core.data

import app.cash.turbine.test
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.data.repository.StatsRepository
import app.podstash.core.model.DownloadState
import app.podstash.core.model.ListeningSession
import app.podstash.core.model.PlayState
import app.podstash.core.model.PlaybackOverrides
import app.podstash.core.model.TrimSilence
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class RepositoryTest : DbTestBase() {
    private val podcasts by lazy { PodcastRepository(db, files, books, clock) }
    private val episodes by lazy {
        EpisodeRepository(
            db,
            files,
            clock,
            object : app.podstash.core.data.sync.DownloadScheduler {
                override suspend fun schedule() = Unit
            },
        )
    }
    private val queue by lazy { QueueRepository(db, clock) }
    private val stats by lazy { StatsRepository(db, clock) }

    private suspend fun seed() {
        db.podcastDao().upsert(podcastRow("p1", "Zeta", sortIndex = 1))
        db.podcastDao().upsert(podcastRow("p2", "Alpha", sortIndex = 0))
        db.episodeDao().upsertAll(
            listOf(
                episodeRow("a", publishedAt = 1_000),
                episodeRow("b", publishedAt = 2_000),
                episodeRow("c", publishedAt = 3_000, playState = PlayState.PLAYED),
                episodeRow("x", podcastId = "p2"),
            ),
        )
    }

    private fun downloadedFile(name: String): File = files.fileFor(name, "mp3").apply { writeText("audio") }

    @Test fun `library counts unplayed episodes and keeps the manual order`() =
        runTest {
            seed()
            podcasts.observeLibrary().test {
                val lib = awaitItem()
                assertThat(lib.map { it.podcast.id }).containsExactly("p2", "p1").inOrder()
                assertThat(lib.first { it.podcast.id == "p1" }.unplayedCount).isEqualTo(2)
                assertThat(lib.first { it.podcast.id == "p1" }.latestEpisodeAt).isEqualTo(Instant.ofEpochMilli(3_000))
                cancelAndIgnoreRemainingEvents()
            }
            podcasts.reorder(listOf("p1", "p2"))
            assertThat(podcasts.all().map { it.id }).containsExactly("p1", "p2").inOrder()
        }

    @Test fun `mark played deletes the file, dequeues and keeps the row`() =
        runTest {
            seed()
            val f = downloadedFile("a")
            db.episodeDao().upsert(episodeRow("a", publishedAt = 1_000, localPath = f.path).copy(positionMs = 500))
            queue.setOrder(listOf("b", "a"))

            episodes.markPlayed(listOf("a"))

            val a = episodes.get("a")!!
            assertThat(a.playState).isEqualTo(PlayState.PLAYED)
            assertThat(a.positionMs).isEqualTo(0)
            assertThat(a.downloadState).isEqualTo(DownloadState.NONE)
            assertThat(a.localPath).isNull()
            assertThat(f.exists()).isFalse()
            assertThat(queue.ids()).containsExactly("b")
        }

    @Test fun `mark this and older played`() =
        runTest {
            seed()
            episodes.markThisAndOlderPlayed("b")
            assertThat(episodes.forPodcast("p1").filter { it.isPlayed }.map { it.id }).containsExactly("a", "b", "c")
            assertThat(episodes.get("x")!!.isPlayed).isFalse()
        }

    @Test fun `mark unplayed`() =
        runTest {
            seed()
            episodes.markUnplayed(listOf("c"))
            assertThat(episodes.get("c")!!.playState).isEqualTo(PlayState.NEW)
        }

    @Test fun `remove download keeps the play state`() =
        runTest {
            seed()
            val f = downloadedFile("b")
            db.episodeDao().upsert(episodeRow("b", publishedAt = 2_000, localPath = f.path, playState = PlayState.IN_PROGRESS))
            episodes.removeDownload(listOf("b"))
            assertThat(f.exists()).isFalse()
            assertThat(episodes.get("b")!!.playState).isEqualTo(PlayState.IN_PROGRESS)
            assertThat(episodes.get("b")!!.downloadState).isEqualTo(DownloadState.NONE)
        }

    @Test fun `queue operations`() =
        runTest {
            seed()
            queue.addToBottom(listOf("a", "b"))
            queue.addToTop(listOf("x"))
            assertThat(queue.ids()).containsExactly("x", "a", "b").inOrder()
            queue.addToBottom(listOf("a"))
            assertThat(queue.ids()).containsExactly("x", "a", "b").inOrder()
            queue.move(0, 2)
            assertThat(queue.ids()).containsExactly("a", "b", "x").inOrder()
            assertThat(queue.pollNext()).isEqualTo("a")
            assertThat(queue.ids()).containsExactly("b", "x").inOrder()
            queue.observe().test {
                assertThat(awaitItem().map { it.podcastTitle }).containsExactly("Zeta", "Alpha").inOrder()
                cancelAndIgnoreRemainingEvents()
            }
            queue.clear()
            assertThat(queue.ids()).isEmpty()
        }

    @Test fun `unfollow deletes files and episodes, dequeues, keeps stats`() =
        runTest {
            seed()
            val f = downloadedFile("a")
            db.episodeDao().upsert(episodeRow("a", publishedAt = 1_000, localPath = f.path))
            queue.setOrder(listOf("x", "a", "b"))
            stats.record(session("s1", episodeId = "a", podcastId = "p1"))

            val plan = podcasts.unfollow("p1", nowPlayingEpisodeId = "b")

            assertThat(plan.stopPlaybackOf).isEqualTo("b")
            assertThat(f.exists()).isFalse()
            assertThat(podcasts.get("p1")).isNull()
            assertThat(episodes.forPodcast("p1")).isEmpty()
            assertThat(queue.ids()).containsExactly("x")
            assertThat(db.statsDao().sessionsBetween(0, Long.MAX_VALUE).map { it.podcastTitle }).containsExactly("Zeta")
        }

    @Test fun `per-podcast settings round-trip`() =
        runTest {
            seed()
            podcasts.update("p1") {
                it.copy(
                    overrides = PlaybackOverrides(speed = 1.1f, trimSilence = TrimSilence.MAX, skipBackSec = 10),
                    introSkipMs = 15_000,
                    playedThroughCutoff = app.podstash.core.model.ImportCutoff.ByTitle("Ep"),
                )
            }
            val p = podcasts.get("p1")!!
            assertThat(p.overrides).isEqualTo(PlaybackOverrides(speed = 1.1f, trimSilence = TrimSilence.MAX, skipBackSec = 10))
            assertThat(p.introSkipMs).isEqualTo(15_000)
            assertThat(p.playedThroughCutoff).isEqualTo(app.podstash.core.model.ImportCutoff.ByTitle("Ep"))
            assertThat(p.updatedAt).isEqualTo(clock.instant())
        }

    @Test fun `stats sessions roll up into days`() =
        runTest {
            stats.record(session("1", start = Instant.parse("2026-12-01T08:00:00Z"), listened = 1_000))
            stats.record(session("2", start = Instant.parse("2026-12-01T20:00:00Z"), listened = 2_000))
            stats.record(session("3", start = Instant.parse("2026-12-03T08:00:00Z"), listened = 4_000))
            stats.observeDays().test {
                val days = awaitItem()
                assertThat(days.map { it.date.toString() }).containsExactly("2026-12-01", "2026-12-03").inOrder()
                assertThat(days[0].listenedMs).isEqualTo(3_000)
                assertThat(days[0].sessionCount).isEqualTo(2)
                assertThat(days[0].savedBySilenceMs).isEqualTo(20)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private fun session(
        id: String,
        episodeId: String = "e",
        podcastId: String = "p",
        start: Instant = clock.instant(),
        listened: Long = 1_000,
    ) = ListeningSession(id, episodeId, podcastId, "Zeta", "Ep", start, start.plusMillis(listened), listened, listened + 10, 0, 10, 0, 0)
}
