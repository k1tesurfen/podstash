package app.podstash.core.feed

import app.podstash.core.testing.Fixtures
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// Robolectric: the client logs through android.util.Log
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ApplePodcastChartsTest {
    private val server = MockWebServer()
    private lateinit var charts: ApplePodcastCharts

    @Before fun start() {
        server.start()
        charts = ApplePodcastCharts(OkHttpClient(), server.url("/mt/"), server.url("/it/"))
    }

    @After fun stop() = server.close()

    @Test fun `top chart of a store comes from the fast iTunes chart`() =
        runTest {
            server.enqueue(MockResponse.Builder().body(Fixtures.text("apple-top-itunes.json")).build())
            val top = charts.top("us", limit = 2)
            assertThat(top.map { it.title }).containsExactly("The Daily", "Crime Junkie").inOrder()
            assertThat(top[0].artworkUrl).endsWith("/600x600bb.png")
            assertThat(server.takeRequest().url.encodedPath).isEqualTo("/it/us/rss/toppodcasts/limit=2/json")
        }

    @Test fun `top chart falls back to the marketing-tools api when the iTunes chart fails`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(502).build())
            server.enqueue(MockResponse.Builder().body(Fixtures.text("apple-top.json")).build())
            val top = charts.top("us", limit = 2)
            assertThat(top.map { it.title }).containsExactly("The Daily", "Crime Junkie").inOrder()
            assertThat(top[0].genre).isEqualTo("News")
            assertThat(server.takeRequest().url.encodedPath).isEqualTo("/it/us/rss/toppodcasts/limit=2/json")
            assertThat(server.takeRequest().url.encodedPath).isEqualTo("/mt/us/podcasts/top/2/podcasts.json")
        }

    @Test fun `top chart of a category`() =
        runTest {
            server.enqueue(MockResponse.Builder().body(Fixtures.text("apple-genre-history.json")).build())
            val top = charts.topInGenre("de", 1487, limit = 2)
            assertThat(top.map { it.title }).containsExactly("The Rest Is History", "American Scandal").inOrder()
            assertThat(top[0].appleId).isEqualTo("1537788786")
            assertThat(top[0].genre).isEqualTo("History")
            assertThat(top[0].artworkUrl).endsWith("/600x600bb.png")
            assertThat(server.takeRequest().url.encodedPath).isEqualTo("/it/de/rss/toppodcasts/limit=2/genre=1487/json")
        }

    @Test fun `a category chart with a single entry is an object, not a list`() {
        val one = """{"feed":{"entry":{"id":{"attributes":{"im:id":"7"}},"im:name":{"label":"Solo"}}}}"""
        assertThat(charts.parseGenreChart(one).map { it.title }).containsExactly("Solo")
        assertThat(charts.parseGenreChart("""{"feed":{}}""")).isEmpty()
    }

    @Test fun `feed urls come from one batched lookup`() =
        runTest {
            server.enqueue(MockResponse.Builder().body(Fixtures.text("apple-lookup.json")).build())
            val withFeeds =
                charts.withFeedUrls(
                    listOf(
                        ChartPodcast("1200361736", "The Daily", "", null, null),
                        ChartPodcast("1322200189", "Crime Junkie", "", null, null),
                    ),
                )
            assertThat(withFeeds[0].feedUrl).isNotEmpty()
            assertThat(withFeeds[1].feedUrl).isNull()
            assertThat(server.takeRequest().url.queryParameter("id")).isEqualTo("1200361736,1322200189")
        }
}
