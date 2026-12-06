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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class FeedClientTest {
    private val server = MockWebServer()
    private val client = FeedClient(OkHttpClient())

    @Before fun start() = server.start()

    @After fun stop() = server.close()

    @Test fun `fetches, parses and returns validators`() =
        runTest {
            server.enqueue(
                MockResponse.Builder().body(Fixtures.text("feeds/planetmoney.xml")).addHeader("ETag", "\"abc\"")
                    .addHeader("Last-Modified", "Fri, 04 Dec 2026 22:35:02 GMT").build(),
            )
            val r = client.fetch(server.url("/feed").toString()) as FetchResult.Fetched
            assertThat(r.feed.title).isEqualTo("Planet Money")
            assertThat(r.etag).isEqualTo("\"abc\"")
            assertThat(r.lastModified).isEqualTo("Fri, 04 Dec 2026 22:35:02 GMT")
            assertThat(server.takeRequest().headers["If-None-Match"]).isNull()
        }

    @Test fun `conditional GET sends validators and handles 304`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(304).build())
            val r = client.fetch(server.url("/feed").toString(), etag = "\"abc\"", lastModified = "Fri, 04 Dec 2026 22:35:02 GMT")
            assertThat(r).isEqualTo(FetchResult.NotModified)
            val req = server.takeRequest()
            assertThat(req.headers["If-None-Match"]).isEqualTo("\"abc\"")
            assertThat(req.headers["If-Modified-Since"]).isEqualTo("Fri, 04 Dec 2026 22:35:02 GMT")
        }

    @Test fun `http errors and junk are failures, not crashes`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(404).build())
            assertThat((client.fetch(server.url("/a").toString()) as FetchResult.Failed).httpCode).isEqualTo(404)
            server.enqueue(MockResponse.Builder().body("<html>nope</html>").build())
            assertThat(client.fetch(server.url("/b").toString())).isInstanceOf(FetchResult.Failed::class.java)
            assertThat(client.fetch("not a url")).isInstanceOf(FetchResult.Failed::class.java)
        }

    @Test fun `follows redirects and reports the final url`() =
        runTest {
            server.enqueue(MockResponse.Builder().code(301).addHeader("Location", server.url("/moved").toString()).build())
            server.enqueue(MockResponse.Builder().body(Fixtures.text("feeds/edge-cases.xml")).build())
            val r = client.fetch(server.url("/old").toString()) as FetchResult.Fetched
            assertThat(r.finalUrl).endsWith("/moved")
        }

    @Test fun `itunes search parses results and drops shows without a feed`() =
        runTest {
            server.enqueue(MockResponse.Builder().body(Fixtures.text("itunes-search.json")).build())
            val results = ITunesSearch(OkHttpClient(), server.url("/search")).search("radio lab", country = "DE")
            assertThat(results.map { it.title }).containsExactly("Radiolab", "Planet Money").inOrder()
            assertThat(results[0].artworkUrl).endsWith("600x600bb.jpg")
            val url = server.takeRequest().url
            assertThat(url.queryParameter("term")).isEqualTo("radio lab")
            assertThat(url.queryParameter("media")).isEqualTo("podcast")
            assertThat(url.queryParameter("country")).isEqualTo("DE")
        }
}
