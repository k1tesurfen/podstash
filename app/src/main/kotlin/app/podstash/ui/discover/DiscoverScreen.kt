package app.podstash.ui.discover

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.data.sync.FeedSync
import app.podstash.core.data.sync.SubscribeResult
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.TopBar
import app.podstash.core.designsystem.component.bottomBorder
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.feed.ChartPodcast
import app.podstash.core.feed.ITunesSearch
import app.podstash.core.feed.PodcastGenre
import app.podstash.core.feed.SearchResult
import app.podstash.core.model.ChartStore
import app.podstash.core.model.Podcast
import app.podstash.core.model.StableIds
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class DiscoverState(
    val query: String = "",
    val results: List<SearchResult> = emptyList(),
    val searching: Boolean = false,
    val error: String? = null,
    val subscribed: Set<String> = emptySet(),
    val pending: Set<String> = emptySet(),
    /** Followed podcasts and audiobooks, searched locally (instantly, offline too) before the iTunes results. */
    val library: List<Podcast> = emptyList(),
    /** Trending (shown while the search field is empty). */
    val charts: ChartsState = ChartsState(),
) {
    /** A pasted feed URL instead of a search term. */
    val isUrl: Boolean get() = query.trim().let { it.startsWith("http://") || it.startsWith("https://") }

    /** Library entries whose title or author contains the query (design/FLOWS.md §6.7). */
    val libraryMatches: List<Podcast>
        get() {
            val q = query.trim()
            if (q.isEmpty() || isUrl) return emptyList()
            return library.filter { it.title.contains(q, ignoreCase = true) || it.author.contains(q, ignoreCase = true) }
        }

    /** iTunes results without the podcasts already listed under *In your library*. */
    val otherResults: List<SearchResult>
        get() {
            val local = libraryMatches.map { it.feedUrl }.toSet()
            return results.filterNot { it.feedUrl in local }
        }
}

@OptIn(FlowPreview::class)
@HiltViewModel
class DiscoverViewModel
    @Inject
    constructor(
        private val search: ITunesSearch,
        private val sync: FeedSync,
        podcasts: PodcastRepository,
        private val charts: ChartCache,
        private val settings: SettingsRepository,
        private val previews: PodcastPreviews,
    ) : ViewModel() {
        private val ui = MutableStateFlow(DiscoverState())

        val state: StateFlow<DiscoverState> =
            combine(ui, podcasts.observeLibrary()) { s, lib ->
                s.copy(subscribed = lib.map { it.podcast.feedUrl }.toSet(), library = lib.map { it.podcast })
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverState())

        init {
            viewModelScope.launch {
                settings.settings.map { it.chartStore }.distinctUntilChanged().collect { store -> loadTrending(store) }
            }
            viewModelScope.launch {
                ui.map { it.query.trim() }.distinctUntilChanged().debounce(400).collect { q ->
                    if (q.length < 2 || q.startsWith("http")) {
                        ui.value = ui.value.copy(results = emptyList(), searching = false, error = null)
                        return@collect
                    }
                    ui.value = ui.value.copy(searching = true, error = null)
                    ui.value =
                        try {
                            ui.value.copy(results = search.search(q), searching = false)
                        } catch (_: IOException) {
                            ui.value.copy(searching = false, error = "Search failed. Check your connection.")
                        }
                }
            }
        }

        private suspend fun loadTrending(store: ChartStore) {
            val cached = charts.peekTrending(store)
            ui.update { it.copy(charts = ChartsState(store, cached)) }
            if (cached != null) return
            val loaded =
                try {
                    charts.trending(store)
                } catch (_: IOException) {
                    ui.update { if (it.charts.store == store) it.copy(charts = ChartsState(store, error = TRENDING_ERROR)) else it }
                    return
                }
            // the store may have been switched while loading
            ui.update { if (it.charts.store == store) it.copy(charts = ChartsState(store, loaded)) else it }
        }

        /** Tap on the error message. */
        fun retryTrending() = viewModelScope.launch { loadTrending(state.value.charts.store) }

        fun setStore(store: ChartStore) = viewModelScope.launch { settings.update { it.copy(chartStore = store) } }

        suspend fun describe(feedUrl: String): String? = previews.description(feedUrl)

        fun setQuery(q: String) {
            ui.value = ui.value.copy(query = q)
        }

        fun subscribe(
            feedUrl: String,
            onDone: (String, String?) -> Unit,
        ) = viewModelScope.launch {
            ui.value = ui.value.copy(pending = ui.value.pending + feedUrl)
            val r = sync.subscribe(feedUrl)
            ui.value = ui.value.copy(pending = ui.value.pending - feedUrl)
            when (r) {
                is SubscribeResult.Subscribed -> onDone("Following", r.podcastId)
                is SubscribeResult.AlreadySubscribed -> onDone("Already following", r.podcastId)
                is SubscribeResult.Failed -> onDone("Couldn't add podcast: ${r.reason}", null)
            }
        }

        private companion object {
            const val TRENDING_ERROR = "Trending couldn't load. Tap to try again."
        }
    }

/** Discover (prototype `discover()`): iTunes search (own library first), paste a feed URL, import OPML, add audiobooks. */
@Composable
fun DiscoverScreen(
    onOpenPodcast: (String) -> Unit,
    onOpenCategory: (PodcastGenre) -> Unit = {},
    focusSearch: Boolean = false,
    onSearchFocused: () -> Unit = {},
    vm: DiscoverViewModel = hiltViewModel(),
    opml: OpmlViewModel = hiltViewModel(),
    books: AudiobookImportViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    // the text lives in the UI (a round trip through the view model would drop fast keystrokes)
    var query by rememberSaveable { mutableStateOf(state.query) }
    val progress by opml.progress.collectAsStateWithLifecycle()
    val bookProgress by books.progress.collectAsStateWithLifecycle()
    val toast = LocalToaster.current
    val sheets = LocalSheetHost.current
    val resolver = LocalContext.current.contentResolver
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let { opml.importFile(resolver, it, toast) }
        }
    val folderPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            uri?.let { books.start(resolver, it) }
        }
    val subscribe: (String) -> Unit = { url ->
        vm.subscribe(url) { msg, id ->
            toast(msg)
            id?.let(onOpenPodcast)
        }
    }
    DiscoverContent(
        state = state,
        query = query,
        onQuery = {
            query = it
            vm.setQuery(it)
        },
        progress = progress,
        onImport = { picker.launch(arrayOf("*/*")) },
        bookProgress = bookProgress,
        onAddAudiobook = { folderPicker.launch(null) },
        onSubscribe = { subscribe(it) },
        onOpenPodcast = onOpenPodcast,
        focusSearch = focusSearch,
        onSearchFocused = onSearchFocused,
        onStore = { vm.setStore(it) },
        onRetryTrending = { vm.retryTrending() },
        onOpenChart = { p -> showChartPreview(sheets, p, state.subscribed, vm::describe, subscribe, onOpenPodcast) },
        onOpenCategory = onOpenCategory,
    )
}

/** Tapping a chart podcast: preview sheet with Follow / Open (shared with the category page). */
internal fun showChartPreview(
    sheets: app.podstash.ui.common.SheetHostState,
    p: ChartPodcast,
    subscribed: Set<String>,
    describe: suspend (String) -> String?,
    follow: (String) -> Unit,
    open: (String) -> Unit,
) {
    val feed = p.feedUrl
    sheets.show(p.title) { dismiss ->
        ChartPreview(
            p,
            subscribed = feed != null && feed in subscribed,
            describe = describe,
            onFollow = {
                dismiss()
                feed?.let(follow)
            },
            onOpen = {
                dismiss()
                feed?.let { open(StableIds.podcastId(it)) }
            },
        )
    }
}

@Composable
internal fun DiscoverContent(
    state: DiscoverState,
    query: String,
    onQuery: (String) -> Unit,
    progress: String?,
    onImport: () -> Unit,
    onSubscribe: (String) -> Unit,
    onOpenPodcast: (String) -> Unit,
    bookProgress: String? = null,
    onAddAudiobook: () -> Unit = {},
    focusSearch: Boolean = false,
    onSearchFocused: () -> Unit = {},
    onStore: (ChartStore) -> Unit = {},
    onRetryTrending: () -> Unit = {},
    onOpenChart: (ChartPodcast) -> Unit = {},
    onOpenCategory: (PodcastGenre) -> Unit = {},
) {
    val c = PodstashTheme.colors
    // the library's search button lands here with the field active (design/FLOWS.md §6.7)
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(focusSearch) {
        if (focusSearch) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
            onSearchFocused()
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
        item { TopBar("Discover") }
        item {
            Row(
                Modifier.padding(
                    horizontal = 16.dp,
                ).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surface).padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(PsIcon.Search, size = 20.dp, tint = c.textSecondary)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) PsText("Search podcasts or paste RSS URL", color = c.textSecondary, maxLines = 1)
                    BasicTextField(
                        value = query,
                        onValueChange = onQuery,
                        singleLine = true,
                        textStyle = PodstashTheme.type.body.copy(color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { if (state.isUrl) onSubscribe(query.trim()) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        PsIcon.Close,
                        size = 20.dp,
                        tint = c.textSecondary,
                        modifier = Modifier.clickable { onQuery("") },
                    )
                }
            }
        }
        item {
            Box(Modifier.padding(top = 8.dp)) {
                MenuRow(PsIcon.File, progress ?: "Import OPML", {
                    if (progress ==
                        null
                    ) {
                        onImport()
                    }
                }, chevron = true)
            }
        }
        // design/AUDIOBOOKS.md: next to Import OPML. Pick one book's folder or a parent folder of several books.
        item {
            MenuRow(PsIcon.Book, bookProgress ?: "Add audiobook", { if (bookProgress == null) onAddAudiobook() }, chevron = true)
        }
        searchResults(state, onSubscribe, onOpenPodcast)
        if (state.query.isBlank()) browse(state.charts, onStore, onRetryTrending, onOpenChart, onOpenCategory)
    }
}

/** Discover without a search: Trending (with the US | DE switch) and Categories (prototype `discover()`). */
private fun androidx.compose.foundation.lazy.LazyListScope.browse(
    charts: ChartsState,
    onStore: (ChartStore) -> Unit,
    onRetry: () -> Unit,
    onOpenChart: (ChartPodcast) -> Unit,
    onOpenCategory: (PodcastGenre) -> Unit,
) {
    item(key = "trending-head") {
        Row(
            Modifier.fillMaxWidth().padding(end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { SectionTitle("Trending") }
            StoreSwitch(charts.store, onStore, Modifier.padding(top = 8.dp))
        }
    }
    item(key = "trending") {
        when {
            charts.podcasts != null -> TrendingRow(charts.podcasts, onOpenChart)
            charts.error != null -> StatusText(charts.error, onRetry)
            else -> StatusText("Loading…")
        }
    }
    item(key = "categories-head") { SectionTitle("Categories", Modifier.padding(top = 8.dp)) }
    item(key = "categories") { CategoryChips(onOpenCategory) }
}

/** Search part of Discover: a pasted feed URL, matches in your library, then the iTunes results. */
private fun androidx.compose.foundation.lazy.LazyListScope.searchResults(
    state: DiscoverState,
    onSubscribe: (String) -> Unit,
    onOpenPodcast: (String) -> Unit,
) {
    if (state.isUrl) {
        item {
            val url = state.query.trim()
            SectionTitle("Feed URL")
            ResultRow(
                SearchResult(url.substringAfter("://").substringBefore('/'), url, url, null, null),
                url in state.subscribed,
                url in state.pending,
            ) { onSubscribe(url) }
        }
    }
    val local = state.libraryMatches
    if (local.isNotEmpty()) {
        item(key = "library-head") { SectionTitle("In your library", trailing = local.size.toString()) }
        items(local, key = { "lib-" + it.id }) { p ->
            ResultRow(
                SearchResult(p.title, p.author, p.feedUrl, p.artworkUrl, if (p.isAudiobook) "Audiobook" else p.category),
                subscribed = true,
                pending = false,
                hue = p.artHue,
            ) { onOpenPodcast(p.id) }
        }
    }
    if (!state.isUrl) {
        when {
            state.searching -> {
                item { StatusText("Searching…") }
            }

            state.error != null -> {
                item { StatusText(state.error) }
            }

            state.query.trim().length >= 2 && state.results.isEmpty() && local.isEmpty() -> {
                item { StatusText("No podcasts found") }
            }

            state.otherResults.isNotEmpty() -> {
                item { SectionTitle(if (local.isEmpty()) "Results" else "More podcasts") }
                items(state.otherResults, key = { it.feedUrl }) { r ->
                    ResultRow(r, r.feedUrl in state.subscribed, r.feedUrl in state.pending) {
                        if (r.feedUrl in state.subscribed) onOpenPodcast(StableIds.podcastId(r.feedUrl)) else onSubscribe(r.feedUrl)
                    }
                }
            }
        }
    }
}

@Composable
internal fun StatusText(
    text: String,
    onClick: (() -> Unit)? = null,
) = PsText(
    text,
    color = PodstashTheme.colors.textSecondary,
    modifier = (if (onClick != null) Modifier.fillMaxWidth().clickable(onClick = onClick) else Modifier).padding(16.dp),
)

@Composable
internal fun ResultRow(
    r: SearchResult,
    subscribed: Boolean,
    pending: Boolean,
    hue: Float? = null,
    onClick: () -> Unit,
) {
    val c = PodstashTheme.colors
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).bottomBorder(c.divider).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            r.title,
            hue ?: (r.title.hashCode() % 360).toFloat(),
            imageUrl = r.artworkUrl,
            cornerRadius = Radius.artSm,
            titleSize = 7.sp,
            modifier = Modifier.width(56.dp),
        )
        Column(Modifier.weight(1f)) {
            PsText(r.title, style = PodstashTheme.type.bodyStrong, maxLines = 2)
            PsText(
                listOfNotNull(
                    r.author.takeIf {
                        it.isNotBlank()
                    },
                    r.genre,
                ).joinToString(" · "),
                style = PodstashTheme.type.label,
                color = c.textSecondary,
                maxLines = 1,
            )
        }
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (subscribed) c.success else c.surfaceRaised),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (subscribed) {
                    PsIcon.Check
                } else if (pending) {
                    PsIcon.Clock
                } else {
                    PsIcon.Plus
                },
                size = 18.dp,
                tint = if (subscribed) c.onSuccess else c.accent,
            )
        }
    }
}
