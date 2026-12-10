package app.podstash.core.feed

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.InputStream
import java.io.StringWriter

/**
 * OPML import/export (ARCHITECTURE.md §4.6), including the podstash extension attributes
 * `podstash:playedThrough`, `podstash:playedThroughTitle`, `podstash:episodeSort` and `podstash:episodeGroup`
 * (namespace [NAMESPACE]).
 */
object Opml {
    const val NAMESPACE = "https://podstash.app/ns/1.0"

    /** All outlines with an `xmlUrl`, at any nesting depth (Pocket Casts nests them in a "feeds" folder). */
    @Throws(FeedParseException::class)
    fun parse(input: InputStream): List<OpmlEntry> = parseDocument(input).entries

    /** Outlines plus the optional `podstash:stats` block. */
    @Throws(FeedParseException::class)
    fun parseDocument(input: InputStream): OpmlDocument =
        try {
            val p =
                Xml.newPullParser().apply {
                    // namespaces off: the podstash attributes must also work when a file forgets the xmlns declaration
                    setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
                    setInput(input, null)
                }
            val entries = mutableListOf<OpmlEntry>()
            var stats: OpmlStats? = null
            var sawOpml = false
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType != XmlPullParser.START_TAG) continue
                if (p.name.equals("opml", ignoreCase = true)) sawOpml = true
                if (p.name.equals("outline", ignoreCase = true)) outline(p)?.let(entries::add)
                if (p.name == "stats" || p.name.endsWith(":stats")) stats = stats(p) ?: stats
            }
            if (!sawOpml) throw FeedParseException("Not an OPML file")
            OpmlDocument(entries.distinctBy { it.feedUrl.trim() }, stats)
        } catch (e: XmlPullParserException) {
            throw FeedParseException("Malformed OPML: ${e.message}", e)
        }

    private fun stats(p: XmlPullParser): OpmlStats? {
        val attrs = (0 until p.attributeCount).associate { p.getAttributeName(it) to p.getAttributeValue(it) }

        fun ms(name: String): Long =
            attrs[name]?.let { v -> runCatching { java.time.Duration.parse(v.trim()).toMillis() }.getOrNull() } ?: 0
        val listened = ms("listened")
        if (listened <= 0) return null
        return OpmlStats(
            source = attrs["source"]?.trim()?.ifEmpty { null } ?: "Imported",
            asOf = attrs["asOf"],
            listenedMs = listened,
            skippingMs = ms("skipping"),
            speedMs = ms("speed"),
            trimSilenceMs = ms("trimSilence"),
            autoSkippingMs = ms("autoSkipping"),
        )
    }

    private fun outline(p: XmlPullParser): OpmlEntry? {
        val attrs = (0 until p.attributeCount).associate { p.getAttributeName(it) to p.getAttributeValue(it) }

        fun local(name: String) = attrs.entries.firstOrNull { (k, _) -> k == name || k.endsWith(":$name") }?.value
        val url =
            attrs.entries.firstOrNull { it.key.equals("xmlUrl", ignoreCase = true) }?.value?.trim()?.takeIf { it.isNotEmpty() }
                ?: return null
        return OpmlEntry(
            title = (attrs["text"] ?: attrs["title"] ?: url).trim(),
            feedUrl = url,
            websiteUrl = attrs["htmlUrl"],
            playedThrough = local("playedThrough"),
            playedThroughTitle = local("playedThroughTitle"),
            episodeSort = local("episodeSort"),
            episodeGroup = local("episodeGroup"),
        )
    }

    fun write(
        entries: List<OpmlEntry>,
        title: String = "podstash",
        stats: OpmlStats? = null,
    ): String {
        val w = StringWriter()
        val s = Xml.newSerializer()
        s.setOutput(w)
        s.startDocument("UTF-8", null)
        s.setPrefix("podstash", NAMESPACE)
        s.startTag(null, "opml").attribute(null, "version", "2.0")
        s.startTag(null, "head").startTag(null, "title").text(title).endTag(null, "title")
        stats?.let { st ->
            s.startTag(NAMESPACE, "stats")
            s.attribute(null, "source", st.source)
            st.asOf?.let { s.attribute(null, "asOf", it) }
            s.attribute(null, "listened", iso(st.listenedMs))
            s.attribute(null, "skipping", iso(st.skippingMs))
            s.attribute(null, "speed", iso(st.speedMs))
            s.attribute(null, "trimSilence", iso(st.trimSilenceMs))
            s.attribute(null, "autoSkipping", iso(st.autoSkippingMs))
            s.endTag(NAMESPACE, "stats")
        }
        s.endTag(null, "head")
        s.startTag(null, "body")
        entries.forEach { e ->
            s.startTag(null, "outline")
            s.attribute(null, "type", "rss")
            s.attribute(null, "text", e.title)
            s.attribute(null, "title", e.title)
            s.attribute(null, "xmlUrl", e.feedUrl)
            e.websiteUrl?.let { s.attribute(null, "htmlUrl", it) }
            e.playedThrough?.let { s.attribute(NAMESPACE, "playedThrough", it) }
            e.playedThroughTitle?.let { s.attribute(NAMESPACE, "playedThroughTitle", it) }
            e.episodeSort?.let { s.attribute(NAMESPACE, "episodeSort", it) }
            e.episodeGroup?.let { s.attribute(NAMESPACE, "episodeGroup", it) }
            s.endTag(null, "outline")
        }
        s.endTag(null, "body").endTag(null, "opml")
        s.endDocument()
        return w.toString()
    }

    /** Whole seconds as ISO-8601 with days ("P290DT5H3M"), readable and editable by hand. */
    private fun iso(ms: Long): String {
        val d = java.time.Duration.ofSeconds(ms.coerceAtLeast(0) / 1000)
        val days = d.toDays()
        val rest = d.minusDays(days)
        val time = rest.toString().removePrefix("PT").let { if (it == "0S") "" else "T$it" }
        return if (days == 0L && time.isEmpty()) "PT0S" else "P${if (days > 0) "${days}D" else ""}$time"
    }
}
