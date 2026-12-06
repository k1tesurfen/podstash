package app.podstash.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Played through" cutoff for imports (ARCHITECTURE.md §4.6): everything released on or before it is marked
 * played, newer episodes stay unplayed. Set by the OPML attributes `podstash:playedThrough` (date) or
 * `podstash:playedThroughTitle` (episode title), or later in the app.
 */
sealed interface ImportCutoff {
    data class ByDate(
        val date: LocalDate,
    ) : ImportCutoff

    data class ByTitle(
        val title: String,
    ) : ImportCutoff

    /** Ids of the episodes that must be marked played. Empty when a title cutoff matches no episode. */
    fun episodesToMarkPlayed(
        episodes: List<Episode>,
        zone: ZoneId,
    ): Set<String> {
        val limit: Instant =
            when (this) {
                is ByDate -> date.plusDays(1).atStartOfDay(zone).toInstant()
                is ByTitle -> matchTitle(episodes)?.publishedAt?.plusMillis(1) ?: return emptySet()
            }
        return episodes.filter { it.publishedAt < limit }.map { it.id }.toSet()
    }

    private fun ByTitle.matchTitle(episodes: List<Episode>): Episode? {
        val wanted = normalise(title)
        return episodes.firstOrNull { it.title == title }
            ?: episodes.filter { normalise(it.title) == wanted }.maxByOrNull { it.publishedAt }
    }

    companion object {
        /** Parses the OPML attribute values; returns null for missing or unparseable input. */
        fun fromOpml(
            playedThrough: String?,
            playedThroughTitle: String?,
        ): ImportCutoff? {
            playedThrough?.trim()?.takeIf { it.isNotEmpty() }?.let { raw ->
                runCatching { LocalDate.parse(raw.take(10)) }.getOrNull()?.let { return ByDate(it) }
            }
            return playedThroughTitle?.trim()?.takeIf { it.isNotEmpty() }?.let { ByTitle(it) }
        }

        /** Case, whitespace and typographic quotes/dashes don't matter: feeds write ’ where people type '. */
        private fun normalise(s: String) =
            s.trim().lowercase()
                .replace(Regex("[\u2018\u2019\u201A\u201B\u2032\u00B4`]"), "'")
                .replace(Regex("[\u201C\u201D\u201E\u201F\u2033]"), "\"")
                .replace(Regex("[\u2010-\u2015\u2212]"), "-")
                .replace("\u2026", "...")
                .replace(Regex("\\s+"), " ")
    }
}
