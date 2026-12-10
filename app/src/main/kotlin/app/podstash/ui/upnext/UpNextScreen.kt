package app.podstash.ui.upnext

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.DangerButton
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.IconButton
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.TopBar
import app.podstash.core.designsystem.component.bottomBorder
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.model.EpisodeItem
import app.podstash.core.playback.NowPlaying
import app.podstash.ui.common.EmptyState
import app.podstash.ui.common.Format
import app.podstash.ui.common.ListReorderState
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class UpNextViewModel
    @Inject
    constructor(
        private val queue: QueueRepository,
    ) : ViewModel() {
        val items = queue.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

        fun setOrder(ids: List<String>) = viewModelScope.launch { queue.setOrder(ids) }

        fun clear() = viewModelScope.launch { queue.clear() }

        /** Long-press → Remove from Up Next: the episode stays unplayed and downloaded. */
        fun remove(id: String) = viewModelScope.launch { queue.remove(listOf(id)) }

        fun moveToTop(id: String) = viewModelScope.launch { queue.addToTop(listOf(id)) }

        fun moveToBottom(id: String) =
            viewModelScope.launch {
                queue.setOrder(queue.ids().filterNot { it == id } + id)
            }
    }

/** Up Next (prototype `upnext()`): now playing card and the queue, reordered by dragging the handle. */
@Composable
fun UpNextScreen(
    now: NowPlaying,
    onOpenPlayer: () -> Unit,
    onPlay: (String) -> Unit,
    vm: UpNextViewModel = hiltViewModel(),
) {
    val items by vm.items.collectAsStateWithLifecycle()
    val sheets = LocalSheetHost.current
    val toast = LocalToaster.current
    UpNextContent(
        now = now,
        items = items,
        onOpenPlayer = onOpenPlayer,
        onPlay = onPlay,
        onReorder = vm::setOrder,
        onLongPress = { item ->
            val id = item.episode.id
            val list = items.orEmpty()
            sheets.show(item.episode.title) { dismiss ->
                MenuRow(PsIcon.Close, "Remove from Up Next", {
                    vm.remove(id)
                    toast("Removed from Up Next")
                    dismiss()
                }, compact = true)
                if (list.firstOrNull()?.episode?.id != id) {
                    MenuRow(PsIcon.MoveTop, "Move to top", {
                        vm.moveToTop(id)
                        dismiss()
                    }, compact = true)
                }
                if (list.lastOrNull()?.episode?.id != id) {
                    MenuRow(PsIcon.MoveBottom, "Move to bottom", {
                        vm.moveToBottom(id)
                        dismiss()
                    }, compact = true)
                }
            }
        },
        onClear = {
            sheets.show("Clear Up Next?") { dismiss ->
                PsText(
                    "Removes all ${items?.size ?: 0} episodes from the queue. They stay unplayed and downloaded.",
                    color = PodstashTheme.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                DangerButton("Clear queue", {
                    vm.clear()
                    dismiss()
                }, Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp))
            }
        },
    )
}

@Composable
fun UpNextContent(
    now: NowPlaying,
    items: List<EpisodeItem>?,
    onOpenPlayer: () -> Unit,
    onPlay: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
    onClear: () -> Unit,
    onLongPress: (EpisodeItem) -> Unit = {},
) {
    val c = PodstashTheme.colors
    val list = remember { mutableStateListOf<EpisodeItem>() }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(items) {
        if (!dragging && items != null) {
            list.apply {
                clear()
                addAll(items)
            }
        }
    }
    val listState = rememberLazyListState()
    // the first two list items are the header and the summary: queue rows start at index HEAD
    val head = 2
    val reorder =
        remember(listState) {
            ListReorderState(listState, onMove = { from, to ->
                if (from - head in list.indices && to - head in list.indices) list.add(to - head, list.removeAt(from - head))
            }, onDrop = {
                dragging = false
                onReorder(list.map { it.episode.id })
            })
        }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
        item(key = ListReorderState.HEADER_KEY) {
            Column {
                TopBar("Up Next") {
                    IconButton(PsIcon.Trash, "Clear queue", onClear, enabled = list.isNotEmpty())
                }
                now.item?.let { n ->
                    SectionTitle("Now playing")
                    Row(
                        Modifier.padding(
                            horizontal = 16.dp,
                        ).fillMaxWidth().clip(
                            RoundedCornerShape(Radius.card),
                        ).background(c.surface).clickable(onClick = onOpenPlayer).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Artwork(
                            n.podcastTitle,
                            n.artHue ?: 210f,
                            imageUrl = n.artworkUrl,
                            titleSize = 8.sp,
                            modifier = Modifier.width(64.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            PsText(
                                n.episode.title,
                                style = PodstashTheme.type.bodyStrong.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                            )
                            PsText(
                                "${n.podcastTitle} · ${Format.minutes(now.durationMs - now.positionMs)} left",
                                style = PodstashTheme.type.label,
                                color = c.textSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
        item(key = "summary") {
            val total = list.sumOf { (it.episode.durationMs - it.episode.positionMs).coerceAtLeast(0) }
            SectionTitle("Next · ${list.size} ${if (list.size == 1) "episode" else "episodes"}", trailing = Format.minutes(total))
        }
        if (items != null && list.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    PsIcon.UpNext,
                    "Up Next is empty",
                    "New episodes land here by each podcast's \"Add to Up Next\" rule. You can also add episodes from a podcast page.",
                    modifier = Modifier.padding(top = 48.dp),
                )
            }
        }
        itemsIndexed(list, key = { _, entry -> entry.episode.id }) { i, item ->
            val index = i + head
            val isDragged = reorder.draggingIndex == index
            QueueRow(
                item = item,
                onClick = { onPlay(item.episode.id) },
                onLongClick = { onLongPress(item) },
                modifier =
                    Modifier
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer { translationY = if (isDragged) reorder.offsetY else 0f }
                        .background(if (isDragged) c.surfaceRaised else c.bg),
                handle =
                    Modifier.pointerInput(item.episode.id) {
                        detectDragGestures(
                            onDragStart = {
                                dragging = true
                                reorder.start(list.indexOfFirst { it.episode.id == item.episode.id } + head)
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                reorder.drag(amount.y)
                            },
                            onDragEnd = reorder::end,
                            onDragCancel = reorder::end,
                        )
                    },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun QueueRow(
    item: EpisodeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    handle: Modifier? = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val c = PodstashTheme.colors
    Row(
        modifier.fillMaxWidth().combinedClickable(
            onClick = onClick,
            onLongClick = onLongClick,
        ).bottomBorder(c.divider).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Artwork(
            item.podcastTitle,
            item.artHue ?: 210f,
            imageUrl = item.artworkUrl,
            cornerRadius = Radius.artSm,
            titleSize = 7.sp,
            modifier = Modifier.width(52.dp),
        )
        Column(Modifier.weight(1f)) {
            PsText(item.episode.title, style = PodstashTheme.type.bodyStrong, maxLines = 1)
            val e = item.episode
            val started = !e.isPlayed && e.positionMs > 0 && e.durationMs > 0
            PsText(
                "${item.podcastTitle} · ${Format.minutes(e.durationMs - e.positionMs)}${if (started) " left" else ""}",
                style = PodstashTheme.type.label,
                color = c.textSecondary,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp),
            )
            if (started) {
                androidx.compose.foundation.layout.Box(
                    Modifier
                        .padding(top = 6.dp)
                        .width(96.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(2.dp))
                        .background(c.divider),
                ) {
                    app.podstash.core.designsystem.component.ProgressLine(e.positionMs.toFloat() / e.durationMs, c.accent)
                }
            }
        }
        if (handle != null) Icon(PsIcon.Grip, tint = c.textTertiary, modifier = handle.padding(4.dp))
    }
}
