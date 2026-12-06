package app.podstash.core.playback

import app.podstash.core.model.SkipSegment
import app.podstash.core.model.SkipSegmentKind
import app.podstash.core.model.SkipSegmentSource
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class PlaybackTrackerTest {
    private val t0 = Instant.parse("2026-12-06T10:00:00Z")
    private val dur = 600_000L

    private fun tracker(
        outro: Long = 0,
        segments: List<SkipSegment> = emptyList(),
        start: Long = 0,
    ) = PlaybackTracker(10_000).apply {
        startEpisode(PlaybackTracker.Meta("e1", "p1", "Podcast", "Episode", dur, outro, segments), start, 0)
        onPlay(t0)
    }

    @Test fun `normal listening at 1x logs content and wall time`() {
        val tr = tracker()
        var pos = 0L
        repeat(120) {
            pos += 500
            tr.onTick(pos, playing = true, speed = 1f, silenceTotalMs = 0, nowMs = pos)
        }
        val s = tr.closeSession(t0.plusSeconds(60))!!
        assertThat(s.contentMs).isEqualTo(60_000)
        assertThat(s.listenedMs).isEqualTo(60_000)
        assertThat(s.savedBySpeedMs).isEqualTo(0)
        assertThat(tr.closeSession(t0)).isNull()
    }

    @Test fun `speed and trimmed silence are logged`() {
        val tr = tracker()
        // media advances 1500 ms per 1 s tick at 1.5x; 100 ms of it is trimmed silence
        var pos = 0L
        var silence = 0L
        repeat(10) {
            pos += 1_500
            silence += 100
            tr.onTick(pos, true, 1.5f, silence, pos)
        }
        val s = tr.closeSession(t0)!!
        assertThat(s.contentMs).isEqualTo(15_000)
        assertThat(s.savedBySilenceMs).isEqualTo(1_000)
        assertThat(s.listenedMs).isEqualTo(Math.round(14_000 / 1.5))
        assertThat(s.savedBySpeedMs).isEqualTo(14_000 - Math.round(14_000 / 1.5))
    }

    @Test fun `seeks are not counted as listening`() {
        val tr = tracker()
        tr.onTick(1_000, true, 1f, 0, 1_000)
        tr.onManualSeek(1_000, 46_000, 1_100)
        tr.onTick(46_500, true, 1f, 0, 1_600)
        val s = tr.closeSession(t0)!!
        assertThat(s.contentMs).isEqualTo(1_500)
        assertThat(s.skippedMs).isEqualTo(45_000)
    }

    @Test fun `unexplained jumps and paused ticks are ignored`() {
        val tr = tracker()
        tr.onTick(500, true, 1f, 0, 500)
        tr.onTick(300_000, true, 1f, 0, 1_000)
        tr.onTick(300_500, false, 1f, 0, 1_500)
        assertThat(tr.closeSession(t0)!!.contentMs).isEqualTo(500)
    }

    @Test fun `scrubbing to the end finishes after the grace period while paused`() {
        val tr = tracker()
        tr.onManualSeek(10_000, dur - 3_000, 0)
        assertThat(tr.onTick(dur - 3_000, false, 1f, 0, 1_000).finish).isFalse()
        assertThat(tr.onTick(dur - 3_000, false, 1f, 0, 1_600).finish).isTrue()
    }

    @Test fun `outro skip finishes early and is logged as auto skip`() {
        val tr = tracker(outro = 30_000, start = dur - 31_000)
        assertThat(tr.onTick(dur - 30_500, true, 1f, 0, 500).finish).isFalse()
        assertThat(tr.onTick(dur - 30_000, true, 1f, 0, 1_000).finish).isTrue()
        assertThat(tr.closeSession(t0)!!.autoSkippedMs).isEqualTo(30_000)
    }

    @Test fun `intro skip is logged as auto skip`() {
        val tr = tracker()
        tr.onAutoSkip(0, 15_000)
        tr.onTick(15_500, true, 1f, 0, 500)
        val s = tr.closeSession(t0)!!
        assertThat(s.autoSkippedMs).isEqualTo(15_000)
        assertThat(s.contentMs).isEqualTo(500)
    }

    @Test fun `skip segments jump to their end`() {
        val seg = SkipSegment("e1", 60_000, 90_000, SkipSegmentKind.AD, SkipSegmentSource.SERVER)
        val tr = tracker(segments = listOf(seg), start = 59_500)
        assertThat(tr.onTick(60_000, true, 1f, 0, 500).autoSeekTo).isEqualTo(90_000)
        tr.onTick(90_500, true, 1f, 0, 1_000)
        val s = tr.closeSession(t0)!!
        assertThat(s.autoSkippedMs).isEqualTo(30_000)
        assertThat(s.contentMs).isEqualTo(1_000)
    }

    @Test fun `skips while paused are logged`() {
        val tr = tracker()
        tr.closeSession(t0)
        tr.onManualSeek(1_000, 46_000, 5_000)
        assertThat(tr.closeSession(t0.plusSeconds(5))!!.skippedMs).isEqualTo(45_000)
    }

    @Test fun `ended finishes once`() {
        val tr = tracker()
        assertThat(tr.onEnded()).isTrue()
        assertThat(tr.onEnded()).isFalse()
    }

    @Test fun `silence counter reset by the pipeline does not produce negative values`() {
        val tr = tracker()
        tr.onTick(1_000, true, 1f, 5_000, 1_000)
        tr.onTick(2_000, true, 1f, 100, 2_000)
        assertThat(tr.closeSession(t0)!!.savedBySilenceMs).isAtMost(1_000)
    }

    @Test fun `audiobook chapters log audiobook sessions`() {
        val tr =
            PlaybackTracker(10_000).apply {
                startEpisode(PlaybackTracker.Meta("c1", "b1", "Book", "Kapitel 01", dur, 0, audiobook = true), 0, 0)
                onPlay(t0)
            }
        tr.onTick(500, playing = true, speed = 1f, silenceTotalMs = 0, nowMs = 500)
        assertThat(tr.closeSession(t0.plusSeconds(1))!!.audiobook).isTrue()
        assertThat(tracker().apply { onTick(500, true, 1f, 0, 500) }.closeSession(t0)!!.audiobook).isFalse()
    }
}
