package app.podstash.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.OutlineButton
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.SegmentedControl
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.feed.ApplePodcastCharts
import app.podstash.core.feed.ChartPodcast
import app.podstash.core.feed.FeedClient
import app.podstash.core.feed.FetchResult
import app.podstash.core.feed.PodcastGenre
import app.podstash.core.model.ChartStore
import app.podstash.ui.common.ShowNotes
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** Trending on Discover: the chosen store's top podcasts. Null [podcasts] while loading. */
data class ChartsState(
    val store: ChartStore = ChartStore.US,
    val podcasts: List<ChartPodcast>? = null,
    val error: String? = null,
)

/**
 * Charts with feed URLs, kept for an hour for the whole app: Discover is rebuilt on every tab switch, and Apple's
 * chart servers are sometimes slow. Failures are not cached, so the next visit (or a tap on the message) retries.
 */
@Singleton
class ChartCache
    @Inject
    constructor(
        private val charts: ApplePodcastCharts,
        private val clock: Clock,
    ) {
        private val entries = ConcurrentHashMap<String, Pair<Long, List<ChartPodcast>>>()

        suspend fun trending(store: ChartStore): List<ChartPodcast> =
            cached("top/${store.code}") { charts.withFeedUrls(charts.top(store.code, TRENDING_SIZE)) }

        suspend fun category(
            store: ChartStore,
            genreId: Int,
        ): List<ChartPodcast> =
            cached("genre/${store.code}/$genreId") {
                charts.withFeedUrls(charts.topInGenre(store.code, genreId, CATEGORY_SIZE))
            }

        /** The cached chart if it is younger than an hour, else null (no network). */
        fun peekTrending(store: ChartStore): List<ChartPodcast>? = fresh("top/${store.code}")

        private fun fresh(key: String): List<ChartPodcast>? =
            entries[key]?.takeIf { clock.millis() - it.first < TTL_MS }?.second

        private suspend fun cached(
            key: String,
            load: suspend () -> List<ChartPodcast>,
        ): List<ChartPodcast> = fresh(key) ?: load().also { entries[key] = clock.millis() to it }

        private companion object {
            const val TRENDING_SIZE = 25
            const val CATEGORY_SIZE = 50
            const val TTL_MS = 60 * 60 * 1000L
        }
    }

/** Show descriptions for chart previews, read from the podcast's feed and kept for the app's lifetime. */
@Singleton
class PodcastPreviews
    @Inject
    constructor(
        private val feeds: FeedClient,
    ) {
        private val cache = ConcurrentHashMap<String, String>()

        suspend fun description(feedUrl: String): String? =
            cache[feedUrl] ?: (feeds.fetch(feedUrl) as? FetchResult.Fetched)?.feed?.description?.also { cache[feedUrl] = it }
    }

/** US | DE switch for the chart store (design/FLOWS.md §6.1). */
@Composable
fun StoreSwitch(
    store: ChartStore,
    onStore: (ChartStore) -> Unit,
    modifier: Modifier = Modifier,
) = SegmentedControl(ChartStore.entries.map { it to it.name }, store, onStore, modifier.width(120.dp), compact = true)

/** `.hscroll`: Trending covers, 110 dp wide, title below. */
@Composable
fun TrendingRow(
    podcasts: List<ChartPodcast>,
    onOpen: (ChartPodcast) -> Unit,
) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(podcasts, key = { it.appleId }) { p ->
            Column(Modifier.width(110.dp).clickable { onOpen(p) }) {
                Artwork(p.title, hueOf(p), imageUrl = p.artworkUrl, titleSize = 10.sp, modifier = Modifier.fillMaxWidth())
                PsText(p.title, style = PodstashTheme.type.label, maxLines = 2, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** `.chips`: the categories, each opening its chart. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryChips(onOpen: (PodcastGenre) -> Unit) {
    val c = PodstashTheme.colors
    FlowRow(
        Modifier.padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PodcastGenre.ALL.forEach { g ->
            PsText(
                g.name,
                style = PodstashTheme.type.label,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(c.surface)
                        .clickable { onOpen(g) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

/** Sheet for a chart podcast: cover, author, category, the feed's description, then Follow (or Open when followed). */
@Composable
fun ChartPreview(
    p: ChartPodcast,
    subscribed: Boolean,
    describe: suspend (String) -> String?,
    onFollow: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = PodstashTheme.colors
    val description by produceState<String?>(null, p.feedUrl) { value = p.feedUrl?.let { runCatching { describe(it) }.getOrNull() } }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(p.title, hueOf(p), imageUrl = p.artworkUrl, titleSize = 9.sp, modifier = Modifier.width(88.dp))
            Column(Modifier.weight(1f)) {
                PsText(p.author, color = c.accent, maxLines = 2)
                p.genre?.let {
                    PsText(it, style = PodstashTheme.type.label, color = c.textSecondary, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Column(Modifier.padding(top = 12.dp).heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
            when {
                p.feedUrl == null -> PsText("Apple lists no feed for this podcast, so it can't be followed.", color = c.textSecondary)
                description == null -> PsText("Loading description…", color = c.textSecondary)
                else -> ShowNotes(description!!, style = PodstashTheme.type.label, empty = "No description.")
            }
        }
        if (p.feedUrl != null) {
            OutlineButton(
                if (subscribed) "Open" else "Follow",
                if (subscribed) onOpen else onFollow,
                Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp),
            )
        }
    }
}

/** Placeholder tint until the cover loads, stable per podcast. */
internal fun hueOf(p: ChartPodcast): Float = (p.title.hashCode().mod(360)).toFloat()
