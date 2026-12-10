package app.podstash.core.feed

import java.time.Instant

/** A podcast feed as parsed from RSS, before it is mapped onto database rows. */
data class ParsedFeed(
    val title: String,
    val author: String = "",
    val description: String = "",
    val artworkUrl: String? = null,
    val websiteUrl: String? = null,
    val category: String? = null,
    /** `itunes:new-feed-url`: the publisher moved the feed. */
    val newFeedUrl: String? = null,
    val episodes: List<ParsedEpisode> = emptyList(),
)

data class ParsedEpisode(
    /** `guid`, or the enclosure URL for feeds without guids. */
    val guid: String,
    val title: String,
    val publishedAt: Instant?,
    val durationMs: Long,
    val audioUrl: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val description: String,
    val chaptersUrl: String?,
)

/** One `<outline>` with a feed URL from an OPML file. */
data class OpmlEntry(
    val title: String,
    val feedUrl: String,
    val websiteUrl: String? = null,
    /** `podstash:playedThrough` (ISO date). */
    val playedThrough: String? = null,
    /** `podstash:playedThroughTitle`. */
    val playedThroughTitle: String? = null,
    /** `podstash:episodeSort` / `podstash:episodeGroup`: podcast page order, enum names (e.g. "OLDEST"). */
    val episodeSort: String? = null,
    val episodeGroup: String? = null,
)

class FeedParseException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * `<podstash:stats …/>` in the OPML head: lifetime totals as ISO-8601 durations, e.g.
 * `<podstash:stats source="Pocket Casts" asOf="2026-12-06" listened="P290DT5H" skipping="P7DT2H" speed="P41DT4H"
 * trimSilence="P7DT17H" autoSkipping="P1DT2H"/>`.
 */
data class OpmlStats(
    val source: String,
    val asOf: String?,
    val listenedMs: Long,
    val skippingMs: Long = 0,
    val speedMs: Long = 0,
    val trimSilenceMs: Long = 0,
    val autoSkippingMs: Long = 0,
)

data class OpmlDocument(
    val entries: List<OpmlEntry>,
    val stats: OpmlStats? = null,
)
