package app.podstash.core.data

import app.cash.turbine.test
import app.podstash.core.data.audiobook.AudioProbe
import app.podstash.core.data.audiobook.AudioTags
import app.podstash.core.data.audiobook.AudiobookImporter
import app.podstash.core.data.audiobook.FileSourceFolder
import app.podstash.core.data.audiobook.Id3Reader
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.data.repository.StatsRepository
import app.podstash.core.model.DownloadState
import app.podstash.core.model.ListeningSession
import app.podstash.core.model.PlayState
import app.podstash.core.model.PodcastKind
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class AudiobookImporterTest : DbTestBase() {
    @get:Rule val tmp = TemporaryFolder()

    /** ID3 for MP3s like on the phone; durations are faked (Robolectric has no media decoder). */
    private val probe =
        object : AudioProbe {
            override fun tags(
                file: File,
                withPicture: Boolean,
            ): AudioTags = file.inputStream().buffered().use { Id3Reader.read(it, withPicture) }

            override fun durationMs(file: File): Long = 1_500_000
        }
    private val importer by lazy { AudiobookImporter(db, books, probe, clock) }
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

    private val coverBytes = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4)

    /** A book folder like the architect's example: tagged MP3s, cover.jpg and an unrelated feed.xml. */
    private fun twig(
        parent: File = tmp.root,
        folder: String = "Twig",
        chapters: Int = 3,
    ): File {
        val dir = File(parent, folder).apply { mkdirs() }
        // written out of order on purpose: the track tag decides
        (chapters downTo 1).forEach { n ->
            Id3Fixture.mp3(
                File(dir, "Twig im Dunkelwald - %02d.mp3".format(n)),
                album = "Twig im Dunkelwald",
                artist = "Paul Stewart, Chris Riddell",
                composer = "Volker Niederfahrenhorst",
                title = "Twig im Dunkelwald - %02d".format(n),
                track = "%02d/%02d".format(n, chapters),
                comment = "Twig lebt als Findelkind bei den Waldtrollen.",
                year = "2003",
            )
        }
        File(dir, "cover.jpg").writeBytes(coverBytes)
        File(dir, "feed.xml").writeText("<rss>private</rss>")
        return dir
    }

    @Test fun `one book folder becomes a book with tags, cover and chapters in track order`() =
        runTest {
            val summary = importer.import(FileSourceFolder(twig()))
            assertThat(summary.added).containsExactly("Twig im Dunkelwald")
            val book = db.podcastDao().audiobooks().single()
            assertThat(book.kind).isEqualTo(PodcastKind.AUDIOBOOK)
            assertThat(book.title).isEqualTo("Twig im Dunkelwald")
            assertThat(book.author).isEqualTo("Paul Stewart, Chris Riddell")
            assertThat(book.narrator).isEqualTo("Volker Niederfahrenhorst")
            assertThat(book.description).isEqualTo("Twig lebt als Findelkind bei den Waldtrollen.")
            assertThat(book.year).isEqualTo(2003)
            assertThat(book.artworkUrl).endsWith("/audiobooks/${book.id}/cover.jpg")
            assertThat(File(books.bookDir(book.id), "cover.jpg").readBytes()).isEqualTo(coverBytes)

            val chapters = db.episodeDao().forPodcast(book.id).sortedBy { it.chapterNumber }
            assertThat(
                chapters.map {
                    it.title
                },
            ).containsExactly("Twig im Dunkelwald - 01", "Twig im Dunkelwald - 02", "Twig im Dunkelwald - 03")
                .inOrder()
            assertThat(chapters.map { it.chapterNumber }).containsExactly(1, 2, 3).inOrder()
            chapters.forEach {
                assertThat(it.downloadState).isEqualTo(DownloadState.LOCAL)
                assertThat(File(it.localPath!!).exists()).isTrue()
                assertThat(it.localPath).startsWith(books.bookDir(book.id).path)
                assertThat(it.durationMs).isEqualTo(1_500_000)
            }
            // only audio and the cover are copied (feed.xml can hold private URLs)
            assertThat(books.bookDir(book.id).list()!!.toList()).doesNotContain("feed.xml")
            // nothing left over from copying
            assertThat(books.root.list()!!.toList()).containsExactly(book.id)
        }

    @Test fun `podstash json overrides any value`() =
        runTest {
            val dir = twig()
            File(dir, "podstash.json").writeText(
                """
                {
                  "title": "Twig im Dunkelwald (gekürzt)",
                  "series": "Die Klippenland-Chroniken",
                  "number": 1,
                  "author": "Paul Stewart",
                  "narrator": "Someone Else",
                  "description": "Override",
                  "year": 2004,
                  "chapters": ["Kapitel 01", "Kapitel 02"]
                }
                """.trimIndent(),
            )
            importer.import(FileSourceFolder(dir))
            val book = db.podcastDao().audiobooks().single()
            assertThat(book.title).isEqualTo("Twig im Dunkelwald (gekürzt)")
            assertThat(book.series).isEqualTo("Die Klippenland-Chroniken")
            assertThat(book.seriesNumber).isEqualTo(1.0)
            assertThat(book.author).isEqualTo("Paul Stewart")
            assertThat(book.narrator).isEqualTo("Someone Else")
            assertThat(book.description).isEqualTo("Override")
            assertThat(book.year).isEqualTo(2004)
            // missing entries fall back to the tag title
            assertThat(db.episodeDao().forPodcast(book.id).sortedBy { it.chapterNumber }.map { it.title })
                .containsExactly("Kapitel 01", "Kapitel 02", "Twig im Dunkelwald - 03").inOrder()
        }

    @Test fun `invalid podstash json fails that book with a reason`() =
        runTest {
            val dir = twig()
            File(dir, "podstash.json").writeText("{ not json")
            val summary = importer.import(FileSourceFolder(dir))
            assertThat(summary.added).isEmpty()
            assertThat(summary.failed.single().second).contains("podstash.json")
        }

    @Test fun `without a cover file the embedded cover of the first chapter is used`() =
        runTest {
            val dir = File(tmp.root, "Embedded").apply { mkdirs() }
            val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1)
            Id3Fixture.mp3(File(dir, "02.mp3"), album = "Book", artist = "A", track = "2")
            Id3Fixture.mp3(File(dir, "01.mp3"), album = "Book", artist = "A", track = "1", picture = png)
            importer.import(FileSourceFolder(dir))
            val book = db.podcastDao().audiobooks().single()
            assertThat(book.artworkUrl).endsWith("/cover.png")
            assertThat(File(books.bookDir(book.id), "cover.png").readBytes()).isEqualTo(png)
        }

    @Test fun `folder, front or the only image count as cover`() =
        runTest {
            val dir = File(tmp.root, "Only image").apply { mkdirs() }
            Id3Fixture.mp3(File(dir, "1.mp3"), album = "Pictures", artist = "B")
            File(dir, "scan.webp").writeBytes(byteArrayOf(5, 5))
            importer.import(FileSourceFolder(dir))
            assertThat(db.podcastDao().audiobooks().single().artworkUrl).endsWith("/scan.webp")
        }

    @Test fun `no cover at all leaves the title placeholder`() =
        runTest {
            val dir = File(tmp.root, "Bare").apply { mkdirs() }
            Id3Fixture.mp3(File(dir, "1.mp3"), album = "Bare", artist = "C")
            importer.import(FileSourceFolder(dir))
            assertThat(db.podcastDao().audiobooks().single().artworkUrl).isNull()
        }

    @Test fun `untagged files use the folder name and natural file order`() =
        runTest {
            val dir = File(tmp.root, "Mein Hörbuch").apply { mkdirs() }
            listOf("Teil 10.mp3", "Teil 2.mp3", "Teil 1.mp3").forEach { File(dir, it).writeBytes(ByteArray(100)) }
            importer.import(FileSourceFolder(dir))
            val book = db.podcastDao().audiobooks().single()
            assertThat(book.title).isEqualTo("Mein Hörbuch")
            assertThat(book.author).isEmpty()
            assertThat(db.episodeDao().forPodcast(book.id).sortedBy { it.chapterNumber }.map { it.title })
                .containsExactly("Teil 1", "Teil 2", "Teil 10").inOrder()
        }

    @Test fun `a parent folder adds every book inside it, ordered by series and number`() =
        runTest {
            val parent = File(tmp.root, "Klippenland").apply { mkdirs() }
            listOf(
                3 to "Mitternacht über Sanktaphrax",
                1 to "Twig im Dunkelwald",
                2 to "Der Fluch des Himmelspiraten",
            ).forEach { (n, title) ->
                val dir = File(parent, "Band %02d".format(n)).apply { mkdirs() }
                Id3Fixture.mp3(File(dir, "01.mp3"), album = title, artist = "Paul Stewart", track = "1")
                File(dir, "podstash.json").writeText("""{"series": "Die Klippenland-Chroniken", "number": $n}""")
            }
            File(parent, "readme.txt").writeText("not a book")
            val progress = mutableListOf<Int>()
            val summary = importer.import(FileSourceFolder(parent)) { progress += it.bookIndex }
            assertThat(summary.added).hasSize(3)
            assertThat(progress.distinct()).containsExactly(1, 2, 3).inOrder()
            podcasts.observeLibrary().test {
                assertThat(awaitItem().filter { it.podcast.isAudiobook }.map { it.podcast.seriesNumber })
                    .containsExactly(1.0, 2.0, 3.0).inOrder()
            }
        }

    @Test fun `books that were already added are skipped`() =
        runTest {
            val dir = twig()
            importer.import(FileSourceFolder(dir))
            val again = importer.import(FileSourceFolder(dir))
            assertThat(again.added).isEmpty()
            assertThat(again.alreadyAdded).containsExactly("Twig im Dunkelwald")
            assertThat(db.podcastDao().audiobooks()).hasSize(1)
            assertThat(books.root.list()!!).hasLength(1)

            // the same book twice inside one parent folder: added once
            val parent = File(tmp.root, "Parent").apply { mkdirs() }
            twig(parent, "A")
            twig(parent, "B")
            val both = importer.import(FileSourceFolder(parent))
            assertThat(both.added).isEmpty()
            assertThat(both.alreadyAdded).hasSize(2)
        }

    @Test fun `a folder without audio adds nothing`() =
        runTest {
            File(tmp.root, "Empty/inner").mkdirs()
            File(tmp.root, "Empty/notes.txt").writeText("x")
            assertThat(importer.import(FileSourceFolder(File(tmp.root, "Empty"))).nothingFound).isTrue()
        }

    // ---- the data layer treats books differently from podcasts

    @Test fun `played chapters keep their files, removing the book deletes them`() =
        runTest {
            importer.import(FileSourceFolder(twig()))
            val book = db.podcastDao().audiobooks().single()
            val c1 = db.episodeDao().forPodcast(book.id).first { it.chapterNumber == 1 }
            episodes.markPlayed(listOf(c1.id))
            val played = db.episodeDao().get(c1.id)!!
            assertThat(played.playState).isEqualTo(PlayState.PLAYED)
            assertThat(File(played.localPath!!).exists()).isTrue()
            // "Remove download" doesn't apply to chapters
            episodes.removeDownload(listOf(c1.id))
            assertThat(db.episodeDao().get(c1.id)!!.downloadState).isEqualTo(DownloadState.LOCAL)
            // "Delete all downloads" leaves books alone
            episodes.deleteAllDownloads()
            assertThat(File(played.localPath!!).exists()).isTrue()

            podcasts.unfollow(book.id, null)
            assertThat(db.podcastDao().audiobooks()).isEmpty()
            assertThat(books.bookDir(book.id).exists()).isFalse()
        }

    @Test fun `chapters are never added to Up Next`() =
        runTest {
            importer.import(FileSourceFolder(twig()))
            val book = db.podcastDao().audiobooks().single()
            db.podcastDao().upsert(podcastRow("p1"))
            db.episodeDao().upsert(episodeRow("e1"))
            val chapter = db.episodeDao().forPodcast(book.id).first().id
            val queue = QueueRepository(db, clock)
            queue.addToTop(listOf(chapter, "e1"))
            queue.addToBottom(listOf(chapter))
            assertThat(queue.ids()).containsExactly("e1")
        }

    @Test fun `library shows book progress and books are not feeds`() =
        runTest {
            importer.import(FileSourceFolder(twig(chapters = 4)))
            val book = db.podcastDao().audiobooks().single()
            val chapters = db.episodeDao().forPodcast(book.id).sortedBy { it.chapterNumber }
            episodes.markPlayed(listOf(chapters[0].id))
            episodes.savePosition(chapters[1].id, 500_000)
            podcasts.observeLibrary().test {
                val p = awaitItem().single().bookProgress!!
                assertThat(p.chapterCount).isEqualTo(4)
                assertThat(p.playedCount).isEqualTo(1)
                assertThat(p.totalMs).isEqualTo(6_000_000)
                assertThat(p.listenedMs).isEqualTo(2_000_000)
            }
            assertThat(db.podcastDao().feeds()).isEmpty()
        }

    @Test fun `audiobook sessions are rolled up separately`() =
        runTest {
            val stats = StatsRepository(db, clock)
            val t = Instant.parse("2026-12-06T09:00:00Z")
            stats.record(ListeningSession("s1", "e1", "p1", "Pod", "Ep", t, t, 600_000, 600_000, 0, 0, 0, 0))
            stats.record(ListeningSession("s2", "c1", "b1", "Book", "Ch", t, t, 900_000, 900_000, 0, 0, 0, 0, audiobook = true))
            stats.observeDays().test {
                val day = awaitItem().single()
                assertThat(day.listenedMs).isEqualTo(1_500_000)
                assertThat(day.audiobookListenedMs).isEqualTo(900_000)
            }
        }

    @Test fun `the real Android probe reads MP3 tags`() =
        runTest {
            val real = AudiobookImporter(db, books, app.podstash.core.data.audiobook.AndroidAudioProbe(), clock)
            assertThat(real.import(FileSourceFolder(twig())).added).containsExactly("Twig im Dunkelwald")
            val book = db.podcastDao().audiobooks().single()
            assertThat(book.narrator).isEqualTo("Volker Niederfahrenhorst")
            assertThat(db.episodeDao().forPodcast(book.id)).hasSize(3)
        }

    // ---- custom cover (book settings)

    private val covers by lazy { app.podstash.core.data.audiobook.AudiobookCovers(db, books, clock) }
    private val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0)

    @Test fun `a picked image replaces the cover and the old file is deleted`() =
        runTest {
            importer.import(FileSourceFolder(twig()))
            val before = db.podcastDao().audiobooks().single()
            db.podcastDao().upsert(before.copy(artHue = 120f))
            val r = covers.replace(before.id, png.inputStream())
            assertThat(r).isEqualTo(app.podstash.core.data.audiobook.AudiobookCovers.Result.Replaced)
            val after = db.podcastDao().audiobooks().single()
            assertThat(after.artworkUrl).isNotEqualTo(before.artworkUrl)
            assertThat(after.artworkUrl).endsWith(".png")
            assertThat(after.artHue).isNull() // recomputed from the new cover
            val dir = books.bookDir(before.id)
            assertThat(dir.list()!!.toList()).doesNotContain("cover.jpg")
            assertThat(File(android.net.Uri.parse(after.artworkUrl).path!!).readBytes()).isEqualTo(png)
            // chapters are untouched
            assertThat(db.episodeDao().forPodcast(before.id)).hasSize(3)
        }

    @Test fun `only real images are accepted as covers, and only for books`() =
        runTest {
            importer.import(FileSourceFolder(twig()))
            val book = db.podcastDao().audiobooks().single()
            val notImage = covers.replace(book.id, "<rss/>".byteInputStream())
            assertThat(notImage).isInstanceOf(app.podstash.core.data.audiobook.AudiobookCovers.Result.Failed::class.java)
            assertThat(db.podcastDao().audiobooks().single().artworkUrl).isEqualTo(book.artworkUrl)
            db.podcastDao().upsert(podcastRow("p1"))
            assertThat(covers.replace("p1", png.inputStream()))
                .isInstanceOf(app.podstash.core.data.audiobook.AudiobookCovers.Result.Failed::class.java)
        }
}
