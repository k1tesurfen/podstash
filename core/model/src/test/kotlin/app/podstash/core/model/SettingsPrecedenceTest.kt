package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class SettingsPrecedenceTest {
    private val defaults =
        PlaybackDefaults(
            speed = 1.0f,
            trimSilence = TrimSilence.MILD,
            volumeBoost = true,
            skipBackSec = 15,
            skipForwardSec = 45,
            autoDownload = true,
        )

    @Test fun `no podcast uses the global defaults`() {
        val e = SettingsPrecedence.resolve(defaults, null)
        assertThat(e).isEqualTo(EffectivePlayback(1.0f, TrimSilence.MILD, true, 15, 45, true, 0, 0))
    }

    @Test fun `podcast without overrides uses the global defaults`() {
        val e = SettingsPrecedence.resolve(defaults, podcast())
        assertThat(e.speed).isEqualTo(1.0f)
        assertThat(e.skipForwardSec).isEqualTo(45)
    }

    @Test fun `every override wins over the default`() {
        val o =
            PlaybackOverrides(
                speed = 1.5f,
                trimSilence = TrimSilence.MAX,
                volumeBoost = false,
                skipBackSec = 10,
                skipForwardSec = 30,
                autoDownload = false,
            )
        val e = SettingsPrecedence.resolve(defaults, podcast(overrides = o, intro = 15_000, outro = 30_000))
        assertThat(e).isEqualTo(EffectivePlayback(1.5f, TrimSilence.MAX, false, 10, 30, false, 15_000, 30_000))
    }

    @Test fun `partial overrides only replace what is set`() {
        val e =
            SettingsPrecedence.resolve(
                defaults,
                podcast(overrides = PlaybackOverrides(skipBackSec = 15, skipForwardSec = 45, speed = 1.1f)),
            )
        assertThat(e.speed).isEqualTo(1.1f)
        assertThat(e.trimSilence).isEqualTo(TrimSilence.MILD)
        assertThat(e.volumeBoost).isTrue()
    }

    @Test fun `trim silence OFF override beats a global level`() {
        assertThat(SettingsPrecedence.resolve(defaults, podcast(overrides = PlaybackOverrides(trimSilence = TrimSilence.OFF))).trimSilence)
            .isEqualTo(TrimSilence.OFF)
    }

    @Test fun `speed is clamped to 0_5 - 3_0 and rounded to 0_1 steps`() {
        assertThat(SettingsPrecedence.clampSpeed(0.2f)).isEqualTo(0.5f)
        assertThat(SettingsPrecedence.clampSpeed(9f)).isEqualTo(3.0f)
        assertThat(SettingsPrecedence.clampSpeed(1.149f)).isEqualTo(1.1f)
        assertThat(SettingsPrecedence.clampSpeed(1.0f + 0.1f + 0.1f)).isEqualTo(1.2f)
    }

    @Test fun `skip seconds are clamped`() {
        assertThat(SettingsPrecedence.clampSkip(1)).isEqualTo(5)
        assertThat(SettingsPrecedence.clampSkip(500)).isEqualTo(120)
        assertThat(SettingsPrecedence.resolve(defaults, podcast(overrides = PlaybackOverrides(skipBackSec = 0))).skipBackSec).isEqualTo(5)
    }

    @Test fun `negative intro or outro is treated as zero`() {
        val e = SettingsPrecedence.resolve(defaults, podcast(intro = -5, outro = -1))
        assertThat(e.introSkipMs).isEqualTo(0)
        assertThat(e.outroSkipMs).isEqualTo(0)
    }

    @Test fun `switching effects to this podcast copies the global effects`() {
        val o = SettingsPrecedence.withEffectsScope(PlaybackOverrides(skipBackSec = 10), defaults, thisPodcast = true)
        assertThat(o).isEqualTo(PlaybackOverrides(speed = 1.0f, trimSilence = TrimSilence.MILD, volumeBoost = true, skipBackSec = 10))
        assertThat(o.hasCustomEffects).isTrue()
    }

    @Test fun `switching effects to this podcast keeps existing custom effects`() {
        val o = SettingsPrecedence.withEffectsScope(PlaybackOverrides(speed = 1.4f), defaults, thisPodcast = true)
        assertThat(o.speed).isEqualTo(1.4f)
    }

    @Test fun `switching effects back to all podcasts drops only the effects`() {
        val o =
            SettingsPrecedence.withEffectsScope(
                PlaybackOverrides(
                    speed = 1.4f,
                    trimSilence = TrimSilence.MAX,
                    volumeBoost = false,
                    skipForwardSec = 30,
                    autoDownload = false,
                ),
                defaults,
                thisPodcast = false,
            )
        assertThat(o).isEqualTo(PlaybackOverrides(skipForwardSec = 30, autoDownload = false))
        assertThat(o.hasCustomEffects).isFalse()
    }
}
