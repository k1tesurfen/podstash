package app.podstash.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podstash.core.designsystem.component.CoverTile
import app.podstash.core.designsystem.component.IconButton
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PullToRefreshBox
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.TopBar
import app.podstash.core.model.LibraryItem
import app.podstash.core.model.LibraryLayout
import app.podstash.core.model.LibrarySort
import app.podstash.ui.common.EmptyState
import app.podstash.ui.common.GridReorderState
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.bleed

/** Podcasts tab: cover grid with unplayed badges (prototype `library()`). */
@Composable
fun LibraryScreen(
    onOpenPodcast: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    vm: LibraryViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    LibraryContent(state, refreshing, onOpenPodcast, onSearch, onOpenMenu, vm::refresh, vm::saveOrder)
}

@Composable
fun LibraryContent(
    state: LibraryState,
    refreshing: Boolean,
    onOpenPodcast: (String) -> Unit,
    onSearch: () -> Unit,
    onOpenMenu: () -> Unit,
    onRefresh: () -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    // Drag & drop works on a local copy. Otherwise the grid draws straight from [state]: copying it in an effect lagged
    // ~0.6 s behind on a cold start and showed "No podcasts yet" before the podcasts.
    val dragPodcasts = remember { mutableStateListOf<LibraryItem>() }
    val dragBooks = remember { mutableStateListOf<LibraryItem>() }
    var dragging by remember { mutableStateOf(false) }
    // stays true after a drop until the database sends the new order, so the tiles don't jump back meanwhile
    var showCopy by remember { mutableStateOf(false) }
    LaunchedEffect(state.items, state.books) { if (!dragging) showCopy = false }
    val startDrag = {
        dragPodcasts.apply {
            clear()
            addAll(state.items)
        }
        dragBooks.apply {
            clear()
            addAll(state.books)
        }
        showCopy = true
        dragging = true
    }
    val podcasts = if (showCopy) dragPodcasts else state.items
    val books = if (showCopy) dragBooks else state.books
    val grid = rememberLazyGridState()
    val reorder =
        remember(grid) {
            GridReorderState(
                grid,
                onMove = { from, to ->
                    listOf(dragPodcasts, dragBooks).forEach { list ->
                        val i = list.indexOfFirst { it.podcast.id == from }
                        val j = list.indexOfFirst { it.podcast.id == to }
                        if (i >= 0 && j >= 0) list.add(j, list.removeAt(i))
                    }
                },
                onDrop = {
                    dragging = false
                    onReorder(dragPodcasts.map { it.podcast.id })
                    onReorder(dragBooks.map { it.podcast.id })
                },
            )
        }
    val big = state.layout == LibraryLayout.LARGE
    val canReorder = state.sort == LibrarySort.MANUAL

    PullToRefreshBox(refreshing = refreshing, onRefresh = onRefresh, modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = grid,
            columns = GridCells.Fixed(if (big) 3 else 4),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = LocalChromePadding.current.calculateBottomPadding()),
            horizontalArrangement = Arrangement.spacedBy(if (big) 12.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (big) 12.dp else 10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "topbar") {
                TopBar("Podcasts", modifier = Modifier.bleed(16.dp)) {
                    IconButton(PsIcon.Search, "Search", onSearch)
                    IconButton(PsIcon.More, "Sort and layout", onOpenMenu)
                }
            }
            if (state.failing.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "refresh-errors") { RefreshErrors(state.failing) }
            }
            if (state.loaded && state.items.isEmpty() && state.books.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    Column(Modifier.padding(top = 96.dp)) {
                        EmptyState(
                            PsIcon.Grid,
                            "No podcasts yet",
                            "Search for podcasts or import an OPML file on the Discover tab.",
                            "Discover",
                            onSearch,
                        )
                    }
                }
            }
            tiles(podcasts, reorder, canReorder, big, state.badges, onOpenPodcast, startDrag)
            // design/AUDIOBOOKS.md: own section below the podcasts, hidden while there are no audiobooks
            if (books.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "audiobooks-title") {
                    SectionTitle("Audiobooks", Modifier.bleed(16.dp).padding(top = 8.dp))
                }
                tiles(books, reorder, canReorder, big, state.badges, onOpenPodcast, startDrag)
            }
        }
    }
}

private fun LazyGridScope.tiles(
    section: List<LibraryItem>,
    reorder: GridReorderState,
    canReorder: Boolean,
    big: Boolean,
    badges: Boolean,
    onOpen: (String) -> Unit,
    onDragStart: () -> Unit,
) = items(section, key = { it.podcast.id }) { item ->
    val isDragged = reorder.draggingKey == item.podcast.id
    Box(
        Modifier
            .zIndex(if (isDragged) 1f else 0f)
            .graphicsLayer {
                if (isDragged) {
                    translationX = reorder.offset.x
                    translationY = reorder.offset.y
                    scaleX = 1.08f
                    scaleY = 1.08f
                }
            }
            .then(
                if (canReorder) {
                    Modifier.pointerInput(item.podcast.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                onDragStart()
                                reorder.start(item.podcast.id)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                reorder.drag(amount) { key -> section.any { it.podcast.id == key } }
                            },
                            onDragEnd = reorder::end,
                            onDragCancel = reorder::end,
                        )
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        val book = item.bookProgress
        CoverTile(
            title = item.podcast.title,
            hue = item.podcast.artHue ?: 210f,
            imageUrl = item.podcast.artworkUrl,
            unplayed = if (book == null) item.unplayedCount else 0,
            showBadge = badges,
            titleSize = if (big) 14.sp else 11.sp,
            bookProgress = book?.takeIf { it.started }?.fraction,
            finished = book?.finished == true,
            onClick = { onOpen(item.podcast.id) },
        )
    }
}

/** Library ⋮ menu (design round 2): sort, grid size, unplayed badges. */
@Composable
fun LibraryMenu(vm: LibraryViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val divider = app.podstash.core.designsystem.component.sheetDivider(app.podstash.core.designsystem.component.SheetStyle.Plain)
    app.podstash.core.designsystem.component.FxRow(PsIcon.List, divider) {
        app.podstash.core.designsystem.component.FxName("Sort by")
        app.podstash.core.designsystem.component.SegmentedControl(
            listOf(LibrarySort.MANUAL to "Drag & drop", LibrarySort.NAME to "Name", LibrarySort.LATEST_EPISODE to "Latest episode"),
            state.sort,
            { v -> vm.update { it.copy(librarySort = v) } },
            compact = true,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    app.podstash.core.designsystem.component.FxRow(PsIcon.Grid, divider) {
        app.podstash.core.designsystem.component.FxName("Layout")
        app.podstash.core.designsystem.component.SegmentedControl(
            listOf(LibraryLayout.LARGE to "Large grid", LibraryLayout.SMALL to "Small grid"),
            state.layout,
            { v -> vm.update { it.copy(libraryLayout = v) } },
            compact = true,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
    app.podstash.core.designsystem.component.FxRow(PsIcon.Info, divider) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            app.podstash.core.designsystem.component.FxName("Unplayed badges", Modifier.weight(1f))
            app.podstash.core.designsystem.component.Toggle(state.badges, { v -> vm.update { it.copy(showUnplayedBadges = v) } })
        }
    }
}

/** Quiet hint about feeds that couldn't be refreshed; tap for the list (design/FLOWS.md §3). */
@Composable
private fun RefreshErrors(failing: List<LibraryItem>) {
    val c = app.podstash.core.designsystem.theme.PodstashTheme.colors
    val sheets = app.podstash.ui.common.LocalSheetHost.current
    val n = failing.size
    app.podstash.core.designsystem.component.PsText(
        "Couldn't refresh $n ${if (n == 1) "podcast" else "podcasts"}",
        style = app.podstash.core.designsystem.theme.PodstashTheme.type.label,
        color = c.textSecondary,
        modifier =
            Modifier
                .padding(bottom = 4.dp)
                .clickable {
                    sheets.show("Couldn't refresh") {
                        failing.forEach { item ->
                            app.podstash.core.designsystem.component.SettingsRow(
                                item.podcast.title,
                                description = item.podcast.lastRefreshError,
                            )
                        }
                        app.podstash.core.designsystem.component.Footnote(
                            "podstash tries again with the next refresh. Pull down on the library to retry now.",
                            Modifier.padding(top = 12.dp),
                        )
                    }
                },
    )
}
