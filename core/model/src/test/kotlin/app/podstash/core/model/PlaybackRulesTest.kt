package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class PlaybackRulesTest {
    @ParameterizedTest
    @CsvSource(
        "0,0",
        "9999,0",
        "10000,3000",
        "59999,3000",
        "60000,10000",
        "599999,10000",
        "600000,20000",
        "3599999,20000",
        "3600000,30000",
        "86400000,30000",
    )
    fun `rewind on resume grows with the pause and is capped`(
        paused: Long,
        rewind: Long,
    ) {
        assertThat(PlaybackRules.rewindOnResumeMs(paused)).isEqualTo(rewind)
    }

    @Test fun `remaining time plain`() {
        assertThat(PlaybackRules.remainingMs(1_000, 10_000, 2f, 3_000, adjusted = false)).isEqualTo(9_000)
    }

    @Test fun `remaining time adjusted for speed and outro`() {
        assertThat(PlaybackRules.remainingMs(1_000, 10_000, 2f, 3_000, adjusted = true)).isEqualTo(3_000)
    }

    @Test fun `remaining time never negative and zero for unknown duration`() {
        assertThat(PlaybackRules.remainingMs(20_000, 10_000, 1f, 0, adjusted = false)).isEqualTo(0)
        assertThat(PlaybackRules.remainingMs(9_000, 10_000, 1f, 3_000, adjusted = true)).isEqualTo(0)
        assertThat(PlaybackRules.remainingMs(1_000, 0, 1f, 0, adjusted = true)).isEqualTo(0)
    }

    @Test fun `autoplay picks the newest unplayed episode of the same podcast`() {
        val finished = ep("done", day(5))
        val pick =
            PlaybackRules.autoplayNext(
                finished,
                listOf(
                    finished,
                    ep("old", day(1)),
                    ep("newest", day(9)),
                    ep("played", day(10), playState = PlayState.PLAYED),
                    ep("other", day(11), podcastId = "p2"),
                ),
            )
        assertThat(pick?.id).isEqualTo("newest")
    }

    @Test fun `autoplay with nothing left`() {
        assertThat(PlaybackRules.autoplayNext(ep("a"), listOf(ep("a"), ep("b", playState = PlayState.PLAYED)))).isNull()
    }

    @Test fun `skip segments jump to their end`() {
        val segs = listOf(SkipSegment("e", 60_000, 90_000, SkipSegmentKind.AD, SkipSegmentSource.SERVER))
        assertThat(PlaybackRules.skipSegmentTarget(59_999, segs)).isNull()
        assertThat(PlaybackRules.skipSegmentTarget(60_000, segs)).isEqualTo(90_000)
        assertThat(PlaybackRules.skipSegmentTarget(89_900, segs)).isNull()
        assertThat(PlaybackRules.skipSegmentTarget(90_000, segs)).isNull()
    }

    @Nested
    inner class Sleep {
        @Test fun `timer expires at its end`() {
            val t = SleepTimer.start(15, nowMs = 0)
            assertThat(SleepTimer.tick(t, 899_999)).isNull()
            assertThat(SleepTimer.tick(t, 900_000)).isEqualTo(SleepTimer.Expired(900_000, 900_000))
        }

        @Test fun `resuming within 5 min restarts the timer when auto restart is on`() {
            val expired = SleepTimer.Expired(900_000, stoppedAtMs = 1_000_000)
            assertThat(SleepTimer.onResume(expired, 1_200_000, autoRestart = true)).isEqualTo(SleepTimer.Running(900_000, 2_100_000))
        }

        @Test fun `resuming later or with auto restart off turns the timer off`() {
            val expired = SleepTimer.Expired(900_000, stoppedAtMs = 0)
            assertThat(SleepTimer.onResume(expired, 300_001, autoRestart = true)).isEqualTo(SleepTimer.Off)
            assertThat(SleepTimer.onResume(expired, 1_000, autoRestart = false)).isEqualTo(SleepTimer.Off)
        }

        @Test fun `end of episode timer expires when the episode finishes and restarts as end of episode`() {
            val expired = SleepTimer.onEpisodeFinished(SleepTimer.EndOfEpisode, 5_000)
            assertThat(expired).isEqualTo(SleepTimer.Expired(null, 5_000))
            assertThat(SleepTimer.onResume(expired!!, 6_000, autoRestart = true)).isEqualTo(SleepTimer.EndOfEpisode)
            assertThat(SleepTimer.onEpisodeFinished(SleepTimer.Off, 5_000)).isNull()
        }

        @Test fun `shake restarts running and just-expired timers`() {
            assertThat(SleepTimer.onShake(SleepTimer.Running(600_000, 650_000), 600_000)).isEqualTo(SleepTimer.Running(600_000, 1_200_000))
            assertThat(SleepTimer.onShake(SleepTimer.Expired(600_000, 0), 60_000)).isEqualTo(SleepTimer.Running(600_000, 660_000))
            assertThat(SleepTimer.onShake(SleepTimer.Expired(600_000, 0), 600_000)).isEqualTo(SleepTimer.Expired(600_000, 0))
            assertThat(SleepTimer.onShake(SleepTimer.Off, 0)).isEqualTo(SleepTimer.Off)
        }

        @Test fun `resume without an expired timer changes nothing`() {
            assertThat(SleepTimer.onResume(SleepTimer.EndOfEpisode, 0, true)).isEqualTo(SleepTimer.EndOfEpisode)
        }
    }
}
