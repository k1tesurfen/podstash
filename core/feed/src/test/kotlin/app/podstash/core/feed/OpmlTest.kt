package app.podstash.core.feed

import app.podstash.core.testing.Fixtures
import com.google.common.truth.Truth.assertThat
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class OpmlTest {
    @Test fun `pocket casts export with nested outlines`() {
        val entries = Fixtures.bytes("opml/pocketcasts.opml").inputStream().use { Opml.parse(it) }
        assertThat(entries.map { it.title }).containsExactly("Radiolab", "Planet Money", "Lage der Nation & Co").inOrder()
        assertThat(entries[0].feedUrl).isEqualTo("https://feeds.simplecast.com/EmVW7VGp")
        assertThat(entries.all { it.playedThrough == null && it.playedThroughTitle == null }).isTrue()
    }

    @Test fun `podstash cutoff attributes`() {
        val entries = Fixtures.bytes("opml/podstash-cutoffs.opml").inputStream().use { Opml.parse(it) }
        assertThat(entries).hasSize(3) // the link outline and the empty folder are ignored
        assertThat(entries[0].playedThrough).isEqualTo("2026-11-30")
        assertThat(entries[1].title).isEqualTo("Podcasting 2.0") // falls back to title=
        assertThat(entries[1].playedThroughTitle).isEqualTo("Episode 200: Example")
        assertThat(entries[2].playedThrough).isNull()
    }

    @Test fun `attributes work even without the xmlns declaration`() {
        val xml = """<opml version="2.0"><body>
            <outline text="X" xmlUrl="https://e.com/f" podstash:playedThrough="2026-01-02"/></body></opml>"""
        assertThat(Opml.parse(xml.byteInputStream()).single().playedThrough).isEqualTo("2026-01-02")
    }

    @Test fun `duplicate feeds are imported once`() {
        val xml = """<opml><body><outline xmlUrl="https://e.com/f" text="a"/><outline xmlUrl="https://e.com/f" text="b"/></body></opml>"""
        assertThat(Opml.parse(xml.byteInputStream())).hasSize(1)
    }

    @Test fun `export round-trips including cutoffs`() {
        val original =
            listOf(
                OpmlEntry(
                    "Radiolab & Friends",
                    "https://feeds.simplecast.com/EmVW7VGp",
                    "https://radiolab.org",
                    playedThrough = "2026-11-30",
                ),
                OpmlEntry("Other", "https://e.com/feed?x=1&y=2", playedThroughTitle = "Ep \"1\""),
                OpmlEntry("Old show", "https://e.com/old", episodeSort = "OLDEST", episodeGroup = "UNPLAYED"),
            )
        val xml = Opml.write(original)
        assertThat(xml).contains("xmlns:podstash=\"https://podstash.app/ns/1.0\"")
        assertThat(xml).contains("podstash:playedThrough=\"2026-11-30\"")
        assertThat(xml).contains("podstash:episodeSort=\"OLDEST\"")
        assertThat(Opml.parse(xml.byteInputStream())).isEqualTo(original)
    }

    @Test fun `stats block parses and round-trips`() {
        val xml = """<opml xmlns:podstash="https://podstash.app/ns/1.0" version="2.0"><head><title>x</title>
            <podstash:stats source="Pocket Casts" asOf="2026-12-06" listened="P290DT5H" skipping="P7DT2H" speed="P41DT4H"
              trimSilence="P7DT17H" autoSkipping="P1DT2H"/></head>
            <body><outline xmlUrl="https://e.com/f" text="a"/></body></opml>"""
        val doc = Opml.parseDocument(xml.byteInputStream())
        val st = doc.stats!!
        assertThat(st.source).isEqualTo("Pocket Casts")
        assertThat(st.asOf).isEqualTo("2026-12-06")
        assertThat(st.listenedMs).isEqualTo((290L * 24 + 5) * 3_600_000)
        assertThat(st.speedMs).isEqualTo((41L * 24 + 4) * 3_600_000)
        assertThat(st.autoSkippingMs).isEqualTo(26L * 3_600_000)
        assertThat(doc.entries).hasSize(1)
        val again = Opml.parseDocument(Opml.write(doc.entries, stats = st).byteInputStream())
        assertThat(again.stats).isEqualTo(st)
        assertThat(Opml.write(doc.entries, stats = st)).contains("listened=\"P290DT5H\"")
    }

    @Test fun `files without a stats block have none`() {
        assertThat(Fixtures.bytes("opml/pocketcasts.opml").inputStream().use { Opml.parseDocument(it) }.stats).isNull()
    }

    @Test fun `not opml`() {
        assertThrows(FeedParseException::class.java) { Opml.parse("<rss><channel/></rss>".byteInputStream()) }
    }
}
