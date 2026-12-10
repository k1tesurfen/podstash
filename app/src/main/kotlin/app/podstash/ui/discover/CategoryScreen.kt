package app.podstash.ui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.data.sync.FeedSync
import app.podstash.core.data.sync.SubscribeResult
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.SubBar
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.feed.ApplePodcastCharts
import app.podstash.core.feed.ChartPodcast
import app.podstash.core.feed.SearchResult
import app.podstash.core.model.ChartStore
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException

data class CategoryState(
    val store: ChartStore = ChartStore.US,
    /** Null while loading. Best first. */
    val podcasts: List<ChartPodcast>? = null,
    val error: String? = null,
    val subscribed: Set<String> = emptySet(),
    val pending: Set<String> = emptySet(),
)

@HiltViewModel(assistedFactory = CategoryViewModel.Factory::class)
class CategoryViewModel
    @AssistedInject
    constructor(
        @Assisted val genreId: Int,
        private val charts: ApplePodcastCharts,
        private val settings: SettingsRepository,
        private val sync: FeedSync,
        private val previews: PodcastPreviews,
        podcasts: PodcastRepository,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(genreId: Int): CategoryViewModel
        }

        private val ui = MutableStateFlow(CategoryState())

        val state =
            combine(ui, podcasts.observeLibrary()) { s, lib -> s.copy(subscribed = lib.map { it.podcast.feedUrl }.toSet()) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryState())

        init {
            viewModelScope.launch {
                settings.settings.map { it.chartStore }.distinctUntilChanged().collect { store ->
                    ui.update { it.copy(store = store, podcasts = null, error = null) }
                    val loaded =
                        try {
                            charts.withFeedUrls(charts.topInGenre(store.code, genreId, CHART_SIZE))
                        } catch (_: IOException) {
                            ui.update { it.copy(error = "This chart couldn't load. Check your connection.") }
                            return@collect
                        }
                    ui.update { if (it.store == store) it.copy(podcasts = loaded) else it }
                }
            }
        }

        fun setStore(store: ChartStore) = viewModelScope.launch { settings.update { it.copy(chartStore = store) } }

        suspend fun describe(feedUrl: String): String? = previews.description(feedUrl)

        fun subscribe(
            feedUrl: String,
            onDone: (String, String?) -> Unit,
        ) = viewModelScope.launch {
            ui.update { it.copy(pending = it.pending + feedUrl) }
            val r = sync.subscribe(feedUrl)
            ui.update { it.copy(pending = it.pending - feedUrl) }
            when (r) {
                is SubscribeResult.Subscribed -> onDone("Following", r.podcastId)
                is SubscribeResult.AlreadySubscribed -> onDone("Already following", r.podcastId)
                is SubscribeResult.Failed -> onDone("Couldn't add podcast: ${r.reason}", null)
            }
        }

        private companion object {
            const val CHART_SIZE = 50
        }
    }

/** Discover → a category chip: that category's top 50 in the chosen store (design/FLOWS.md §6.1). */
@Composable
fun CategoryScreen(
    genreId: Int,
    name: String,
    onBack: () -> Unit,
    onOpenPodcast: (String) -> Unit,
    vm: CategoryViewModel = hiltViewModel<CategoryViewModel, CategoryViewModel.Factory>(key = "category-$genreId") { it.create(genreId) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sheets = LocalSheetHost.current
    val toast = LocalToaster.current
    val follow: (String) -> Unit = { url ->
        vm.subscribe(url) { msg, id ->
            toast(msg)
            id?.let(onOpenPodcast)
        }
    }
    CategoryContent(
        name = name,
        state = state,
        onBack = onBack,
        onStore = { vm.setStore(it) },
        onOpen = { p -> showChartPreview(sheets, p, state.subscribed, vm::describe, follow, onOpenPodcast) },
    )
}

@Composable
internal fun CategoryContent(
    name: String,
    state: CategoryState,
    onBack: () -> Unit,
    onStore: (ChartStore) -> Unit,
    onOpen: (ChartPodcast) -> Unit,
) {
    val c = PodstashTheme.colors
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.background(c.surface)) {
            SubBar(name, onBack) { StoreSwitch(state.store, onStore, Modifier.padding(end = 8.dp)) }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
            when {
                state.podcasts != null -> {
                    itemsIndexed(state.podcasts, key = { _, p -> p.appleId }) { i, p ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            PsText(
                                "${i + 1}",
                                style = PodstashTheme.type.label,
                                color = c.textSecondary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.padding(start = 8.dp).width(24.dp),
                            )
                            Box(Modifier.weight(1f)) {
                                ResultRow(
                                    SearchResult(p.title, p.author, p.feedUrl ?: "", p.artworkUrl, p.genre),
                                    subscribed = p.feedUrl != null && p.feedUrl in state.subscribed,
                                    pending = p.feedUrl != null && p.feedUrl in state.pending,
                                    hue = hueOf(p),
                                ) { onOpen(p) }
                            }
                        }
                    }
                }

                state.error != null -> {
                    item { StatusText(state.error) }
                }

                else -> {
                    item { StatusText("Loading…") }
                }
            }
        }
    }
}
