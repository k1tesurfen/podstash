package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class FinishRuleTest {
    private val dur = 3_413_000L

    @Nested
    inner class Pure {
        @Test fun `play-through finishes at the end without outro skip`() {
            assertThat(FinishRule.playThroughFinishAt(dur, 0)).isEqualTo(dur)
            assertThat(FinishRule.hasPlayedThrough(dur - 1, dur, 0)).isFalse()
            assertThat(FinishRule.hasPlayedThrough(dur, dur, 0)).isTrue()
        }

        @Test fun `play-through finishes at duration minus outro`() {
            assertThat(FinishRule.playThroughFinishAt(dur, 30_000)).isEqualTo(dur - 30_000)
            assertThat(FinishRule.hasPlayedThrough(dur - 30_000, dur, 30_000)).isTrue()
            assertThat(FinishRule.hasPlayedThrough(dur - 30_001, dur, 30_000)).isFalse()
        }

        @Test fun `the last 10 s are not cut off while playing through`() {
            assertThat(FinishRule.hasPlayedThrough(dur - 5_000, dur, 0)).isFalse()
        }

        @Test fun `seek zone is the last 10 s by default`() {
            assertThat(FinishRule.seekFinishZoneStart(dur, 0)).isEqualTo(dur - 10_000)
            assertThat(FinishRule.isInSeekFinishZone(dur - 10_000, dur, 0)).isTrue()
            assertThat(FinishRule.isInSeekFinishZone(dur - 10_001, dur, 0)).isFalse()
        }

        @Test fun `seek zone grows with a longer outro`() {
            assertThat(FinishRule.seekFinishZoneStart(dur, 45_000)).isEqualTo(dur - 45_000)
        }

        @Test fun `seek zone respects a configured threshold`() {
            assertThat(FinishRule.seekFinishZoneStart(dur, 0, thresholdMs = 30_000)).isEqualTo(dur - 30_000)
        }

        @Test fun `unknown duration never finishes by position`() {
            assertThat(FinishRule.playThroughFinishAt(0, 0)).isNull()
            assertThat(FinishRule.isInSeekFinishZone(1_000_000, 0, 0)).isFalse()
            assertThat(FinishRule.hasPlayedThrough(1_000_000, -1, 0)).isFalse()
        }

        @Test fun `episode shorter than the threshold is entirely in the zone`() {
            assertThat(FinishRule.seekFinishZoneStart(5_000, 0)).isEqualTo(0)
        }
    }

    @Nested
    inner class Detector {
        private val d = FinishDetector()

        @Test fun `scrubbing to the end while paused finishes after the grace period`() {
            assertThat(d.onSeek(dur - 2_000, dur, 0, nowMs = 0)).isFalse()
            assertThat(d.onTick(dur - 2_000, dur, 0, playing = false, nowMs = 1_000)).isFalse()
            assertThat(d.onTick(dur - 2_000, dur, 0, playing = false, nowMs = 1_500)).isTrue()
        }

        @Test fun `scrubbing to the end while playing finishes on the next tick`() {
            d.onSeek(dur - 9_000, dur, 0, nowMs = 0)
            assertThat(d.onTick(dur - 8_800, dur, 0, playing = true, nowMs = 200)).isTrue()
        }

        @Test fun `scrubbing back out of the zone within the grace period cancels`() {
            d.onSeek(dur - 2_000, dur, 0, nowMs = 0)
            d.onSeek(dur - 60_000, dur, 0, nowMs = 800)
            assertThat(d.onTick(dur - 60_000, dur, 0, playing = false, nowMs = 5_000)).isFalse()
        }

        @Test fun `scrubbing into the outro zone finishes`() {
            d.onSeek(dur - 40_000, dur, 45_000, nowMs = 0)
            assertThat(d.onTick(dur - 40_000, dur, 45_000, playing = true, nowMs = 100)).isTrue()
        }

        @Test fun `playing into the last 10 s without seeking does not finish early`() {
            assertThat(d.onTick(dur - 9_000, dur, 0, playing = true, nowMs = 0)).isFalse()
            assertThat(d.onTick(dur, dur, 0, playing = true, nowMs = 9_000)).isTrue()
        }

        @Test fun `playing into the outro finishes`() {
            assertThat(d.onTick(dur - 30_000, dur, 30_000, playing = true, nowMs = 0)).isTrue()
        }

        @Test fun `finishes only once until reset`() {
            assertThat(d.onEnded()).isTrue()
            assertThat(d.onEnded()).isFalse()
            assertThat(d.onTick(dur, dur, 0, playing = true, nowMs = 0)).isFalse()
            d.reset()
            assertThat(d.onTick(dur, dur, 0, playing = true, nowMs = 0)).isTrue()
        }

        @Test fun `a seek outside the zone disarms a pending finish`() {
            d.onSeek(dur - 1_000, dur, 0, nowMs = 0)
            d.onSeek(1_000, dur, 0, nowMs = 100)
            assertThat(d.onTick(1_000, dur, 0, playing = false, nowMs = 10_000)).isFalse()
        }

        @Test fun `unknown duration only finishes on ended`() {
            d.onSeek(999_999, 0, 0, nowMs = 0)
            assertThat(d.onTick(999_999, 0, 0, playing = true, nowMs = 10_000)).isFalse()
            assertThat(d.onEnded()).isTrue()
        }
    }
}
