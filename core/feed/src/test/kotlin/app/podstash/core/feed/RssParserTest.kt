package app.podstash.core.feed

import app.podstash.core.testing.Fixtures
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class RssParserTest {
    private fun parse(name: String) = Fixtures.bytes("feeds/$name.xml").inputStream().use { RssParser.parse(it) }

    @Test fun `every real-world sample feed parses completely`() {
        Fixtures.REAL_FEEDS.forEach { name ->
            val feed = parse(name)
            assertThat(feed.title).isNotEmpty()
            assertThat(feed.artworkUrl).startsWith("http")
            assertThat(feed.episodes).hasSize(12)
            feed.episodes.forEach { e ->
                assertThat(e.title).isNotEmpty()
                assertThat(e.audioUrl).startsWith("http")
                assertThat(e.guid).isNotEmpty()
                assertThat(e.publishedAt).isNotNull()
                assertThat(e.durationMs).isGreaterThan(0)
            }
            assertThat(feed.episodes.map { it.guid }.toSet()).hasSize(12)
        }
    }

    @Test fun `radiolab channel metadata`() {
        val f = parse("radiolab")
        assertThat(f.title).isEqualTo("Radiolab")
        assertThat(f.author).isNotEmpty()
        assertThat(f.category).isNotNull()
        assertThat(f.episodes.first().publishedAt).isEqualTo(Instant.parse("2026-12-04T15:00:00Z"))
        assertThat(f.episodes.first().durationMs).isEqualTo(54 * 60_000L + 35_000)
        assertThat(f.episodes.first().mimeType).isEqualTo("audio/mpeg")
    }

    @Test fun `german feed with umlauts`() {
        val f = parse("lagedernation")
        assertThat(f.title).contains("Lage der Nation")
        assertThat(f.episodes.first().durationMs).isEqualTo(5_613_000)
    }

    @Test fun `podcasting 2_0 chapters`() {
        val f = parse("podcasting20")
        assertThat(f.episodes.count { it.chaptersUrl != null }).isGreaterThan(0)
    }

    @Test fun `edge cases`() {
        val f = parse("edge-cases")
        assertThat(f.title).isEqualTo("Edge &amp; Cases") // CDATA is literal
        assertThat(f.description).isEqualTo("Plain <b>escaped</b> description & more")
        assertThat(f.author).isEqualTo("Example Author")
        assertThat(f.artworkUrl).isEqualTo("https://example.com/art.jpg")
        assertThat(f.websiteUrl).isEqualTo("https://example.com/show")
        assertThat(f.category).isEqualTo("Society & Culture")
        assertThat(f.newFeedUrl).isEqualTo("https://example.com/new-feed.xml")
        // the item without an enclosure is skipped
        assertThat(f.episodes.map { it.title }).containsExactly(
            "Full item",
            "No guid, MM:SS duration, GMT date",
            "Seconds duration, named zone, no weekday",
            "Broken date and duration",
            "ISO date, float seconds",
        ).inOrder()

        val full = f.episodes[0]
        assertThat(full.guid).isEqualTo("guid-1")
        assertThat(full.publishedAt).isEqualTo(Instant.parse("2026-12-06T05:00:00Z"))
        assertThat(full.durationMs).isEqualTo(3_723_000)
        assertThat(full.sizeBytes).isEqualTo(12_345_678)
        assertThat(full.description).isEqualTo("<p>Rich <a href=\"https://example.com\">show notes</a></p>")
        assertThat(full.chaptersUrl).isEqualTo("https://example.com/1.json")

        val noGuid = f.episodes[1]
        assertThat(noGuid.guid).isEqualTo("https://example.com/2.mp3")
        assertThat(noGuid.durationMs).isEqualTo(2_730_000)
        assertThat(noGuid.description).isEqualTo("Summary only")

        assertThat(f.episodes[2].durationMs).isEqualTo(3_600_000)
        assertThat(f.episodes[2].sizeBytes).isEqualTo(0)
        assertThat(f.episodes[2].mimeType).isEqualTo("audio/x-m4a")

        val broken = f.episodes[3]
        assertThat(broken.publishedAt).isNull()
        assertThat(broken.durationMs).isEqualTo(0)
        assertThat(broken.sizeBytes).isEqualTo(0)

        assertThat(f.episodes[4].durationMs).isEqualTo(125_700)
    }

    @Test fun `html entities in a feed without DTD don't break parsing`() {
        val xml = """<rss version="2.0"><channel><title>A&nbsp;B</title><item><title>T&eacute;st</title>
            <enclosure url="https://e.com/a.mp3" type="audio/mpeg"/></item></channel></rss>"""
        val f = RssParser.parse(xml.byteInputStream())
        assertThat(f.episodes).hasSize(1)
    }

    @Test fun `not a feed`() {
        assertThrows(FeedParseException::class.java) { RssParser.parse("<html><body>nope</body></html>".byteInputStream()) }
        assertThrows(FeedParseException::class.java) { RssParser.parse("not xml at all <<<".byteInputStream()) }
    }
}
