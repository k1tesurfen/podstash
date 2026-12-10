package app.podstash.ui.profile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.IconButton
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.SubBar
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.model.EpisodeItem
import app.podstash.core.playback.PlaybackEngine
import app.podstash.ui.common.EmptyState
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster
import app.podstash.ui.common.RangeSelectMenu
import app.podstash.ui.common.SelectionBar
import app.podstash.ui.common.selectRange
import app.podstash.ui.podcast.EpisodeRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DownloadsState(
    /** Null while loading. Newest first. */
    val items: List<EpisodeItem>? = null,
    val queued: Set<String> = emptySet(),
    val playingId: String? = null,
    val playing: Boolean = false,
    val selection: Set<String> = emptySet(),
) {
    val selecting: Boolean get() = selection.isNotEmpty()
}

@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel
class DownloadsViewModel
    @Inject
    constructor(
        private val episodes: EpisodeRepository,
        private val queue: QueueRepository,
        engine: PlaybackEngine,
    ) : ViewModel() {
        private val selection = MutableStateFlow(emptySet<String>())

        val state =
            combine(episodes.observeDownloadedItems(), queue.observeIds(), engine.state, selection) { items, ids, now, sel ->
                val present = items.map { it.episode.id }.toSet()
                DownloadsState(
                    items = items,
                    queued = ids.toSet() + listOfNotNull(now.episodeId),
                    playingId = now.episodeId,
                    playing = now.playing,
                    // a removed download drops out of the selection
                    selection = sel intersect present,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsState())

        private val visibleIds: List<String> get() = state.value.items.orEmpty().map { it.episode.id }

        fun startSelection(id: String) = selection.update { setOf(id) }

        fun toggle(id: String) = selection.update { if (id in it) it - id else it + id }

        fun selectAll() = selection.update { visibleIds.toSet() }

        fun selectAbove(id: String) = selection.update { selectRange(visibleIds, it, id, above = true) }

        fun selectBelow(id: String) = selection.update { selectRange(visibleIds, it, id, above = false) }

        fun clearSelection() = selection.update { emptySet() }

        fun removeDownloads(onDone: (Int) -> Unit) =
            withSelection { ids ->
                episodes.removeDownload(ids)
                onDone(ids.size)
            }

        fun markPlayed(onDone: (Int) -> Unit) =
            withSelection { ids ->
                episodes.markPlayed(ids)
                onDone(ids.size)
            }

        fun markUnplayed(onDone: (Int) -> Unit) =
            withSelection { ids ->
                episodes.markUnplayed(ids)
                onDone(ids.size)
            }

        /** Oldest first, like the podcast page's multi-select. */
        fun addToQueue(
            top: Boolean,
            onDone: (Int) -> Unit,
        ) = withSelection { ids ->
            val ordered = state.value.items.orEmpty().map { it.episode }.filter { it.id in ids }.sortedBy { it.publishedAt }.map { it.id }
            if (top) queue.addToTop(ordered) else queue.addToBottom(ordered)
            onDone(ids.size)
        }

        private fun withSelection(block: suspend (Set<String>) -> Unit) =
            viewModelScope.launch {
                val ids = state.value.selection
                selection.value = emptySet()
                if (ids.isNotEmpty()) block(ids)
            }
    }

/** Profile → Downloads, like Pocket Casts (design/FLOWS.md §6.6): episode rows, tap opens the episode, long-press selects. */
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onOpenEpisode: (String) -> Unit,
    onAutoDownloadSettings: () -> Unit,
    vm: DownloadsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sheets = LocalSheetHost.current
    val toast = LocalToaster.current
    DownloadsContent(
        state = state,
        onBack = onBack,
        onPlay = onPlay,
        actions =
            object : DownloadsActions {
                override fun open(id: String) {
                    if (state.selecting) vm.toggle(id) else onOpenEpisode(id)
                }

                override fun longPress(id: String) {
                    if (state.selecting) {
                        sheets.show(null) { dismiss ->
                            RangeSelectMenu({ vm.selectAbove(id) }, vm::selectAll, { vm.selectBelow(id) }, dismiss)
                        }
                    } else {
                        vm.startSelection(id)
                    }
                }

                override fun exitSelection() {
                    vm.clearSelection()
                }

                override fun removeDownloads() {
                    vm.removeDownloads { toast("$it downloads removed") }
                }

                override fun markPlayed() {
                    vm.markPlayed { toast("$it marked played") }
                }

                override fun playNext() {
                    vm.addToQueue(top = true) { toast("$it will play next") }
                }

                override fun addToEnd() {
                    vm.addToQueue(top = false) { toast("$it added to the end of Up Next") }
                }

                override fun selectionMenu() =
                    sheets.show("Selection") { dismiss ->
                        MenuRow(PsIcon.CheckCircle, "Select all", {
                            vm.selectAll()
                            dismiss()
                        }, compact = true)
                        MenuRow(PsIcon.Refresh, "Mark as unplayed", {
                            vm.markUnplayed { toast("$it marked unplayed") }
                            dismiss()
                        }, compact = true)
                    }

                override fun menu() =
                    sheets.show(null) { dismiss ->
                        MenuRow(PsIcon.Download, "Auto download settings", {
                            dismiss()
                            onAutoDownloadSettings()
                        }, compact = true, chevron = true)
                    }
            },
    )
}

interface DownloadsActions {
    fun open(id: String)

    fun longPress(id: String)

    fun exitSelection()

    fun removeDownloads()

    fun markPlayed()

    fun playNext()

    fun addToEnd()

    fun selectionMenu()

    fun menu()
}

@Composable
internal fun DownloadsContent(
    state: DownloadsState,
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    actions: DownloadsActions,
) {
    val c = PodstashTheme.colors
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.background(c.surface)) {
                SubBar("Downloads", onBack) { IconButton(PsIcon.More, "Downloads options", actions::menu) }
            }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
                if (state.items?.isEmpty() == true) {
                    item {
                        EmptyState(
                            PsIcon.Download,
                            "Nothing downloaded",
                            "New episodes download automatically (Settings → Auto download).",
                            modifier = Modifier.padding(top = 64.dp),
                        )
                    }
                }
                items(state.items.orEmpty(), key = { it.episode.id }) { item ->
                    val e = item.episode
                    EpisodeRow(
                        e = e,
                        selecting = state.selecting,
                        selected = e.id in state.selection,
                        onClick = { actions.open(e.id) },
                        onLongClick = { actions.longPress(e.id) },
                        onPlay = { onPlay(e.id) },
                        playing = state.playing && e.id == state.playingId,
                        queued = e.id in state.queued,
                        leading = {
                            Artwork(
                                item.podcastTitle,
                                item.artHue ?: 210f,
                                imageUrl = item.artworkUrl,
                                cornerRadius = Radius.artSm,
                                titleSize = 7.sp,
                                modifier = Modifier.width(52.dp),
                            )
                        },
                    )
                }
            }
        }
        AnimatedVisibility(state.selecting, modifier = Modifier.align(Alignment.TopCenter)) {
            SelectionBar(state.selection.size, actions::exitSelection) {
                IconButton(PsIcon.Close, "Remove download", actions::removeDownloads)
                IconButton(PsIcon.CheckCircle, "Mark as played", actions::markPlayed)
                IconButton(PsIcon.ListPlus, "Play next", actions::playNext)
                IconButton(PsIcon.UpNext, "Add to end of Up Next", actions::addToEnd)
                IconButton(PsIcon.More, "More", actions::selectionMenu)
            }
        }
    }
}
