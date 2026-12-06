package app.podstash.core.playback

import app.podstash.core.model.EffectivePlayback
import app.podstash.core.model.EpisodeItem
import app.podstash.core.model.PlaybackDefaults
import app.podstash.core.model.Podcast
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.model.SleepTimer

/** Everything the UI shows about playback. Position is sampled every 500 ms while playing. */
data class NowPlaying(
    val item: EpisodeItem? = null,
    val podcast: Podcast? = null,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val effective: EffectivePlayback = SettingsPrecedence.resolve(PlaybackDefaults(), null),
    val sleepTimer: SleepTimer = SleepTimer.Off,
    val streaming: Boolean = false,
    val error: String? = null,
) {
    val episodeId: String? get() = item?.episode?.id

    /** An audiobook chapter is playing ("End of chapter", "This book"). */
    val isAudiobook: Boolean get() = item?.episode?.isChapter == true
}

sealed interface PlayResult {
    data object Started : PlayResult

    /** Not downloaded, on a metered network, and "Warn on mobile data" is on: ask first, then call play(confirmMetered = true). */
    data object NeedsMeteredConfirmation : PlayResult

    /** Not downloaded and streaming is off: a download was queued instead. */
    data object DownloadQueued : PlayResult

    data class Failed(
        val reason: String,
    ) : PlayResult
}

/** One-off events for the UI (toasts). */
sealed interface PlaybackEvent {
    data class Finished(
        val title: String,
        val next: String?,
        val autoplay: Boolean,
        /** A book continued with its next chapter. */
        val nextChapter: Boolean = false,
    ) : PlaybackEvent

    data class IntroSkipped(
        val seconds: Int,
    ) : PlaybackEvent

    data class Message(
        val text: String,
    ) : PlaybackEvent
}
