package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class AudiobookTest {
    private fun chapter(
        n: Int,
        book: String = "b1",
        playState: PlayState = PlayState.NEW,
        positionMs: Long = 0,
        durationMs: Long = 1_000_000,
        updatedAt: Instant = Instant.EPOCH,
    ) = ep("$book-c$n", podcastId = book, playState = playState, positionMs = positionMs, durationMs = durationMs)
        .copy(chapterNumber = n, downloadState = DownloadState.LOCAL, localPath = "/books/$book/$n.mp3", updatedAt = updatedAt)

    private val book = (1..4).map { chapter(it) }

    // ---- chapter order

    @Test fun `natural order sorts numbers by value`() {
        val names = listOf("Kapitel 10.mp3", "Kapitel 2.mp3", "kapitel 1.mp3", "Kapitel 02b.mp3")
        assertThat(names.sortedWith(NaturalOrder)).containsExactly("kapitel 1.mp3", "Kapitel 2.mp3", "Kapitel 02b.mp3", "Kapitel 10.mp3")
            .inOrder()
    }

    @Test fun `chapters follow the track tags when every file has one`() {
        val files =
            listOf(
                Audiobook.ChapterFile("a.mp3", track = 3),
                Audiobook.ChapterFile("b.mp3", track = 1),
                Audiobook.ChapterFile("c.mp3", track = 2),
            )
        assertThat(Audiobook.chapterOrder(files).map { it.fileName }).containsExactly("b.mp3", "c.mp3", "a.mp3").inOrder()
    }

    @Test fun `multi-disc books order by disc, then track`() {
        val files =
            listOf(
                Audiobook.ChapterFile("d2t1.mp3", track = 1, disc = 2),
                Audiobook.ChapterFile("d1t2.mp3", track = 2, disc = 1),
                Audiobook.ChapterFile("d1t1.mp3", track = 1, disc = 1),
            )
        assertThat(Audiobook.chapterOrder(files).map { it.fileName }).containsExactly("d1t1.mp3", "d1t2.mp3", "d2t1.mp3").inOrder()
    }

    @Test fun `missing or duplicate track tags fall back to the file names`() {
        val missing = listOf(Audiobook.ChapterFile("Teil 10.mp3", track = 1), Audiobook.ChapterFile("Teil 9.mp3"))
        assertThat(Audiobook.chapterOrder(missing).map { it.fileName }).containsExactly("Teil 9.mp3", "Teil 10.mp3").inOrder()
        val duplicate = listOf(Audiobook.ChapterFile("2.mp3", track = 1), Audiobook.ChapterFile("1.mp3", track = 1))
        assertThat(Audiobook.chapterOrder(duplicate).map { it.fileName }).containsExactly("1.mp3", "2.mp3").inOrder()
    }

    // ---- what plays next

    @Test fun `a finished chapter continues with the next chapter, even with Up Next waiting`() {
        val next = PlaybackRules.afterFinish(book[1], book, queueHead = "podcast-ep", autoplay = true, podcastEpisodes = book)
        assertThat(next).isEqualTo(PlaybackRules.Next.Chapter(book[2].id))
    }

    @Test fun `the next chapter plays even if it was played before`() {
        val chapters = book.mapIndexed { i, c -> if (i == 2) c.copy(playState = PlayState.PLAYED) else c }
        assertThat(Audiobook.nextChapter(chapters[1], chapters)?.id).isEqualTo(chapters[2].id)
    }

    @Test fun `chapter order comes from the chapter number, not the list order`() {
        assertThat(Audiobook.nextChapter(book[0], book.reversed())?.id).isEqualTo(book[1].id)
    }

    @Test fun `after the last chapter Up Next continues`() {
        val next = PlaybackRules.afterFinish(book[3], book, queueHead = "podcast-ep", autoplay = true, podcastEpisodes = book)
        assertThat(next).isEqualTo(PlaybackRules.Next.Queue("podcast-ep"))
    }

    @Test fun `after the last chapter with an empty Up Next nothing autoplays`() {
        // chapter 2 is still unplayed, but books only play in order
        val next = PlaybackRules.afterFinish(book[3], book, queueHead = null, autoplay = true, podcastEpisodes = book)
        assertThat(next).isEqualTo(PlaybackRules.Next.Nothing)
    }

    @Test fun `podcast episodes still use Up Next, then autoplay`() {
        val a = ep("a", published = day(1))
        val b = ep("b", published = day(2))
        assertThat(PlaybackRules.afterFinish(a, emptyList(), "q1", true, listOf(a, b))).isEqualTo(PlaybackRules.Next.Queue("q1"))
        assertThat(PlaybackRules.afterFinish(a, emptyList(), null, true, listOf(a, b))).isEqualTo(PlaybackRules.Next.Autoplay("b"))
        assertThat(PlaybackRules.afterFinish(a, emptyList(), null, false, listOf(a, b))).isEqualTo(PlaybackRules.Next.Nothing)
    }

    @Test fun `an interrupted episode goes back to Up Next, an interrupted chapter waits at its position`() {
        assertThat(PlaybackRules.requeueWhenInterrupted(ep("a"))).isTrue()
        assertThat(PlaybackRules.requeueWhenInterrupted(book[0])).isFalse()
    }

    // ---- played chapters keep their files

    @Test fun `marking a chapter played keeps its file`() {
        val r = Lifecycle.markPlayed(book[0].copy(positionMs = 5_000), Instant.EPOCH)
        assertThat(r.deleteFile).isFalse()
        assertThat(r.episode.localPath).isEqualTo(book[0].localPath)
        assertThat(r.episode.downloadState).isEqualTo(DownloadState.LOCAL)
        assertThat(r.episode.isPlayed).isTrue()
        assertThat(r.episode.positionMs).isEqualTo(0)
    }

    @Test fun `marking a podcast episode played still deletes its download`() {
        val r = Lifecycle.markPlayed(ep("a", localPath = "/e/a.mp3"), Instant.EPOCH)
        assertThat(r.deleteFile).isTrue()
        assertThat(r.episode.localPath).isNull()
    }

    // ---- continue and progress

    @Test fun `continue picks the started chapter`() {
        val chapters = listOf(chapter(1, playState = PlayState.PLAYED), chapter(2, positionMs = 40_000), chapter(3))
        assertThat(Audiobook.continueChapter(chapters)?.chapterNumber).isEqualTo(2)
    }

    @Test fun `continue picks the chapter after the last played one`() {
        val chapters = listOf(chapter(1), chapter(2, playState = PlayState.PLAYED), chapter(3), chapter(4))
        assertThat(Audiobook.continueChapter(chapters)?.chapterNumber).isEqualTo(3)
    }

    @Test fun `continue starts a fresh book at chapter one and is empty for a finished book`() {
        assertThat(Audiobook.continueChapter(book)?.chapterNumber).isEqualTo(1)
        assertThat(Audiobook.continueChapter(book.map { it.copy(playState = PlayState.PLAYED) })).isNull()
    }

    @Test fun `progress counts played chapters and the position in started ones`() {
        val chapters = listOf(chapter(1, playState = PlayState.PLAYED), chapter(2, positionMs = 250_000), chapter(3), chapter(4))
        val p = Audiobook.progress(chapters)
        assertThat(p.playedCount).isEqualTo(1)
        assertThat(p.chapterCount).isEqualTo(4)
        assertThat(p.listenedMs).isEqualTo(1_250_000)
        assertThat(p.remainingMs).isEqualTo(2_750_000)
        assertThat(p.fraction).isWithin(0.001f).of(0.3125f)
        assertThat(p.started).isTrue()
        assertThat(p.finished).isFalse()
    }

    @Test fun `a book is finished when every chapter is played`() {
        val p = Audiobook.progress(book.map { it.copy(playState = PlayState.PLAYED) })
        assertThat(p.finished).isTrue()
        assertThat(p.fraction).isEqualTo(1f)
        assertThat(Audiobook.progress(book).started).isFalse()
    }

    // ---- library order

    private fun bookOf(
        title: String,
        series: String? = null,
        number: Double? = null,
    ) = Podcast(id = title, feedUrl = title, title = title, kind = PodcastKind.AUDIOBOOK, series = series, seriesNumber = number)

    @Test fun `new books are placed by series and number`() {
        val existing =
            listOf(
                bookOf("Twig im Dunkelwald", "Klippenland", 1.0),
                bookOf("Mitternacht über Sanktaphrax", "Klippenland", 3.0),
                bookOf("Zebra"),
            )
        assertThat(Audiobook.insertionIndex(existing, bookOf("Der Fluch des Himmelspiraten", "Klippenland", 2.0))).isEqualTo(1)
        assertThat(Audiobook.insertionIndex(existing, bookOf("Klippenland 10", "Klippenland", 10.0))).isEqualTo(2)
        assertThat(Audiobook.insertionIndex(existing, bookOf("Aardvark"))).isEqualTo(0)
        assertThat(Audiobook.insertionIndex(existing, bookOf("Zz"))).isEqualTo(3)
    }

    // ---- covers and files

    @Test fun `cover detection prefers cover, folder, front, then the only image`() {
        assertThat(Audiobook.coverFile(listOf("a.jpg", "Folder.JPG", "cover.png"))).isEqualTo("cover.png")
        assertThat(Audiobook.coverFile(listOf("a.jpg", "front.jpeg"))).isEqualTo("front.jpeg")
        assertThat(Audiobook.coverFile(listOf("scan.webp", "01.mp3"))).isEqualTo("scan.webp")
        assertThat(Audiobook.coverFile(listOf("a.jpg", "b.jpg"))).isNull()
        assertThat(Audiobook.coverFile(listOf("01.mp3"))).isNull()
    }

    @Test fun `supported audio formats`() {
        listOf("a.mp3", "a.M4B", "a.m4a", "a.aac", "a.ogg", "a.opus", "a.flac").forEach { assertThat(Audiobook.isAudio(it)).isTrue() }
        listOf("feed.xml", "cover.jpg", "a.wav", "podstash.json").forEach { assertThat(Audiobook.isAudio(it)).isFalse() }
    }

    @Test fun `book ids depend on title and author only`() {
        assertThat(StableIds.audiobookId("Twig ", "Paul Stewart")).isEqualTo(StableIds.audiobookId("twig", "paul stewart"))
        assertThat(StableIds.audiobookId("Twig", "A")).isNotEqualTo(StableIds.audiobookId("Twig", "B"))
    }
}
