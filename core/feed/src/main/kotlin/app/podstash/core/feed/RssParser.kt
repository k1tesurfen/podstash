package app.podstash.core.feed

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream

/**
 * Streaming RSS 2.0 parser on [XmlPullParser] (ARCHITECTURE.md §3): RSS core, the iTunes namespace and the
 * Podcasting 2.0 tags we use. Items without an audio enclosure are skipped. Unknown tags are ignored.
 */
object RssParser {
    private const val NS_ITUNES = "http://www.itunes.com/dtds/podcast-1.0.dtd"
    private const val NS_CONTENT = "http://purl.org/rss/1.0/modules/content/"
    private val NS_PODCAST =
        setOf("https://podcastindex.org/namespace/1.0", "https://github.com/Podcastindex-org/podcast-namespace/blob/main/docs/1.0.md")

    @Throws(FeedParseException::class)
    fun parse(input: InputStream): ParsedFeed =
        try {
            val p = newParser(input)
            var feed: ParsedFeed? = null
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType == XmlPullParser.START_TAG && p.name == "channel" && p.namespace.isEmpty()) feed = channel(p)
            }
            feed ?: throw FeedParseException("Not an RSS feed: no <channel>")
        } catch (e: XmlPullParserException) {
            throw FeedParseException("Malformed feed: ${e.message}", e)
        } catch (e: IOException) {
            throw FeedParseException("Could not read feed: ${e.message}", e)
        }

    internal fun newParser(input: InputStream): XmlPullParser =
        Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
            // tolerate HTML entities such as &nbsp; that real feeds contain without a DTD
            runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
            setInput(input, null)
        }

    private class ChannelBuilder {
        var title = ""
        var author = ""
        var description = ""
        var itunesSummary = ""
        var itunesImage: String? = null
        var rssImage: String? = null
        var link: String? = null
        var category: String? = null
        var newFeedUrl: String? = null
        val episodes = mutableListOf<ParsedEpisode>()
    }

    @Suppress("CyclomaticComplexMethod")
    private fun channel(p: XmlPullParser): ParsedFeed {
        val c = ChannelBuilder()
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            if (p.eventType != XmlPullParser.START_TAG) continue
            if (p.depth != depth + 1) continue
            when {
                p.namespace.isEmpty() && p.name == "item" -> {
                    item(p)?.let(c.episodes::add)
                }

                p.namespace.isEmpty() && p.name == "title" -> {
                    c.title = text(p)
                }

                p.namespace.isEmpty() && p.name == "link" -> {
                    c.link = text(p).ifBlank { null }
                }

                p.namespace.isEmpty() && p.name == "description" -> {
                    c.description = text(p)
                }

                p.namespace.isEmpty() && p.name == "image" -> {
                    c.rssImage = imageUrl(p)
                }

                p.namespace == NS_ITUNES && p.name == "author" -> {
                    c.author = text(p)
                }

                p.namespace == NS_ITUNES && p.name == "summary" -> {
                    c.itunesSummary = text(p)
                }

                p.namespace == NS_ITUNES && p.name == "image" -> {
                    c.itunesImage = p.attr("href").also { skip(p) }
                }

                p.namespace == NS_ITUNES && p.name == "category" -> {
                    if (c.category == null) c.category = p.attr("text")
                    skip(p)
                }

                p.namespace == NS_ITUNES && p.name == "new-feed-url" -> {
                    c.newFeedUrl = text(p).ifBlank { null }
                }

                else -> {
                    skip(p)
                }
            }
        }
        return ParsedFeed(
            title = c.title.trim(),
            author = c.author.trim(),
            description = c.description.ifBlank { c.itunesSummary }.trim(),
            artworkUrl = c.itunesImage?.takeIf { it.isNotBlank() } ?: c.rssImage,
            websiteUrl = c.link,
            category = c.category,
            newFeedUrl = c.newFeedUrl,
            episodes = c.episodes,
        )
    }

    @Suppress("CyclomaticComplexMethod")
    private fun item(p: XmlPullParser): ParsedEpisode? {
        var guid: String? = null
        var title = ""
        var pubDate: String? = null
        var audioUrl: String? = null
        var mime: String? = null
        var length = 0L
        var duration = 0L
        var description = ""
        var content = ""
        var summary = ""
        var chapters: String? = null
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            if (p.eventType != XmlPullParser.START_TAG || p.depth != depth + 1) continue
            when {
                p.namespace.isEmpty() && p.name == "guid" -> {
                    guid = text(p).trim().ifEmpty { null }
                }

                p.namespace.isEmpty() && p.name == "title" -> {
                    title = text(p)
                }

                p.namespace.isEmpty() && p.name == "pubDate" -> {
                    pubDate = text(p)
                }

                p.namespace.isEmpty() && p.name == "description" -> {
                    description = text(p)
                }

                p.namespace.isEmpty() && p.name == "enclosure" -> {
                    if (audioUrl == null) {
                        audioUrl = p.attr("url")?.trim()?.ifEmpty { null }
                        mime = p.attr("type")?.trim()?.ifEmpty { null }
                        length = p.attr("length")?.trim()?.toLongOrNull()?.coerceAtLeast(0) ?: 0
                    }
                    skip(p)
                }

                p.namespace == NS_CONTENT && p.name == "encoded" -> {
                    content = text(p)
                }

                p.namespace == NS_ITUNES && p.name == "duration" -> {
                    duration = FeedDates.parseDurationMs(text(p))
                }

                p.namespace == NS_ITUNES && p.name == "summary" -> {
                    summary = text(p)
                }

                p.namespace == NS_ITUNES && p.name == "title" && title.isBlank() -> {
                    title = text(p)
                }

                p.namespace in NS_PODCAST && p.name == "chapters" -> {
                    chapters = p.attr("url").also { skip(p) }
                }

                else -> {
                    skip(p)
                }
            }
        }
        val url = audioUrl ?: return null
        return ParsedEpisode(
            guid = guid ?: url,
            title = title.trim().ifEmpty { "Untitled episode" },
            publishedAt = FeedDates.parseDate(pubDate),
            durationMs = duration,
            audioUrl = url,
            mimeType = mime,
            sizeBytes = length,
            description = content.ifBlank { description }.ifBlank { summary }.trim(),
            chaptersUrl = chapters,
        )
    }

    private fun imageUrl(p: XmlPullParser): String? {
        var url: String? = null
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            if (p.eventType == XmlPullParser.START_TAG) {
                if (p.name == "url") url = text(p).trim().ifEmpty { null } else skip(p)
            }
        }
        return url
    }

    /** Reads the text content of the current element (including CDATA) and moves to its end tag. */
    internal fun text(p: XmlPullParser): String {
        val sb = StringBuilder()
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            when (p.eventType) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.ENTITY_REF -> sb.append(p.text ?: "")
                XmlPullParser.START_TAG -> sb.append(text(p)) // inline markup in sloppy feeds
            }
        }
        return sb.toString()
    }

    internal fun skip(p: XmlPullParser) {
        val depth = p.depth
        while (!(p.next() == XmlPullParser.END_TAG && p.depth == depth)) {
            if (p.eventType == XmlPullParser.END_DOCUMENT) return
        }
    }

    private fun XmlPullParser.attr(name: String): String? = getAttributeValue(null, name)
}
