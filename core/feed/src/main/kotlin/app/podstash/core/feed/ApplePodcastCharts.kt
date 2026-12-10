package app.podstash.core.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** One podcast in an Apple chart. [feedUrl] is filled by [ApplePodcastCharts.withFeedUrls]; null if Apple has none. */
@Serializable
data class ChartPodcast(
    val appleId: String,
    val title: String,
    val author: String,
    val artworkUrl: String?,
    val genre: String?,
    val feedUrl: String? = null,
)

/** Apple's main podcast categories (genre IDs of the iTunes charts), as shown on Discover. */
data class PodcastGenre(
    val id: Int,
    val name: String,
) {
    companion object {
        val ALL =
            listOf(
                PodcastGenre(1489, "News"),
                PodcastGenre(1487, "History"),
                PodcastGenre(1303, "Comedy"),
                PodcastGenre(1324, "Society & Culture"),
                PodcastGenre(1488, "True Crime"),
                PodcastGenre(1533, "Science"),
                PodcastGenre(1318, "Technology"),
                PodcastGenre(1321, "Business"),
                PodcastGenre(1512, "Health & Fitness"),
                PodcastGenre(1304, "Education"),
                PodcastGenre(1545, "Sports"),
                PodcastGenre(1309, "TV & Film"),
                PodcastGenre(1310, "Music"),
                PodcastGenre(1301, "Arts"),
                PodcastGenre(1483, "Fiction"),
                PodcastGenre(1502, "Leisure"),
                PodcastGenre(1305, "Kids & Family"),
                PodcastGenre(1314, "Religion & Spirituality"),
                PodcastGenre(1511, "Government"),
            )
    }
}

/**
 * Apple's free podcast charts, no key (design/FLOWS.md §6.1): top podcasts per store and per category from the iTunes
 * RSS charts (the marketing-tools API as fallback for the store chart), and the lookup API for the feed URLs.
 */
@Singleton
class ApplePodcastCharts
    internal constructor(
        private val http: OkHttpClient,
        private val marketingBase: HttpUrl,
        private val itunesBase: HttpUrl,
    ) {
        @Inject
        constructor(http: OkHttpClient) : this(
            http,
            "https://rss.marketingtools.apple.com/api/v2/".toHttpUrl(),
            "https://itunes.apple.com/".toHttpUrl(),
        )

        private val json = Json { ignoreUnknownKeys = true }

        /** Charts are a nice-to-have: give up after 15 s instead of the feed client's 60 s read timeout. */
        private val client = http.newBuilder().callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS).build()

        private companion object {
            const val TAG = "podstash.charts"
            const val CALL_TIMEOUT_SECONDS = 15L
        }

        /**
         * Top podcasts in a store ("us", "de"), best first. Read from the iTunes RSS chart, which answers in well under a
         * second; the newer marketing-tools API sometimes takes 30 s or fails with HTTP 502, so it is only the fallback.
         */
        suspend fun top(
            store: String,
            limit: Int = 25,
        ): List<ChartPodcast> =
            try {
                get(itunesBase.newBuilder().addPathSegments("$store/rss/toppodcasts/limit=$limit/json").build(), ::parseGenreChart)
            } catch (e: IOException) {
                android.util.Log.w(TAG, "iTunes top chart failed, trying the marketing-tools API: $e")
                topFromMarketingTools(store, limit)
            }

        private suspend fun topFromMarketingTools(
            store: String,
            limit: Int,
        ): List<ChartPodcast> =
            get(marketingBase.newBuilder().addPathSegments("$store/podcasts/top/$limit/podcasts.json").build()) { body ->
                json.decodeFromString<TopResponse>(body).feed.results.map {
                    ChartPodcast(
                        it.id,
                        it.name,
                        it.artistName.orEmpty(),
                        it.artworkUrl100?.let(::largeArtwork),
                        it.genres.firstOrNull()?.name,
                    )
                }
            }

        /** Top podcasts of one category in a store, best first. */
        suspend fun topInGenre(
            store: String,
            genreId: Int,
            limit: Int = 50,
        ): List<ChartPodcast> =
            get(itunesBase.newBuilder().addPathSegments("$store/rss/toppodcasts/limit=$limit/genre=$genreId/json").build()) { body ->
                parseGenreChart(body)
            }

        /** Fills in each podcast's feed URL with one batched lookup call. */
        suspend fun withFeedUrls(podcasts: List<ChartPodcast>): List<ChartPodcast> {
            if (podcasts.isEmpty()) return podcasts
            val url =
                itunesBase.newBuilder().addPathSegment("lookup")
                    .addQueryParameter("id", podcasts.joinToString(",") { it.appleId })
                    .addQueryParameter("entity", "podcast")
                    .build()
            val feeds =
                get(url) { body ->
                    json.decodeFromString<LookupResponse>(body).results
                        .filter { it.collectionId != null && !it.feedUrl.isNullOrBlank() }
                        .associate { it.collectionId.toString() to it.feedUrl!! }
                }
            return podcasts.map { it.copy(feedUrl = feeds[it.appleId]) }
        }

        private suspend fun <T> get(
            url: HttpUrl,
            parse: (String) -> T,
        ): T =
            withContext(Dispatchers.IO) {
                val start = System.nanoTime()

                fun ms() = (System.nanoTime() - start) / 1_000_000
                try {
                    client.newCall(Request.Builder().url(url).build()).execute().use { r ->
                        if (!r.isSuccessful) throw IOException("Charts failed: HTTP ${r.code}")
                        parse(r.body.string()).also { android.util.Log.d(TAG, "${url.host}${url.encodedPath} ${ms()} ms") }
                    }
                } catch (e: IOException) {
                    android.util.Log.w(TAG, "${url.host}${url.encodedPath} failed after ${ms()} ms: $e")
                    throw e
                }
            }

        /** The iTunes RSS JSON nests every value in `label`/`attributes`; a chart with one entry has an object, not a list. */
        internal fun parseGenreChart(body: String): List<ChartPodcast> {
            val feed = json.parseToJsonElement(body).jsonObject["feed"]?.jsonObject ?: return emptyList()
            val entries =
                when (val e = feed["entry"]) {
                    is JsonArray -> e.map { it.jsonObject }
                    is JsonObject -> listOf(e)
                    else -> emptyList()
                }
            return entries.mapNotNull { e ->
                val id = e["id"]?.attr("im:id") ?: return@mapNotNull null
                ChartPodcast(
                    appleId = id,
                    title = e["im:name"]?.label().orEmpty(),
                    author = e["im:artist"]?.label().orEmpty(),
                    artworkUrl = e["im:image"]?.jsonArray?.lastOrNull()?.label()?.let(::largeArtwork),
                    genre = e["category"]?.attr("label"),
                )
            }
        }

        private fun JsonElement.label(): String? = (this as? JsonObject)?.get("label")?.jsonPrimitive?.content

        private fun JsonElement.attr(name: String): String? =
            (this as? JsonObject)?.get("attributes")?.jsonObject?.get(name)?.jsonPrimitive?.content

        /** Chart artwork comes as 55–170 px thumbnails; Apple's image URLs take the size in the file name. */
        private fun largeArtwork(url: String): String = url.replace(Regex("""/\d+x\d+(bb)?\.(jpg|png|webp)$"""), "/600x600bb.$2")

        @Serializable
        private data class TopResponse(
            val feed: TopFeed = TopFeed(),
        )

        @Serializable
        private data class TopFeed(
            val results: List<TopItem> = emptyList(),
        )

        @Serializable
        private data class TopItem(
            val id: String,
            val name: String = "",
            val artistName: String? = null,
            val artworkUrl100: String? = null,
            val genres: List<Genre> = emptyList(),
        )

        @Serializable
        private data class Genre(
            val name: String = "",
            @SerialName("genreId") val id: String? = null,
        )

        @Serializable
        private data class LookupResponse(
            val results: List<LookupItem> = emptyList(),
        )

        @Serializable
        private data class LookupItem(
            val collectionId: Long? = null,
            val feedUrl: String? = null,
        )
    }
