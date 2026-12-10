package app.podstash.core.model

/**
 * Per-podcast overrides (ARCHITECTURE.md §4.3). `null` = use the global default ("All podcasts").
 */
data class PlaybackOverrides(
    val speed: Float? = null,
    val trimSilence: TrimSilence? = null,
    val volumeBoost: Boolean? = null,
    val skipBackSec: Int? = null,
    val skipForwardSec: Int? = null,
    val autoDownload: Boolean? = null,
) {
    /** The effects sheet's "This podcast" scope: the podcast has its own speed / trim / boost. */
    val hasCustomEffects: Boolean get() = speed != null || trimSilence != null || volumeBoost != null
}

/** Global defaults for every overridable playback setting. */
data class PlaybackDefaults(
    val speed: Float = 1.0f,
    val trimSilence: TrimSilence = TrimSilence.MILD,
    val volumeBoost: Boolean = true,
    val skipBackSec: Int = 15,
    val skipForwardSec: Int = 45,
    val autoDownload: Boolean = true,
) {
    companion object {
        /** Settings → Audiobooks starts gentle (design/AUDIOBOOKS.md): 1.0×, no trimming, no boost, 15 s / 30 s. */
        val AUDIOBOOK =
            PlaybackDefaults(
                speed = 1.0f,
                trimSilence = TrimSilence.OFF,
                volumeBoost = false,
                skipBackSec = 15,
                skipForwardSec = 30,
                autoDownload = false,
            )
    }
}

/** Effective settings for one podcast after applying precedence: `override ?: global default`. */
data class EffectivePlayback(
    val speed: Float,
    val trimSilence: TrimSilence,
    val volumeBoost: Boolean,
    val skipBackSec: Int,
    val skipForwardSec: Int,
    val autoDownload: Boolean,
    val introSkipMs: Long,
    val outroSkipMs: Long,
)

object SettingsPrecedence {
    const val MIN_SPEED = 0.5f
    const val MAX_SPEED = 3.0f
    const val MIN_SKIP_SEC = 5
    const val MAX_SKIP_SEC = 120

    fun resolve(
        defaults: PlaybackDefaults,
        podcast: Podcast?,
    ): EffectivePlayback {
        val o = podcast?.overrides ?: PlaybackOverrides()
        return EffectivePlayback(
            speed = clampSpeed(o.speed ?: defaults.speed),
            trimSilence = o.trimSilence ?: defaults.trimSilence,
            volumeBoost = o.volumeBoost ?: defaults.volumeBoost,
            skipBackSec = clampSkip(o.skipBackSec ?: defaults.skipBackSec),
            skipForwardSec = clampSkip(o.skipForwardSec ?: defaults.skipForwardSec),
            autoDownload = o.autoDownload ?: defaults.autoDownload,
            introSkipMs = podcast?.introSkipMs?.coerceAtLeast(0) ?: 0,
            outroSkipMs = podcast?.outroSkipMs?.coerceAtLeast(0) ?: 0,
        )
    }

    /** 0.5×–3.0× in 0.1 steps (ARCHITECTURE.md §3). */
    fun clampSpeed(speed: Float): Float = (Math.round(speed.coerceIn(MIN_SPEED, MAX_SPEED) * 10f) / 10f)

    fun clampSkip(seconds: Int): Int = seconds.coerceIn(MIN_SKIP_SEC, MAX_SKIP_SEC)

    /**
     * Switching the effects sheet to "This podcast" pins the podcast to a copy of the current global effects;
     * switching back to "All podcasts" drops the podcast's own effects (Pocket Casts behaviour).
     */
    fun withEffectsScope(
        overrides: PlaybackOverrides,
        defaults: PlaybackDefaults,
        thisPodcast: Boolean,
    ): PlaybackOverrides =
        if (thisPodcast) {
            overrides.copy(
                speed = overrides.speed ?: defaults.speed,
                trimSilence = overrides.trimSilence ?: defaults.trimSilence,
                volumeBoost = overrides.volumeBoost ?: defaults.volumeBoost,
            )
        } else {
            overrides.copy(speed = null, trimSilence = null, volumeBoost = null)
        }
}

/** Every global setting (DataStore). Defaults mirror the prototype's initial state. */
data class GlobalSettings(
    val playback: PlaybackDefaults = PlaybackDefaults(),
    /** Separate defaults for audiobooks (Settings → Audiobooks); each book can override them like a podcast. */
    val audiobookPlayback: PlaybackDefaults = PlaybackDefaults.AUDIOBOOK,
    // Settings → General
    val rewindOnResume: Boolean = true,
    val autoplay: Boolean = true,
    val adjustedRemaining: Boolean = true,
    val keepScreenAwake: Boolean = false,
    val autoOpenPlayer: Boolean = false,
    val sleepAutoRestart: Boolean = true,
    val sleepShakeToRestart: Boolean = true,
    /** "The last N seconds count as finished" (ARCHITECTURE.md §4.4). */
    val finishThresholdSec: Int = 10,
    // Settings → Storage & data
    val streamIfNotDownloaded: Boolean = true,
    val warnStreamingOnMobile: Boolean = true,
    // Settings → Auto download
    val autoDownloadOnlyUnmetered: Boolean = true,
    val autoDownloadOnlyEnoughStorage: Boolean = true,
    // Settings → Auto add to Up Next
    val queueLimit: Int = 100,
    val queueLimitAction: QueueLimitAction = QueueLimitAction.STOP,
    // Library menu
    val librarySort: LibrarySort = LibrarySort.MANUAL,
    val libraryLayout: LibraryLayout = LibraryLayout.SMALL,
    val showUnplayedBadges: Boolean = true,
    // Discover: the architect listens mostly to US podcasts, so the US charts come first
    val chartStore: ChartStore = ChartStore.US,
    // Settings → Appearance
    val appearance: Appearance = Appearance(),
    val refreshIntervalMinutes: Int = 60,
) {
    /** The defaults a podcast or book falls back to: audiobooks never use the podcast defaults and vice versa. */
    fun defaultsFor(podcast: Podcast?): PlaybackDefaults = if (podcast?.isAudiobook == true) audiobookPlayback else playback

    /** Replaces the defaults that [podcast] falls back to. */
    fun withDefaultsFor(
        podcast: Podcast?,
        transform: (PlaybackDefaults) -> PlaybackDefaults,
    ): GlobalSettings =
        if (podcast?.isAudiobook == true) copy(audiobookPlayback = transform(audiobookPlayback)) else copy(playback = transform(playback))
}
