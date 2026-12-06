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
)

class FeedParseException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
