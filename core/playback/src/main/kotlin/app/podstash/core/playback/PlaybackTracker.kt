package app.podstash.core.playback

import app.podstash.core.model.FinishDetector
import app.podstash.core.model.ListeningSession
import app.podstash.core.model.PlaybackRules
import app.podstash.core.model.SessionAccumulator
import app.podstash.core.model.SkipSegment
import java.time.Instant

/**
 * The per-episode bookkeeping of the player, free of Android so it can be unit-tested:
 * finish detection (ARCHITECTURE.md §4.4), skip segments (§8) and the listening log with every
 * "time saved" field (§4.9). The engine feeds it position ticks and seeks; it answers what to do.
 */
class PlaybackTracker(
    thresholdMs: Long,
) {
    data class Meta(
        val episodeId: String,
        val podcastId: String,
        val podcastTitle: String,
        val episodeTitle: String,
        val durationMs: Long,
        val outroSkipMs: Long,
        val segments: List<SkipSegment> = emptyList(),
        /** An audiobook chapter: its sessions count separately in the stats split. */
        val audiobook: Boolean = false,
    )

    data class TickResult(
        val finish: Boolean = false,
        /** Jump to this position (skip segment); already counted as auto-skipped. */
        val autoSeekTo: Long? = null,
    )

    private val finish = FinishDetector(thresholdMs)
    private var meta: Meta? = null
    private var session: SessionAccumulator? = null
    private var lastPositionMs = 0L
    private var lastSilenceMs = 0L
    private var sessionSeq = 0

    val currentEpisodeId: String? get() = meta?.episodeId

    fun startEpisode(
        meta: Meta,
        positionMs: Long,
        silenceTotalMs: Long,
    ) {
        this.meta = meta
        finish.reset()
        lastPositionMs = positionMs
        lastSilenceMs = silenceTotalMs
    }

    fun updateDuration(durationMs: Long) {
        meta = meta?.copy(durationMs = durationMs)
    }

    fun updateOutro(outroSkipMs: Long) {
        meta = meta?.copy(outroSkipMs = outroSkipMs)
    }

    /** Playback (re)started: opens a listening session. */
    fun onPlay(now: Instant) {
        val m = meta ?: return
        if (session == null) session = SessionAccumulator(m.episodeId, m.podcastId, m.podcastTitle, m.episodeTitle, now, m.audiobook)
    }

    /** Playback stopped/paused/switched: closes the session; returns it if anything was listened to. */
    fun closeSession(now: Instant): ListeningSession? {
        val s = session ?: return null
        session = null
        if (s.isEmpty) return null
        return s.build("${now.toEpochMilli()}-${meta?.episodeId?.take(8)}-${sessionSeq++}", now)
    }

    /** Auto skip by the engine itself (intro at start). */
    fun onAutoSkip(
        fromMs: Long,
        toMs: Long,
    ) {
        if (toMs > fromMs) session?.onAutoSkip(toMs - fromMs)
        lastPositionMs = toMs
    }

    /** A seek/skip by the user (app, lock screen, headphones). */
    fun onManualSeek(
        fromMs: Long,
        toMs: Long,
        nowMs: Long,
    ) {
        val m = meta ?: return
        // a skip while paused saves time too: start a session for it (closed on the next pause/finish)
        if (session == null && toMs > fromMs) onPlay(Instant.ofEpochMilli(nowMs))
        session?.onManualSeek(fromMs, toMs)
        lastPositionMs = toMs
        finish.onSeek(toMs, m.durationMs, m.outroSkipMs, nowMs)
    }

    /** The engine moved the position for other reasons (rewind on resume): no stats. */
    fun onInternalSeek(toMs: Long) {
        lastPositionMs = toMs
    }

    fun onTick(
        positionMs: Long,
        playing: Boolean,
        speed: Float,
        silenceTotalMs: Long,
        nowMs: Long,
    ): TickResult {
        val m = meta ?: return TickResult()
        val delta = positionMs - lastPositionMs
        var silence = (silenceTotalMs - lastSilenceMs).coerceAtLeast(0)
        if (silenceTotalMs < lastSilenceMs) silence = 0 // counter reset by the audio pipeline
        lastSilenceMs = silenceTotalMs
        // ignore jumps we didn't see as seeks (e.g. buffering corrections)
        if (playing && delta in 1..MAX_TICK_ADVANCE_MS) session?.onPlayed(delta, silence, speed)
        lastPositionMs = positionMs
        val segmentEnd = PlaybackRules.skipSegmentTarget(positionMs, m.segments)
        if (segmentEnd != null) {
            session?.onAutoSkip(segmentEnd - positionMs)
            lastPositionMs = segmentEnd
            return TickResult(autoSeekTo = segmentEnd)
        }
        val done = finish.onTick(positionMs, m.durationMs, m.outroSkipMs, playing, nowMs)
        if (done) {
            val outroStart = (m.durationMs - m.outroSkipMs).coerceAtLeast(0)
            if (m.outroSkipMs > 0 && m.durationMs > 0 && positionMs >= outroStart) session?.onAutoSkip(m.durationMs - positionMs)
        }
        return TickResult(finish = done)
    }

    fun onEnded(): Boolean = finish.onEnded()

    companion object {
        /** Ticks run every 500 ms; at 3× with trimming the media advances at most a few seconds per tick. */
        const val MAX_TICK_ADVANCE_MS = 10_000L
    }
}
