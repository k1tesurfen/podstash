package app.podstash.ui.discover

import androidx.test.core.app.ApplicationProvider
import app.podstash.core.feed.ApplePodcastCharts
import app.podstash.core.model.ChartStore
import app.podstash.core.testing.Fixtures
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [37])
class ChartCacheTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private var now = Instant.parse("2026-12-10T12:00:00Z")
    private val clock =
        object : Clock() {
            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: java.time.ZoneId?) = this

            override fun instant() = now
        }

    /** Fake Apple: counts chart calls; [fail] answers 502; [gate] holds the chart call until released. */
    private val chartCalls = AtomicInteger()
    private var fail = false
    private var gate: CountDownLatch? = null
    private val http =
        OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val path = req.url.encodedPath
            val (code, body) =
                when {
                    fail -> {
                        502 to ""
                    }

                    path.contains("toppodcasts") -> {
                        chartCalls.incrementAndGet()
                        gate?.await(5, TimeUnit.SECONDS)
                        200 to Fixtures.text("apple-top-itunes.json")
                    }

                    path.endsWith("/lookup") -> {
                        200 to Fixtures.text("apple-lookup.json")
                    }

                    else -> {
                        404 to ""
                    }
                }
            Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("x")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }.build()

    private fun cache() = ChartCache(ApplePodcastCharts(http), clock, context)

    private fun titles(load: ChartLoad) = load.podcasts?.map { it.title }

    @Test fun `first visit fetches, a new app start shows the stored copy without network`() =
        runTest {
            File(context.cacheDir, "charts").deleteRecursively()
            val first = cache().trending(ChartStore.US).toList()
            assertThat(first.map(::titles)).containsExactly(listOf("The Daily", "Crime Junkie"))
            assertThat(chartCalls.get()).isEqualTo(1)

            now = now.plusSeconds(23 * 3600)
            val restarted = cache().trending(ChartStore.US).toList()
            assertThat(restarted.map(::titles)).containsExactly(listOf("The Daily", "Crime Junkie"))
            assertThat(chartCalls.get()).isEqualTo(1)
        }

    @Test fun `a day-old copy shows first and is then replaced, a failed refresh keeps it`() =
        runTest {
            File(context.cacheDir, "charts").deleteRecursively()
            val c = cache()
            c.trending(ChartStore.DE).toList()
            now = now.plusSeconds(25 * 3600)
            assertThat(c.trending(ChartStore.DE).toList()).hasSize(2)
            assertThat(chartCalls.get()).isEqualTo(2)

            now = now.plusSeconds(25 * 3600)
            fail = true
            val loads = c.trending(ChartStore.DE).toList()
            assertThat(loads).hasSize(1)
            assertThat(loads.single().failed).isFalse()
        }

    @Test fun `nothing stored and offline shows the error`() =
        runTest {
            File(context.cacheDir, "charts").deleteRecursively()
            fail = true
            assertThat(cache().trending(ChartStore.US).toList().single().failed).isTrue()
        }

    @Test fun `two visits during one load share a single fetch`() =
        runTest {
            File(context.cacheDir, "charts").deleteRecursively()
            gate = CountDownLatch(1)
            val c = cache()
            val a = async { c.trending(ChartStore.US).toList() }
            val b = async { c.trending(ChartStore.US).toList() }
            Thread.sleep(300)
            gate!!.countDown()
            assertThat(titles(a.await().last())).isEqualTo(titles(b.await().last()))
            assertThat(chartCalls.get()).isEqualTo(1)
        }
}
