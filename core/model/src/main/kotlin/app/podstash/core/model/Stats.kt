package app.podstash.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * One continuous stretch of listening to one episode (ARCHITECTURE.md §4.9): the raw event log every statistic
 * and the yearly review is derived from. Titles are copied in so stats survive unfollowing.
 *
 * Time model, all in milliseconds:
 * - [contentMs]: media time the playhead moved through while playing (including trimmed silence, excluding seeks).
 * - [savedBySilenceMs]: part of [contentMs] that silence trimming removed.
 * - [listenedMs]: wall-clock time actually spent listening = (contentMs − savedBySilenceMs) / speed.
 * - [savedBySpeedMs]: (contentMs − savedBySilenceMs) − listenedMs (negative below 1×).
 * - [skippedMs]: media time jumped over by manual forward skips/seeks (backward skips don't subtract).
 * - [autoSkippedMs]: media time jumped over by intro/outro skips and skip segments.
 */
data class ListeningSession(
    val id: String,
    val episodeId: String,
    val podcastId: String,
    val podcastTitle: String,
    val episodeTitle: String,
    val startedAt: Instant,
    val endedAt: Instant,
    val listenedMs: Long,
    val contentMs: Long,
    val savedBySpeedMs: Long,
    val savedBySilenceMs: Long,
    val skippedMs: Long,
    val autoSkippedMs: Long,
    /** Listening to an audiobook chapter (counted everywhere, shown as a split on Stats). */
    val audiobook: Boolean = false,
) {
    val totalSavedMs: Long get() = savedBySpeedMs + savedBySilenceMs + skippedMs + autoSkippedMs
}

/** Accumulates one session from player events; [build] produces the row to store. */
class SessionAccumulator(
    private val episodeId: String,
    private val podcastId: String,
    private val podcastTitle: String,
    private val episodeTitle: String,
    private val startedAt: Instant,
    private val audiobook: Boolean = false,
) {
    private var contentMs = 0.0
    private var silenceMs = 0.0
    private var listenedMs = 0.0
    private var skippedMs = 0L
    private var autoSkippedMs = 0L

    val isEmpty: Boolean get() = contentMs < 1 && skippedMs == 0L && autoSkippedMs == 0L

    /**
     * Playback advanced by [contentDeltaMs] of media at [speed], of which [silenceDeltaMs] was trimmed.
     * Wall-clock time is derived, so it stays consistent with the saved-time numbers.
     */
    fun onPlayed(
        contentDeltaMs: Long,
        silenceDeltaMs: Long,
        speed: Float,
    ) {
        if (contentDeltaMs <= 0) return
        val silence = silenceDeltaMs.coerceIn(0, contentDeltaMs)
        contentMs += contentDeltaMs
        silenceMs += silence
        listenedMs += (contentDeltaMs - silence) / speed.coerceAtLeast(0.1f).toDouble()
    }

    fun onManualSeek(
        fromMs: Long,
        toMs: Long,
    ) {
        if (toMs > fromMs) skippedMs += toMs - fromMs
    }

    fun onAutoSkip(skippedOverMs: Long) {
        if (skippedOverMs > 0) autoSkippedMs += skippedOverMs
    }

    fun build(
        id: String,
        endedAt: Instant,
    ): ListeningSession {
        val heard = contentMs - silenceMs
        return ListeningSession(
            id = id,
            episodeId = episodeId,
            podcastId = podcastId,
            podcastTitle = podcastTitle,
            episodeTitle = episodeTitle,
            startedAt = startedAt,
            endedAt = endedAt,
            listenedMs = Math.round(listenedMs),
            contentMs = Math.round(contentMs),
            savedBySpeedMs = Math.round(heard - listenedMs),
            savedBySilenceMs = Math.round(silenceMs),
            skippedMs = skippedMs,
            autoSkippedMs = autoSkippedMs,
            audiobook = audiobook,
        )
    }
}

/** Cached per-day rollup of sessions (heatmap, stats screen). */
data class ListeningDay(
    val date: LocalDate,
    val listenedMs: Long = 0,
    val contentMs: Long = 0,
    val savedBySpeedMs: Long = 0,
    val savedBySilenceMs: Long = 0,
    val skippedMs: Long = 0,
    val autoSkippedMs: Long = 0,
    val sessionCount: Int = 0,
    /** Part of [listenedMs] spent on audiobooks. */
    val audiobookListenedMs: Long = 0,
) {
    operator fun plus(s: ListeningSession) =
        copy(
            listenedMs = listenedMs + s.listenedMs,
            contentMs = contentMs + s.contentMs,
            savedBySpeedMs = savedBySpeedMs + s.savedBySpeedMs,
            savedBySilenceMs = savedBySilenceMs + s.savedBySilenceMs,
            skippedMs = skippedMs + s.skippedMs,
            autoSkippedMs = autoSkippedMs + s.autoSkippedMs,
            sessionCount = sessionCount + 1,
            audiobookListenedMs = audiobookListenedMs + if (s.audiobook) s.listenedMs else 0,
        )

    companion object {
        /** Sessions are attributed to the local day they started on. */
        fun rollup(
            sessions: List<ListeningSession>,
            zone: ZoneId,
        ): List<ListeningDay> =
            sessions
                .groupBy { it.startedAt.atZone(zone).toLocalDate() }
                .map { (date, list) -> list.fold(ListeningDay(date)) { day, s -> day + s } }
                .sortedBy { it.date }
    }
}

/** Totals for the stats screen. */
data class StatsSummary(
    val listenedMs: Long,
    val savedBySpeedMs: Long,
    val savedBySilenceMs: Long,
    val skippedMs: Long,
    val autoSkippedMs: Long,
    val daysListened: Int,
    /** Part of [listenedMs] spent on audiobooks ("of which 31 hours audiobooks"). Imported totals are podcasts. */
    val audiobookListenedMs: Long = 0,
) {
    val totalSavedMs: Long get() = savedBySpeedMs.coerceAtLeast(0) + savedBySilenceMs + skippedMs + autoSkippedMs

    companion object {
        /** Totals of the logged days plus any imported baselines (e.g. lifetime stats from Pocket Casts). */
        fun of(
            days: List<ListeningDay>,
            imported: List<ImportedStats> = emptyList(),
        ) = StatsSummary(
            listenedMs = days.sumOf { it.listenedMs } + imported.sumOf { it.listenedMs },
            savedBySpeedMs = days.sumOf { it.savedBySpeedMs } + imported.sumOf { it.savedBySpeedMs },
            savedBySilenceMs = days.sumOf { it.savedBySilenceMs } + imported.sumOf { it.savedBySilenceMs },
            skippedMs = days.sumOf { it.skippedMs } + imported.sumOf { it.skippedMs },
            autoSkippedMs = days.sumOf { it.autoSkippedMs } + imported.sumOf { it.autoSkippedMs },
            daysListened = days.count { it.listenedMs > 0 },
            audiobookListenedMs = days.sumOf { it.audiobookListenedMs },
        )
    }
}

/**
 * Lifetime totals brought over from another app (only totals: Pocket Casts has no per-day export).
 * Added to every total, never to the heatmap. One baseline per [source]; importing again replaces it.
 */
data class ImportedStats(
    val source: String,
    val asOf: LocalDate,
    val listenedMs: Long,
    val skippedMs: Long = 0,
    val savedBySpeedMs: Long = 0,
    val savedBySilenceMs: Long = 0,
    val autoSkippedMs: Long = 0,
)

/** Heatmap level 0–4 for a day, relative to the busiest day shown. */
fun heatLevel(
    listenedMs: Long,
    maxMs: Long,
): Int =
    when {
        listenedMs <= 0 || maxMs <= 0 -> 0
        else -> (1 + (3.0 * listenedMs / maxMs)).toInt().coerceIn(1, 4)
    }
