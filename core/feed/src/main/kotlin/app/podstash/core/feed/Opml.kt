package app.podstash.core.feed

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.InputStream
import java.io.StringWriter

/**
 * OPML import/export (ARCHITECTURE.md §4.6), including the podstash extension attributes
 * `podstash:playedThrough` and `podstash:playedThroughTitle` (namespace [NAMESPACE]).
 */
object Opml {
    const val NAMESPACE = "https://podstash.app/ns/1.0"

    /** All outlines with an `xmlUrl`, at any nesting depth (Pocket Casts nests them in a "feeds" folder). */
    @Throws(FeedParseException::class)
    fun parse(input: InputStream): List<OpmlEntry> =
        try {
            val p =
                Xml.newPullParser().apply {
                    // namespaces off: the podstash attributes must also work when a file forgets the xmlns declaration
                    setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                    runCatching { setFeature("http://xmlpull.org/v1/doc/features.html#relaxed", true) }
                    setInput(input, null)
                }
            val entries = mutableListOf<OpmlEntry>()
            var sawOpml = false
            while (p.next() != XmlPullParser.END_DOCUMENT) {
                if (p.eventType != XmlPullParser.START_TAG) continue
                if (p.name.equals("opml", ignoreCase = true)) sawOpml = true
                if (p.name.equals("outline", ignoreCase = true)) outline(p)?.let(entries::add)
            }
            if (!sawOpml) throw FeedParseException("Not an OPML file")
            entries.distinctBy { it.feedUrl.trim() }
        } catch (e: XmlPullParserException) {
            throw FeedParseException("Malformed OPML: ${e.message}", e)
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
        )
    }

    fun write(
        entries: List<OpmlEntry>,
        title: String = "podstash",
    ): String {
        val w = StringWriter()
        val s = Xml.newSerializer()
        s.setOutput(w)
        s.startDocument("UTF-8", null)
        s.setPrefix("podstash", NAMESPACE)
        s.startTag(null, "opml").attribute(null, "version", "2.0")
        s.startTag(null, "head").startTag(null, "title").text(title).endTag(null, "title").endTag(null, "head")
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
            s.endTag(null, "outline")
        }
        s.endTag(null, "body").endTag(null, "opml")
        s.endDocument()
        return w.toString()
    }
}
