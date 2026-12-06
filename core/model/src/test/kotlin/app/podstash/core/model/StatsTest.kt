package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class StatsTest {
    private fun acc() = SessionAccumulator("e1", "p1", "Podcast", "Episode", day(1))

    @Test fun `1x without trimming saves nothing`() {
        val s = acc().apply { onPlayed(60_000, 0, 1.0f) }.build("s", day(1))
        assertThat(s.contentMs).isEqualTo(60_000)
        assertThat(s.listenedMs).isEqualTo(60_000)
        assertThat(s.savedBySpeedMs).isEqualTo(0)
        assertThat(s.savedBySilenceMs).isEqualTo(0)
        assertThat(s.totalSavedMs).isEqualTo(0)
    }

    @Test fun `speed saves time`() {
        val s = acc().apply { onPlayed(60_000, 0, 1.5f) }.build("s", day(1))
        assertThat(s.listenedMs).isEqualTo(40_000)
        assertThat(s.savedBySpeedMs).isEqualTo(20_000)
    }

    @Test fun `trimmed silence is saved time and not double-counted by speed`() {
        // 60 s of media, 6 s of it silence removed, at 1.2x: heard 54 s of media in 45 s
        val s = acc().apply { onPlayed(60_000, 6_000, 1.2f) }.build("s", day(1))
        assertThat(s.savedBySilenceMs).isEqualTo(6_000)
        assertThat(s.listenedMs).isEqualTo(45_000)
        assertThat(s.savedBySpeedMs).isEqualTo(9_000)
        assertThat(s.listenedMs + s.savedBySpeedMs + s.savedBySilenceMs).isEqualTo(s.contentMs)
    }

    @Test fun `slow speed saves negative time`() {
        val s = acc().apply { onPlayed(30_000, 0, 0.5f) }.build("s", day(1))
        assertThat(s.listenedMs).isEqualTo(60_000)
        assertThat(s.savedBySpeedMs).isEqualTo(-30_000)
    }

    @Test fun `silence larger than content is capped`() {
        val s = acc().apply { onPlayed(1_000, 5_000, 1f) }.build("s", day(1))
        assertThat(s.savedBySilenceMs).isEqualTo(1_000)
        assertThat(s.listenedMs).isEqualTo(0)
    }

    @Test fun `manual forward skips count, backward skips don't`() {
        val s =
            acc().apply {
                onManualSeek(0, 45_000)
                onManualSeek(45_000, 30_000)
                onManualSeek(30_000, 75_000)
            }.build("s", day(1))
        assertThat(s.skippedMs).isEqualTo(90_000)
    }

    @Test fun `auto skips count separately`() {
        val s =
            acc().apply {
                onAutoSkip(15_000)
                onAutoSkip(30_000)
                onAutoSkip(-1)
            }.build("s", day(1))
        assertThat(s.autoSkippedMs).isEqualTo(45_000)
        assertThat(s.skippedMs).isEqualTo(0)
    }

    @Test fun `empty accumulator`() {
        assertThat(acc().isEmpty).isTrue()
        assertThat(acc().apply { onPlayed(0, 0, 1f) }.isEmpty).isTrue()
        assertThat(acc().apply { onPlayed(500, 0, 1f) }.isEmpty).isFalse()
    }

    @Test fun `many small ticks add up without rounding drift`() {
        val a = acc()
        repeat(3_000) { a.onPlayed(1_000, 0, 1.3f) }
        val s = a.build("s", day(1))
        assertThat(s.contentMs).isEqualTo(3_000_000)
        assertThat(s.listenedMs).isEqualTo(Math.round(3_000_000 / 1.3))
    }

    private fun session(
        id: String,
        start: java.time.Instant,
        listened: Long,
        speedSaved: Long = 0,
        silence: Long = 0,
    ) = ListeningSession(id, "e", "p", "P", "E", start, start, listened, listened + speedSaved + silence, speedSaved, silence, 1_000, 500)

    @Test fun `rollup groups by local day and sums every field`() {
        val days =
            ListeningDay.rollup(
                listOf(session("1", day(1, 8), 1_000, 100, 10), session("2", day(1, 20), 2_000, 200, 20), session("3", day(3, 8), 5_000)),
                ZoneOffset.UTC,
            )
        assertThat(days).hasSize(2)
        assertThat(days[0]).isEqualTo(ListeningDay(LocalDate.of(2026, 11, 1), 3_000, 3_330, 300, 30, 2_000, 1_000, 2))
        assertThat(days[1].date).isEqualTo(LocalDate.of(2026, 11, 3))
    }

    @Test fun `rollup uses the local day of the session start`() {
        val days = ListeningDay.rollup(listOf(session("1", day(1, 23), 1_000)), ZoneId.of("Europe/Berlin"))
        assertThat(days.single().date).isEqualTo(LocalDate.of(2026, 11, 2))
    }

    @Test fun `summary totals and days listened`() {
        val sum =
            StatsSummary.of(
                listOf(
                    ListeningDay(
                        LocalDate.of(2026, 11, 1),
                        listenedMs = 1_000,
                        savedBySpeedMs = 100,
                        savedBySilenceMs = 10,
                        skippedMs = 5,
                        autoSkippedMs = 1,
                    ),
                    ListeningDay(LocalDate.of(2026, 11, 2), listenedMs = 0, skippedMs = 7),
                ),
            )
        assertThat(sum.listenedMs).isEqualTo(1_000)
        assertThat(sum.daysListened).isEqualTo(1)
        assertThat(sum.totalSavedMs).isEqualTo(100 + 10 + 12 + 1)
    }

    @Test fun `imported baselines add to every total but not to days listened`() {
        val imported =
            ImportedStats(
                "Pocket Casts",
                LocalDate.of(2026, 12, 6),
                listenedMs = 10_000,
                skippedMs = 1,
                savedBySpeedMs = 2,
                savedBySilenceMs = 3,
                autoSkippedMs = 4,
            )
        val sum = StatsSummary.of(listOf(ListeningDay(LocalDate.of(2026, 12, 7), listenedMs = 500)), listOf(imported))
        assertThat(sum.listenedMs).isEqualTo(10_500)
        assertThat(sum.totalSavedMs).isEqualTo(10)
        assertThat(sum.daysListened).isEqualTo(1)
    }

    @Test fun `negative speed savings don't reduce the total saved`() {
        val sum = StatsSummary.of(listOf(ListeningDay(LocalDate.of(2026, 11, 1), savedBySpeedMs = -500, savedBySilenceMs = 100)))
        assertThat(sum.totalSavedMs).isEqualTo(100)
    }

    @Test fun `heat levels`() {
        assertThat(heatLevel(0, 100)).isEqualTo(0)
        assertThat(heatLevel(10, 0)).isEqualTo(0)
        assertThat(heatLevel(1, 100)).isEqualTo(1)
        assertThat(heatLevel(40, 100)).isEqualTo(2)
        assertThat(heatLevel(70, 100)).isEqualTo(3)
        assertThat(heatLevel(100, 100)).isEqualTo(4)
        assertThat(heatLevel(500, 100)).isEqualTo(4)
    }

    @Test fun `audiobook listening counts in every total and is split out`() {
        val pod = SessionAccumulator("e1", "p1", "Podcast", "Episode", day(1)).apply { onPlayed(600_000, 0, 1.0f) }.build("s1", day(1))
        val book =
            SessionAccumulator("c1", "b1", "Book", "Kapitel 01", day(1, hour = 20), audiobook = true)
                .apply { onPlayed(1_200_000, 0, 1.5f) }
                .build("s2", day(1, hour = 21))
        assertThat(book.audiobook).isTrue()
        assertThat(pod.audiobook).isFalse()
        val days = ListeningDay.rollup(listOf(pod, book), ZoneOffset.UTC)
        assertThat(days).hasSize(1)
        assertThat(days[0].listenedMs).isEqualTo(600_000 + 800_000)
        assertThat(days[0].audiobookListenedMs).isEqualTo(800_000)
        val sum = StatsSummary.of(days, listOf(ImportedStats("Pocket Casts", LocalDate.of(2026, 12, 6), listenedMs = 5_000)))
        assertThat(sum.listenedMs).isEqualTo(1_405_000)
        assertThat(sum.audiobookListenedMs).isEqualTo(800_000)
        // time saved by speed counts for books too
        assertThat(sum.savedBySpeedMs).isEqualTo(400_000)
    }
}
