package app.podstash.core.model

/**
 * When does an episode count as finished? (ARCHITECTURE.md §4.4)
 *
 * - **Playing through:** at the end, or at `duration − outroSkip` when the podcast skips outros.
 * - **Seeking:** moving the position into the last `max(threshold, outroSkip)` finishes it, as long as the
 *   position stays there for [SEEK_GRACE_MS] or playback continues from there. This makes "drag the
 *   lock-screen scrubber to the end" a quick way to finish an episode.
 */
object FinishRule {
    const val DEFAULT_THRESHOLD_MS = 10_000L
    const val SEEK_GRACE_MS = 1_500L

    /** Position at which normal playback finishes the episode, or null when the duration is unknown. */
    fun playThroughFinishAt(
        durationMs: Long,
        outroSkipMs: Long,
    ): Long? = if (durationMs <= 0) null else (durationMs - outroSkipMs.coerceAtLeast(0)).coerceAtLeast(0)

    /** Start of the zone in which a seek finishes the episode, or null when the duration is unknown. */
    fun seekFinishZoneStart(
        durationMs: Long,
        outroSkipMs: Long,
        thresholdMs: Long = DEFAULT_THRESHOLD_MS,
    ): Long? = if (durationMs <= 0) null else (durationMs - maxOf(thresholdMs, outroSkipMs)).coerceAtLeast(0)

    fun isInSeekFinishZone(
        positionMs: Long,
        durationMs: Long,
        outroSkipMs: Long,
        thresholdMs: Long = DEFAULT_THRESHOLD_MS,
    ): Boolean = seekFinishZoneStart(durationMs, outroSkipMs, thresholdMs)?.let { positionMs >= it } ?: false

    fun hasPlayedThrough(
        positionMs: Long,
        durationMs: Long,
        outroSkipMs: Long,
    ): Boolean = playThroughFinishAt(durationMs, outroSkipMs)?.let { positionMs >= it } ?: false
}

/**
 * Stateful detector the player feeds with seeks and position ticks. Emits `true` from [onSeek]/[onTick]
 * exactly when the current episode should be finished.
 */
class FinishDetector(
    private val thresholdMs: Long = FinishRule.DEFAULT_THRESHOLD_MS,
    private val graceMs: Long = FinishRule.SEEK_GRACE_MS,
) {
    private var armedAtMs: Long? = null
    private var finished = false

    /** Call when a new episode starts. */
    fun reset() {
        armedAtMs = null
        finished = false
    }

    /** A seek/scrub was committed to [positionMs] at wall-clock [nowMs]. */
    fun onSeek(
        positionMs: Long,
        durationMs: Long,
        outroSkipMs: Long,
        nowMs: Long,
    ): Boolean {
        if (finished) return false
        armedAtMs = if (FinishRule.isInSeekFinishZone(positionMs, durationMs, outroSkipMs, thresholdMs)) nowMs else null
        return false
    }

    /** Periodic position update (also call on pause/resume). */
    fun onTick(
        positionMs: Long,
        durationMs: Long,
        outroSkipMs: Long,
        playing: Boolean,
        nowMs: Long,
    ): Boolean {
        if (finished) return false
        val armed = armedAtMs
        val inZone = FinishRule.isInSeekFinishZone(positionMs, durationMs, outroSkipMs, thresholdMs)
        if (armed != null && !inZone) armedAtMs = null
        val finishNow =
            FinishRule.hasPlayedThrough(positionMs, durationMs, outroSkipMs) ||
                (armed != null && inZone && (playing || nowMs - armed >= graceMs))
        if (finishNow) finished = true
        return finishNow
    }

    /** The player reported the end of the media. */
    fun onEnded(): Boolean {
        if (finished) return false
        finished = true
        return true
    }
}
