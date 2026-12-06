package app.podstash.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.data.sync.DownloadOutcome
import app.podstash.core.data.sync.DownloadScheduler
import app.podstash.core.data.sync.EpisodeDownloader
import app.podstash.core.data.sync.FeedSync
import app.podstash.core.data.sync.SubscribeResult
import app.podstash.core.feed.FeedClient
import app.podstash.core.feed.Opml
import app.podstash.core.feed.OpmlEntry
import app.podstash.core.feed.OpmlStats
import app.podstash.core.model.AutoQueueMode
import app.podstash.core.model.DownloadState
import app.podstash.core.model.ImportCutoff
import app.podstash.core.model.PlayState
import app.podstash.core.model.QueueLimitAction
import app.podstash.core.testing.Fixtures
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class FeedSyncTest : DbTestBase() {
    @get:Rule
    val tmp = TemporaryFolder()

    private val server = MockWebServer()
    private val storeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var settings: SettingsRepository
    private val scheduled = mutableListOf<Unit>()
    private val scheduler =
        object : DownloadScheduler {
            override suspend fun schedule() {
                scheduled += Unit
            }
        }
    private lateinit var sync: FeedSync

    @Before fun setUp() {
        server.start()
        settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = storeScope) { File(tmp.root, "s.preferences_pb") })
        sync = FeedSync(db, FeedClient(OkHttpClient()), settings, scheduler, clock)
    }

    @After fun tearDown() {
        server.close()
        storeScope.cancel()
    }

    private fun serve(
        body: String,
        etag: String? = null,
    ) = server.enqueue(MockResponse.Builder().body(body).apply { etag?.let { addHeader("ETag", it) } }.build())

    private fun rfc(i: Instant) = DateTimeFormatter.RFC_1123_DATE_TIME.format(i.atZone(clock.zone))

    /** A small feed whose episodes are published [ages] hours before the fixed test clock. */
    private fun feed(vararg ages: Long): String {
        val items =
            ages.joinToString("\n") { h ->
                val date = rfc(clock.instant().minusSeconds(h * 3600))
                """<item><title>Episode -${h}h</title><guid>g$h</guid><pubDate>$date</pubDate>
               <enclosure url="https://example.com/$h.mp3" length="1000" type="audio/mpeg"/>
               <itunes:duration>600</itunes:duration></item>"""
            }
        return """<rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
            <channel><title>Daily</title>$items</channel></rss>"""
    }

    private suspend fun subscribeTo(
        body: String,
        cutoff: ImportCutoff? = null,
    ): String {
        serve(body, etag = "\"v1\"")
        return (sync.subscribe(server.url("/feed").toString(), cutoff) as SubscribeResult.Subscribed).podcastId
    }

    @Test fun `subscribing keeps the back catalogue unplayed and out of Up Next`() =
        runTest {
            val id = subscribeTo(Fixtures.text("feeds/radiolab.xml"))
            val eps = db.episodeDao().forPodcast(id)
            assertThat(eps).hasSize(12)
            assertThat(eps.all { it.playState == PlayState.NEW && it.downloadState == DownloadState.NONE }).isTrue()
            assertThat(db.queueDao().ids()).isEmpty()
            assertThat(scheduled).isEmpty()
            val p = db.podcastDao().get(id)!!
            assertThat(p.title).isEqualTo("Radiolab")
            assertThat(p.etag).isEqualTo("\"v1\"")
            assertThat(p.artworkUrl).startsWith("https://")
        }

    @Test fun `subscribing twice is detected`() =
        runTest {
            subscribeTo(feed(1))
            assertThat(sync.subscribe(server.url("/feed").toString())).isInstanceOf(SubscribeResult.AlreadySubscribed::class.java)
        }

    @Test fun `subscribe failures are reported`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(500).build())
            assertThat(sync.subscribe(server.url("/feed").toString())).isEqualTo(SubscribeResult.Failed("HTTP 500"))
            assertThat(db.podcastDao().all()).isEmpty()
        }

    @Test fun `import cutoff by date marks older episodes played`() =
        runTest {
            val id = subscribeTo(feed(1, 30, 60, 200), ImportCutoff.ByDate(LocalDate.of(2026, 12, 4)))
            // clock is 2026-12-06T10:00Z: -1h and -30h are after 4 Dec, -60h (4 Dec 22:00) and -200h are on/before it
            val played = db.episodeDao().forPodcast(id).filter { it.playState == PlayState.PLAYED }.map { it.guid }
            assertThat(played).containsExactly("g60", "g200")
            assertThat(db.podcastDao().get(id)!!.cutoffDate).isEqualTo("2026-12-04")
        }

    @Test fun `refresh with 304 only touches lastRefreshedAt`() =
        runTest {
            val id = subscribeTo(feed(5))
            server.enqueue(MockResponse.Builder().code(304).build())
            val r = sync.refresh(id)
            assertThat(r.notModified).isTrue()
            server.takeRequest()
            assertThat(server.takeRequest().headers["If-None-Match"]).isEqualTo("\"v1\"")
        }

    @Test fun `new releases go to the bottom of Up Next and are queued for download`() =
        runTest {
            val id = subscribeTo(feed(48, 72))
            db.queueDao().replace(listOf(db.episodeDao().forPodcast(id).first().id), now)
            serve(feed(1, 2, 48, 72))
            val r = sync.refresh(id)
            assertThat(r.newEpisodes).isEqualTo(2)
            assertThat(r.queued).isEqualTo(2)
            val byGuid = db.episodeDao().forPodcast(id).associateBy { it.guid }
            // oldest first within one refresh
            assertThat(db.queueDao().ids().drop(1)).containsExactly(byGuid["g2"]!!.id, byGuid["g1"]!!.id).inOrder()
            assertThat(byGuid["g1"]!!.downloadState).isEqualTo(DownloadState.QUEUED)
            assertThat(byGuid["g48"]!!.downloadState).isEqualTo(DownloadState.NONE)
            assertThat(scheduled).hasSize(1)
        }

    @Test fun `TOP podcasts put new releases at the top`() =
        runTest {
            val id = subscribeTo(feed(48))
            db.podcastDao().upsert(db.podcastDao().get(id)!!.copy(autoQueueMode = AutoQueueMode.TOP))
            val other = db.episodeDao().forPodcast(id).single().id
            db.queueDao().replace(listOf(other), now)
            serve(feed(1, 48))
            sync.refresh(id)
            assertThat(db.queueDao().ids().last()).isEqualTo(other)
            assertThat(db.queueDao().ids()).hasSize(2)
        }

    @Test fun `OFF podcasts and disabled auto-download`() =
        runTest {
            val id = subscribeTo(feed(48))
            db.podcastDao().upsert(db.podcastDao().get(id)!!.copy(autoQueueMode = AutoQueueMode.OFF, autoDownload = false))
            serve(feed(1, 48))
            val r = sync.refresh(id)
            assertThat(r.queued).isEqualTo(0)
            assertThat(r.downloadsRequested).isEqualTo(0)
            assertThat(db.queueDao().ids()).isEmpty()
            assertThat(scheduled).isEmpty()
        }

    @Test fun `queue limit STOP`() =
        runTest {
            settings.update { it.copy(queueLimit = 1, queueLimitAction = QueueLimitAction.STOP) }
            val id = subscribeTo(feed(48))
            serve(feed(1, 2, 48))
            assertThat(sync.refresh(id).queued).isEqualTo(1)
        }

    @Test fun `an archive re-published under new guids does not flood Up Next`() =
        runTest {
            val id = subscribeTo(feed(1))
            serve(feed(1, 24 * 30, 24 * 60))
            val r = sync.refresh(id)
            assertThat(r.newEpisodes).isEqualTo(2)
            assertThat(r.queued).isEqualTo(0)
        }

    @Test fun `metadata updates keep play state`() =
        runTest {
            val id = subscribeTo(feed(48))
            val e = db.episodeDao().forPodcast(id).single()
            db.episodeDao().setPlayState(e.id, PlayState.IN_PROGRESS, now)
            serve(feed(48).replace("Episode -48h", "Renamed"))
            sync.refresh(id)
            val after = db.episodeDao().get(e.id)!!
            assertThat(after.title).isEqualTo("Renamed")
            assertThat(after.playState).isEqualTo(PlayState.IN_PROGRESS)
        }

    @Test fun `OPML import applies podstash cutoffs and reports failures`() =
        runTest {
            serve(feed(1, 200))
            serve(feed(1, 200))
            server.enqueue(MockResponse.Builder().code(404).build())
            val entries =
                listOf(
                    OpmlEntry("A", server.url("/a").toString(), playedThrough = "2026-12-01"),
                    OpmlEntry("B", server.url("/b").toString(), playedThroughTitle = "Episode -200h"),
                    OpmlEntry("C", server.url("/c").toString()),
                )
            val summary = sync.importOpml(entries, parallelism = 1)
            assertThat(summary.subscribed).isEqualTo(2)
            assertThat(summary.failed.map { it.first }).containsExactly("C")
            db.podcastDao().all().forEach { p ->
                assertThat(
                    db.episodeDao().forPodcast(p.id).filter {
                        it.playState == PlayState.PLAYED
                    }.map { it.guid },
                ).containsExactly("g200")
            }
            val exported = Opml.parse(sync.exportOpml().byteInputStream())
            assertThat(exported.map { it.title }).containsExactly("Daily", "Daily")
            // export marks each podcast with its newest played episode
            assertThat(exported.mapNotNull { it.playedThroughTitle }).containsExactly("Episode -200h", "Episode -200h")
        }

    @Test fun `downloader writes the file, resumes partial downloads and handles errors`() =
        runTest {
            val id = subscribeTo(feed(48))
            val e = db.episodeDao().forPodcast(id).single()
            val downloader = EpisodeDownloader(db, OkHttpClient(), files, clock)
            val audioUrl = server.url("/audio.mp3").toString()

            // resume: 4 bytes already on disk, server answers 206 with the rest
            db.episodeDao().upsert(e.copy(audioUrl = audioUrl, downloadState = DownloadState.QUEUED))
            files.partFileFor(e.id).writeBytes(byteArrayOf(1, 2, 3, 4))
            server.enqueue(MockResponse.Builder().code(206).body(Buffer().write(byteArrayOf(5, 6))).build())
            assertThat(downloader.next()).isEqualTo(e.id)
            assertThat(downloader.download(e.id, null) { _, _, _ -> }).isEqualTo(DownloadOutcome.Done)
            server.takeRequest() // the subscribe fetch
            assertThat(server.takeRequest().headers["Range"]).isEqualTo("bytes=4-")
            val done = db.episodeDao().get(e.id)!!
            assertThat(done.downloadState).isEqualTo(DownloadState.DOWNLOADED)
            assertThat(File(done.localPath!!).readBytes()).isEqualTo(byteArrayOf(1, 2, 3, 4, 5, 6))
            assertThat(downloader.next()).isNull()

            // 404 gives up
            db.episodeDao().upsert(done.copy(downloadState = DownloadState.QUEUED, localPath = null))
            server.enqueue(MockResponse.Builder().code(404).build())
            assertThat(downloader.download(e.id, null) { _, _, _ -> }).isInstanceOf(DownloadOutcome.Failed::class.java)
            assertThat(db.episodeDao().get(e.id)!!.downloadState).isEqualTo(DownloadState.FAILED)

            // played meanwhile: skipped
            db.episodeDao().upsert(done.copy(downloadState = DownloadState.QUEUED, playState = PlayState.PLAYED))
            assertThat(downloader.download(e.id, null) { _, _, _ -> }).isEqualTo(DownloadOutcome.Skipped)

            // not enough storage: retry later
            db.episodeDao().upsert(done.copy(downloadState = DownloadState.QUEUED, playState = PlayState.NEW))
            assertThat(downloader.download(e.id, Long.MAX_VALUE / 2) { _, _, _ -> }).isInstanceOf(DownloadOutcome.Retry::class.java)
        }

    @Test fun `refresh failures are remembered until the next success`() =
        runTest {
            val id = subscribeTo(feed(48))
            server.enqueue(MockResponse.Builder().code(503).build())
            sync.refresh(id)
            assertThat(db.podcastDao().get(id)!!.lastRefreshError).isEqualTo("HTTP 503")
            server.enqueue(MockResponse.Builder().code(304).build())
            sync.refresh(id)
            assertThat(db.podcastDao().get(id)!!.lastRefreshError).isNull()
        }

    @Test fun `stats import replaces per source and export carries totals and the newest played episode`() =
        runTest {
            val id = subscribeTo(feed(1, 48, 72))
            val stats = OpmlStats("Pocket Casts", "2026-12-06", listenedMs = 1_000_000, skippingMs = 10_000, speedMs = 20_000)
            sync.importStats(stats)
            sync.importStats(stats)
            assertThat(db.statsDao().imported()).hasSize(1)
            db.statsDao().insertSession(
                app.podstash.core.data.db.ListeningSessionEntity("s", "e", id, "Daily", "E", 0, 1, 5_000, 5_000, 0, 0, 0, 0, now),
            )
            val older = db.episodeDao().forPodcast(id).first { it.guid == "g48" }
            db.episodeDao().setPlayState(older.id, PlayState.PLAYED, now)

            val doc = Opml.parseDocument(sync.exportOpml().byteInputStream())
            assertThat(doc.entries.single().playedThroughTitle).isEqualTo("Episode -48h")
            val exported = doc.stats!!
            assertThat(exported.source).isEqualTo("podstash")
            assertThat(exported.listenedMs).isEqualTo(1_005_000)
            assertThat(exported.skippingMs).isEqualTo(10_000)

            // re-importing a podstash export replaces every earlier baseline instead of adding to it
            sync.importStats(exported)
            assertThat(db.statsDao().imported().map { it.source }).containsExactly("podstash")
        }

    @Test fun `file extensions`() {
        assertThat(EpisodeDownloader.extensionFor("audio/mpeg", "https://e.com/a.mp3?x=1")).isEqualTo("mp3")
        assertThat(EpisodeDownloader.extensionFor("audio/x-m4a", "https://e.com/track")).isEqualTo("m4a")
        assertThat(EpisodeDownloader.extensionFor(null, "https://e.com/a.opus")).isEqualTo("opus")
        assertThat(EpisodeDownloader.extensionFor(null, "https://e.com/a")).isEqualTo("mp3")
    }
}
