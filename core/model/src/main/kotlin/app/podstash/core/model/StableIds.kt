package app.podstash.core.model

import java.security.MessageDigest

/**
 * Stable identifiers (ARCHITECTURE.md §5, §8): the same feed/episode gets the same id on every device,
 * which a future phone ↔ watch ↔ server sync relies on.
 */
object StableIds {
    /** Podcast id: hash of the normalised feed URL. */
    fun podcastId(feedUrl: String): String = hash("podcast\u0000" + normaliseFeedUrl(feedUrl))

    /** Episode id: hash of feed URL + guid (falls back to the enclosure URL when a feed has no guid). */
    fun episodeId(
        feedUrl: String,
        guid: String,
    ): String = hash("episode\u0000" + normaliseFeedUrl(feedUrl) + "\u0000" + guid.trim())

    /** Audiobook id: hash of title + author, so adding the same book twice is detected (design/AUDIOBOOKS.md). */
    fun audiobookId(
        title: String,
        author: String,
    ): String = hash("audiobook\u0000" + title.trim().lowercase() + "\u0000" + author.trim().lowercase())

    /** Audiobooks have no feed; this placeholder keeps `podcast.feedUrl` unique and non-null. */
    fun audiobookFeedUrl(bookId: String): String = "$AUDIOBOOK_SCHEME$bookId"

    /** Chapter id: stable per book and file name. */
    fun chapterId(
        bookId: String,
        fileName: String,
    ): String = episodeId(audiobookFeedUrl(bookId), fileName)

    const val AUDIOBOOK_SCHEME = "podstash-audiobook:"

    /** Lower-cases scheme and host, drops a trailing slash; keeps path and query as they are. */
    fun normaliseFeedUrl(url: String): String {
        val trimmed = url.trim()
        val schemeEnd = trimmed.indexOf("://")
        if (schemeEnd < 0) return trimmed.trimEnd('/')
        val hostEnd = trimmed.indexOf('/', schemeEnd + 3).let { if (it < 0) trimmed.length else it }
        val head = trimmed.substring(0, hostEnd).lowercase()
        return (head + trimmed.substring(hostEnd)).trimEnd('/')
    }

    private fun hash(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray()).take(16).joinToString("") { "%02x".format(it) }
}
