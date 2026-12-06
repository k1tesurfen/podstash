package app.podstash.core.feed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface FetchResult {
    /** HTTP 304: the feed hasn't changed since the stored ETag / Last-Modified. */
    data object NotModified : FetchResult

    data class Fetched(
        val feed: ParsedFeed,
        val etag: String?,
        val lastModified: String?,
        /** URL after redirects. */
        val finalUrl: String,
    ) : FetchResult

    data class Failed(
        val reason: String,
        val httpCode: Int? = null,
        val cause: Throwable? = null,
    ) : FetchResult
}

/** Fetches and parses feeds with conditional GET (ARCHITECTURE.md §4.7). */
@Singleton
class FeedClient
    @Inject
    constructor(
        private val http: OkHttpClient,
    ) {
        suspend fun fetch(
            url: String,
            etag: String? = null,
            lastModified: String? = null,
        ): FetchResult =
            withContext(Dispatchers.IO) {
                val request =
                    runCatching {
                        Request.Builder().url(url)
                    }.getOrElse { return@withContext FetchResult.Failed("Invalid URL", cause = it) }.apply {
                        etag?.let { header("If-None-Match", it) }
                        lastModified?.let { header("If-Modified-Since", it) }
                        header("Accept", "application/rss+xml, application/xml;q=0.9, text/xml;q=0.8, */*;q=0.5")
                    }.build()
                try {
                    http.newCall(request).execute().use { response ->
                        when {
                            response.code == 304 -> {
                                FetchResult.NotModified
                            }

                            !response.isSuccessful -> {
                                FetchResult.Failed("HTTP ${response.code}", response.code)
                            }

                            else -> {
                                val feed = response.body.byteStream().use { RssParser.parse(it) }
                                FetchResult.Fetched(
                                    feed,
                                    response.header("ETag"),
                                    response.header("Last-Modified"),
                                    response.request.url.toString(),
                                )
                            }
                        }
                    }
                } catch (e: FeedParseException) {
                    FetchResult.Failed(e.message ?: "Could not parse feed", cause = e)
                } catch (e: IOException) {
                    FetchResult.Failed(e.message ?: "Network error", cause = e)
                } catch (e: IllegalArgumentException) {
                    FetchResult.Failed("Invalid URL", cause = e)
                }
            }

        /** Downloads an OPML file from the web (Settings → OPML → From URL). */
        suspend fun fetchOpml(url: String): List<OpmlEntry> = fetchOpmlDocument(url).entries

        suspend fun fetchOpmlDocument(url: String): OpmlDocument =
            withContext(Dispatchers.IO) {
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                    r.body.byteStream().use { Opml.parseDocument(it) }
                }
            }
    }
