package app.podstash

import app.podstash.core.model.AutoQueueMode
import app.podstash.core.model.DownloadState
import app.podstash.core.model.EffectivePlayback
import app.podstash.core.model.Episode
import app.podstash.core.model.EpisodeItem
import app.podstash.core.model.LibraryItem
import app.podstash.core.model.ListeningDay
import app.podstash.core.model.PlayState
import app.podstash.core.model.PlaybackOverrides
import app.podstash.core.model.Podcast
import app.podstash.core.model.StatsSummary
import app.podstash.core.model.TrimSilence
import app.podstash.core.playback.NowPlaying
import app.podstash.ui.profile.StatsState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Made-up sample data for screen screenshots (no real podcasts, no personal data). */
object ScreenFixtures {
    val today: LocalDate = LocalDate.of(2026, 12, 6)
    private val now: Instant = today.atTime(10, 0).toInstant(ZoneOffset.UTC)

    private val shows =
        listOf(
            "Morning Briefing" to 212f,
            "History Hour" to 340f,
            "Code Talk" to 196f,
            "The Long Read" to 30f,
            "Science Weekly" to 178f,
            "Comedy Club" to 52f,
            "True Crime Files" to 14f,
            "Design Matters" to 56f,
            "Health Lab" to 208f,
            "Kids Stories" to 44f,
            "Space Cast" to 232f,
            "World Report" to 2f,
        )

    val podcasts: List<Podcast> =
        shows.mapIndexed { i, (title, hue) ->
            Podcast(
                id = "p$i",
                feedUrl = "https://example.com/$i.xml",
                title = title,
                author = "Example Studios",
                description = "$title: a placeholder description of the show. Hosts, topics and the general vibe go here.",
                websiteUrl = "https://example.com",
                category = listOf("News", "History", "Technology", "Society & Culture")[i % 4],
                artHue = hue,
                autoQueueMode = listOf(AutoQueueMode.TOP, AutoQueueMode.BOTTOM, AutoQueueMode.OFF)[i % 3],
                sortIndex = i,
                introSkipMs = if (i == 0) 15_000 else 0,
                overrides =
                    if (i ==
                        2
                    ) {
                        PlaybackOverrides(
                            speed = 1.1f,
                            trimSilence = TrimSilence.MILD,
                            volumeBoost = true,
                            skipBackSec = 15,
                            skipForwardSec = 45,
                        )
                    } else {
                        PlaybackOverrides()
                    },
            )
        }

    val library: List<LibraryItem> =
        podcasts.mapIndexed { i, p ->
            LibraryItem(
                p,
                listOf(2, 1, 0, 99, 1, 0, 6, 99, 3, 0, 2, 140)[i],
                now.minusSeconds(i * 86_400L),
            )
        }

    private val titles =
        listOf(
            "The one where everything went wrong",
            "A short history of almost nothing",
            "Listener questions, part two",
            "Behind the scenes",
            "The long road back",
            "What we got wrong",
            "An unexpected visitor",
            "Numbers that lie",
        )

    fun episodes(podcastId: String = "p0"): List<Episode> =
        titles.mapIndexed { i, t ->
            Episode(
                id = "$podcastId-e$i",
                podcastId = podcastId,
                guid = "g$i",
                title = "${120 - i}: $t",
                publishedAt = now.minusSeconds((4 + i * 7) * 86_400L),
                durationMs = (900_000L + (i * 731_000L) % 3_000_000L),
                audioUrl = "https://example.com/$i.mp3",
                playState = if (i >= 4) PlayState.PLAYED else PlayState.NEW,
                downloadState = if (i < 4) DownloadState.DOWNLOADED else DownloadState.NONE,
                localPath = if (i < 4) "/files/$i.mp3" else null,
            )
        }

    fun item(
        e: Episode,
        p: Podcast = podcasts.first { it.id == e.podcastId },
    ) = EpisodeItem(e, p.title, null, p.artHue)

    val queue: List<EpisodeItem> = podcasts.take(8).map { p -> item(episodes(p.id).first(), p) }

    val nowPlaying: NowPlaying =
        run {
            val p = podcasts[2]
            val e =
                episodes(
                    p.id,
                ).first().copy(title = "148: Cypher Doubles and Sticker Troubles", durationMs = 3_413_000, positionMs = 1_075_000)
            NowPlaying(
                item = item(e, p),
                podcast = p,
                playing = false,
                positionMs = 1_075_000,
                durationMs = 3_413_000,
                effective = EffectivePlayback(1.1f, TrimSilence.MILD, true, 15, 45, true, 0, 0),
            )
        }

    val stats: StatsState =
        run {
            val days =
                (0 until 140).mapNotNull { d ->
                    val level = ((Math.sin(d * 12.9898) * 43_758.5453) % 1).let { kotlin.math.abs(it) }
                    if (level <
                        0.25
                    ) {
                        null
                    } else {
                        ListeningDay(
                            today.minusDays(d.toLong()),
                            listenedMs = (level * 7_200_000).toLong(),
                            savedBySpeedMs = 400_000,
                            savedBySilenceMs = 90_000,
                            skippedMs = 60_000,
                            autoSkippedMs = 15_000,
                            sessionCount = 2,
                        )
                    }
                }
            StatsState(StatsSummary.of(days), days.associateBy { it.date }, podcasts.size)
        }

    // ---- audiobooks (made up)

    private val bookTitles =
        listOf(
            Triple("The Lighthouse Keeper", "Harbour Tales", 1.0),
            Triple("Storm over Saltmarsh", "Harbour Tales", 2.0),
            Triple("The Last Ferry", "Harbour Tales", 3.0),
            Triple("A Field Guide to Clouds", null, null),
        )

    val books: List<Podcast> =
        bookTitles.mapIndexed { i, (title, series, n) ->
            Podcast(
                id = "b$i",
                feedUrl = "podstash-audiobook:b$i",
                title = title,
                author = "Jane Example",
                narrator = "Sam Reader",
                description = "$title: a placeholder blurb about the book. Where it starts, who's in it and why it's worth the time.",
                artHue = listOf(28f, 200f, 260f, 150f)[i],
                kind = app.podstash.core.model.PodcastKind.AUDIOBOOK,
                series = series,
                seriesNumber = n,
                year = 2003 + i,
                sortIndex = i,
            )
        }

    fun chapters(
        bookId: String = "b0",
        played: Int = 3,
        positionInNext: Long = 640_000,
    ): List<Episode> =
        (1..13).map { n ->
            Episode(
                id = "$bookId-c$n",
                podcastId = bookId,
                guid = "$n.mp3",
                title = "Chapter %02d".format(n),
                publishedAt = now.plusMillis(n.toLong()),
                durationMs = 1_100_000L + (n * 97_000L) % 600_000L,
                audioUrl = "file:///books/$bookId/$n.mp3",
                playState =
                    if (n <=
                        played
                    ) {
                        PlayState.PLAYED
                    } else if (n == played + 1 && positionInNext > 0) {
                        PlayState.IN_PROGRESS
                    } else {
                        PlayState.NEW
                    },
                positionMs = if (n == played + 1) positionInNext else 0,
                downloadState = DownloadState.LOCAL,
                localPath = "/books/$bookId/$n.mp3",
                chapterNumber = n,
            )
        }

    val bookLibrary: List<LibraryItem> =
        books.mapIndexed { i, b ->
            val ch =
                when (i) {
                    0 -> chapters(b.id, played = 13, positionInNext = 0)
                    1 -> chapters(b.id, played = 3)
                    else -> chapters(b.id, played = 0, positionInNext = 0)
                }
            LibraryItem(b, ch.count { !it.isPlayed }, now, app.podstash.core.model.Audiobook.progress(ch))
        }
}
