package app.podstash.core.model

import kotlin.math.roundToLong

/** Small playback behaviours from Settings → General (ARCHITECTURE.md §4.3). */
object PlaybackRules {
    /**
     * Rewind on resume: the longer the pause, the bigger the rewind, capped at 30 s.
     * < 10 s: none · < 1 min: 3 s · < 10 min: 10 s · < 1 h: 20 s · longer: 30 s.
     */
    fun rewindOnResumeMs(pausedForMs: Long): Long =
        when {
            pausedForMs < 10_000 -> 0
            pausedForMs < 60_000 -> 3_000
            pausedForMs < 600_000 -> 10_000
            pausedForMs < 3_600_000 -> 20_000
            else -> 30_000
        }

    /**
     * Remaining time shown in the player. With "speed-adjusted remaining time" on, it accounts for the speed
     * and the outro skip; otherwise it's plain `duration − position`.
     */
    fun remainingMs(
        positionMs: Long,
        durationMs: Long,
        speed: Float,
        outroSkipMs: Long,
        adjusted: Boolean,
    ): Long {
        if (durationMs <= 0) return 0
        if (!adjusted) return (durationMs - positionMs).coerceAtLeast(0)
        val left = (durationMs - positionMs - outroSkipMs.coerceAtLeast(0)).coerceAtLeast(0)
        return (left / speed.coerceAtLeast(0.1f).toDouble()).roundToLong()
    }

    /**
     * Autoplay when Up Next is empty: the newest unplayed episode of the same podcast that isn't [finished].
     */
    fun autoplayNext(
        finished: Episode,
        candidates: List<Episode>,
    ): Episode? =
        candidates
            .filter { it.podcastId == finished.podcastId && it.id != finished.id && !it.isPlayed }
            .maxByOrNull { it.publishedAt }

    /** What starts after an episode or chapter finished. */
    sealed interface Next {
        val episodeId: String?

        /** The book's next chapter (never via Up Next). */
        data class Chapter(
            override val episodeId: String,
        ) : Next

        /** The first Up Next item (it is taken off the queue). */
        data class Queue(
            override val episodeId: String,
        ) : Next

        /** Autoplay from the same podcast because Up Next is empty. */
        data class Autoplay(
            override val episodeId: String,
        ) : Next

        data object Nothing : Next {
            override val episodeId: String? = null
        }
    }

    /**
     * After [finished]: a book continues with its next chapter regardless of Up Next; after the last chapter (and after
     * any podcast episode) Up Next continues; when Up Next is empty, autoplay picks from the same podcast. Books don't
     * autoplay: their chapters only play in order.
     */
    fun afterFinish(
        finished: Episode,
        bookChapters: List<Episode>,
        queueHead: String?,
        autoplay: Boolean,
        podcastEpisodes: List<Episode>,
    ): Next {
        if (finished.isChapter) Audiobook.nextChapter(finished, bookChapters)?.let { return Next.Chapter(it.id) }
        if (queueHead != null) return Next.Queue(queueHead)
        if (!autoplay || finished.isChapter) return Next.Nothing
        return autoplayNext(finished, podcastEpisodes)?.let { Next.Autoplay(it.id) } ?: Next.Nothing
    }

    /**
     * Starting something else while [current] plays: an interrupted episode goes back to the top of Up Next; a book
     * simply waits at its position (chapters are never added to Up Next).
     */
    fun requeueWhenInterrupted(current: Episode): Boolean = !current.isPlayed && !current.isChapter

    /**
     * Skip segments (v2 ad detection, already honoured in v1): if [positionMs] is inside a segment,
     * returns the position to jump to (the segment end), else null.
     */
    fun skipSegmentTarget(
        positionMs: Long,
        segments: List<SkipSegment>,
    ): Long? = segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs - 250 }?.endMs
}

/** Sleep timer state machine (Settings → General → Sleep timer; design round 2). */
sealed interface SleepTimer {
    data object Off : SleepTimer

    data class Running(
        val durationMs: Long,
        val endsAtMs: Long,
    ) : SleepTimer

    data object EndOfEpisode : SleepTimer

    /** Playback was stopped by the timer at [stoppedAtMs]; resuming within [AUTO_RESTART_WINDOW_MS] restarts it. */
    data class Expired(
        val durationMs: Long?,
        val stoppedAtMs: Long,
    ) : SleepTimer

    companion object {
        const val AUTO_RESTART_WINDOW_MS = 5 * 60_000L
        val PRESETS_MIN = listOf(5, 15, 30, 45, 60)

        fun start(
            minutes: Int,
            nowMs: Long,
        ): Running = Running(minutes * 60_000L, nowMs + minutes * 60_000L)

        /** The user resumed playback. With auto restart on and within 5 min of expiry, the timer starts again. */
        fun onResume(
            timer: SleepTimer,
            nowMs: Long,
            autoRestart: Boolean,
        ): SleepTimer =
            when {
                timer !is Expired -> timer
                !autoRestart || nowMs - timer.stoppedAtMs > AUTO_RESTART_WINDOW_MS -> Off
                timer.durationMs == null -> EndOfEpisode
                else -> Running(timer.durationMs, nowMs + timer.durationMs)
            }

        /** Shake to restart: restarts a running or just-expired timer with its original length. */
        fun onShake(
            timer: SleepTimer,
            nowMs: Long,
        ): SleepTimer =
            when (timer) {
                is Running -> {
                    timer.copy(endsAtMs = nowMs + timer.durationMs)
                }

                is Expired -> {
                    if (nowMs - timer.stoppedAtMs <= AUTO_RESTART_WINDOW_MS && timer.durationMs != null) {
                        Running(timer.durationMs, nowMs + timer.durationMs)
                    } else {
                        timer
                    }
                }

                else -> {
                    timer
                }
            }

        /** Should playback stop now? Returns the expired state if so. */
        fun tick(
            timer: SleepTimer,
            nowMs: Long,
        ): Expired? = (timer as? Running)?.takeIf { nowMs >= it.endsAtMs }?.let { Expired(it.durationMs, nowMs) }

        fun onEpisodeFinished(
            timer: SleepTimer,
            nowMs: Long,
        ): Expired? = if (timer is EndOfEpisode) Expired(null, nowMs) else null
    }
}
