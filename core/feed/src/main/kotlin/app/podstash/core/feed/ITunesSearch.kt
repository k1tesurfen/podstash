package app.podstash.core.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class SearchResult(
    val title: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String?,
    val genre: String?,
)

/** iTunes Search API (free, no key) for Discover's search; the charts live in [ApplePodcastCharts] (ARCHITECTURE.md §3). */
@Singleton
class ITunesSearch
    internal constructor(
        private val http: OkHttpClient,
        private val baseUrl: HttpUrl,
    ) {
        @Inject
        constructor(http: OkHttpClient) : this(http, "https://itunes.apple.com/search".toHttpUrl())

        private val json = Json { ignoreUnknownKeys = true }

        suspend fun search(
            term: String,
            limit: Int = 30,
            country: String = Locale.getDefault().country.ifBlank { "US" },
        ): List<SearchResult> =
            withContext(Dispatchers.IO) {
                if (term.isBlank()) return@withContext emptyList()
                val url =
                    baseUrl.newBuilder()
                        .addQueryParameter("media", "podcast")
                        .addQueryParameter("entity", "podcast")
                        .addQueryParameter("term", term.trim())
                        .addQueryParameter("limit", limit.toString())
                        .addQueryParameter("country", country)
                        .build()
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("Search failed: HTTP ${r.code}")
                    parse(r.body.string())
                }
            }

        internal fun parse(body: String): List<SearchResult> =
            json.decodeFromString<Response>(body).results
                .filter { !it.feedUrl.isNullOrBlank() }
                .map {
                    SearchResult(
                        it.collectionName ?: it.trackName ?: "",
                        it.artistName ?: "",
                        it.feedUrl!!,
                        it.artworkUrl600 ?: it.artworkUrl100,
                        it.primaryGenreName,
                    )
                }

        @Serializable
        private data class Response(
            val results: List<Item> = emptyList(),
        )

        @Serializable
        private data class Item(
            val collectionName: String? = null,
            val trackName: String? = null,
            val artistName: String? = null,
            val feedUrl: String? = null,
            val artworkUrl600: String? = null,
            val artworkUrl100: String? = null,
            val primaryGenreName: String? = null,
        )
    }
