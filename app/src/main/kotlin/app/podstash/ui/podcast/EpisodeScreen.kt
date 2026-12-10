package app.podstash.ui.podcast

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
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
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PlayPauseButton
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.RoundButton
import app.podstash.core.designsystem.component.bottomBorder
import app.podstash.core.designsystem.component.topBorder
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.model.DownloadState
import app.podstash.core.model.EpisodeItem
import app.podstash.core.playback.PlaybackEngine
import app.podstash.ui.common.Format
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster
import app.podstash.ui.common.ShowNotes
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EpisodeState(
    val item: EpisodeItem? = null,
    val queued: Boolean = false,
    /** This episode is loaded in the player and playing right now. */
    val playing: Boolean = false,
)

@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel(assistedFactory = EpisodeViewModel.Factory::class)
class EpisodeViewModel
    @AssistedInject
    constructor(
        @Assisted val episodeId: String,
        private val episodes: EpisodeRepository,
        private val queue: QueueRepository,
        engine: PlaybackEngine,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(episodeId: String): EpisodeViewModel
        }

        val state: StateFlow<EpisodeState> =
            combine(episodes.observeItem(episodeId), queue.observeIds(), engine.state) { item, ids, now ->
                EpisodeState(item, episodeId in ids, now.episodeId == episodeId && now.playing)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EpisodeState())

        fun addToQueue(top: Boolean) =
            viewModelScope.launch { if (top) queue.addToTop(listOf(episodeId)) else queue.addToBottom(listOf(episodeId)) }

        fun removeFromQueue() = viewModelScope.launch { queue.remove(listOf(episodeId)) }

        fun markPlayed() = viewModelScope.launch { episodes.markPlayed(listOf(episodeId)) }

        fun markUnplayed() = viewModelScope.launch { episodes.markUnplayed(listOf(episodeId)) }

        fun markThisAndOlder() = viewModelScope.launch { episodes.markThisAndOlderPlayed(episodeId) }

        fun download() = viewModelScope.launch { episodes.requestDownload(listOf(episodeId)) }

        fun removeDownload() = viewModelScope.launch { episodes.removeDownload(listOf(episodeId)) }
    }

/** Episode details (modelled on Pocket Casts, design/FLOWS.md §11): artwork, play, actions and the show notes. */
@Composable
fun EpisodeScreen(
    episodeId: String,
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    onOpenPodcast: (String) -> Unit,
    vm: EpisodeViewModel = hiltViewModel<EpisodeViewModel, EpisodeViewModel.Factory>(key = episodeId) { it.create(episodeId) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val sheets = LocalSheetHost.current
    val toast = LocalToaster.current
    EpisodeContent(
        state = state,
        onBack = onBack,
        onPlay = { onPlay(episodeId) },
        onOpenPodcast = { state.item?.let { onOpenPodcast(it.episode.podcastId) } },
        actions =
            object : EpisodeActions {
                override fun download() {
                    val e = state.item?.episode ?: return
                    when (e.downloadState) {
                        DownloadState.NONE, DownloadState.FAILED -> {
                            vm.download()
                            toast("Downloading")
                        }

                        DownloadState.QUEUED, DownloadState.DOWNLOADING -> {
                            vm.removeDownload()
                            toast("Download cancelled")
                        }

                        DownloadState.DOWNLOADED -> {
                            vm.removeDownload()
                            toast("Download removed")
                        }

                        DownloadState.LOCAL -> {
                            Unit
                        }
                    }
                }

                override fun upNext() {
                    if (state.queued) {
                        vm.removeFromQueue()
                        toast("Removed from Up Next")
                    } else {
                        sheets.show("Add to Up Next") { dismiss ->
                            MenuRow(PsIcon.ListPlus, "Play next", {
                                vm.addToQueue(top = true)
                                dismiss()
                            }, compact = true)
                            MenuRow(PsIcon.UpNext, "Play last", {
                                vm.addToQueue(top = false)
                                dismiss()
                            }, compact = true)
                        }
                    }
                }

                override fun played() {
                    if (state.item?.episode?.isPlayed == true) vm.markUnplayed() else vm.markPlayed()
                }

                override fun thisAndOlder() {
                    vm.markThisAndOlder()
                    toast("This and all older episodes marked played")
                }
            },
    )
}

interface EpisodeActions {
    fun download()

    fun upNext()

    fun played()

    fun thisAndOlder()
}

@Composable
fun EpisodeContent(
    state: EpisodeState,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onOpenPodcast: () -> Unit,
    actions: EpisodeActions,
) {
    val item = state.item ?: return
    val e = item.episode
    val c = PodstashTheme.colors
    val hue = item.artHue ?: 210f
    CompositionLocalProvider(LocalArtHue provides hue) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalChromePadding.current)) {
            Box(Modifier.fillMaxWidth()) {
                HeroGlow(hue)
                Column(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) { RoundButton(PsIcon.Back, "Back", onBack) }
                    Artwork(
                        title = item.podcastTitle,
                        hue = hue,
                        imageUrl = item.artworkUrl,
                        titleSize = 20.sp,
                        modifier =
                            Modifier
                                .padding(bottom = 20.dp)
                                .width(170.dp)
                                .dropShadow(
                                    RoundedCornerShape(Radius.art),
                                    Shadow(40.dp, Color.Black.copy(alpha = 0.4f), offset = DpOffset(0.dp, 10.dp)),
                                ),
                    )
                    PsText(
                        e.title,
                        style = PodstashTheme.type.title.copy(fontSize = 24.sp, lineHeight = (24 * 1.25).sp),
                        textAlign = TextAlign.Center,
                    )
                    PsText(
                        item.podcastTitle,
                        color = c.accent,
                        maxLines = 1,
                        modifier = Modifier.padding(top = 6.dp).clickable(onClick = onOpenPodcast).padding(4.dp),
                    )
                    PsText(
                        meta(e),
                        style = PodstashTheme.type.overline,
                        color = c.textSecondary,
                        uppercase = true,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    PlayPauseButton(state.playing, onPlay, Modifier.padding(vertical = 20.dp), size = 72.dp, iconSize = 32.dp)
                }
            }
            ActionRow(state, actions)
            ShowNotes(
                e.description,
                Modifier.padding(16.dp),
                style = PodstashTheme.type.body.copy(lineHeight = (16 * 1.55).sp),
            )
        }
    }
}

private fun meta(e: app.podstash.core.model.Episode): String {
    val started = !e.isPlayed && e.positionMs > 0 && e.durationMs > 0
    val length =
        when {
            e.durationMs <= 0 -> null
            started -> "${Format.minutes(e.durationMs - e.positionMs)} left"
            else -> Format.minutes(e.durationMs)
        }
    return listOfNotNull(Format.date(e.publishedAt), length, "Played".takeIf { e.isPlayed }).joinToString(" · ")
}

@Composable
private fun ActionRow(
    state: EpisodeState,
    actions: EpisodeActions,
) {
    val e = state.item?.episode ?: return
    val c = PodstashTheme.colors
    Row(Modifier.fillMaxWidth().topBorder(c.divider).bottomBorder(c.divider).padding(vertical = 12.dp, horizontal = 8.dp)) {
        if (e.downloadState != DownloadState.LOCAL) {
            val (icon, label) =
                when (e.downloadState) {
                    DownloadState.DOWNLOADED -> PsIcon.Downloaded to "Downloaded"
                    DownloadState.QUEUED -> PsIcon.Clock to "Queued"
                    DownloadState.DOWNLOADING -> PsIcon.Download to "Downloading"
                    else -> PsIcon.Download to (if (e.sizeBytes > 0) Format.bytes(e.sizeBytes) else "Download")
                }
            ActionButton(icon, label, actions::download, highlighted = e.downloadState == DownloadState.DOWNLOADED)
        }
        if (e.chapterNumber == null) {
            ActionButton(
                if (state.queued) PsIcon.UpNext else PsIcon.ListPlus,
                if (state.queued) "In Up Next" else "Up Next",
                actions::upNext,
                highlighted = state.queued,
            )
        }
        ActionButton(PsIcon.CheckCircle, if (e.isPlayed) "Played" else "Mark played", actions::played, highlighted = e.isPlayed)
        ActionButton(PsIcon.Archive, "Played up to here", actions::thisAndOlder)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionButton(
    icon: PsIcon,
    label: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
) {
    val c = PodstashTheme.colors
    Column(
        Modifier
            .weight(1f)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, tint = if (highlighted) c.accent else c.textSecondary)
        PsText(
            label,
            style = PodstashTheme.type.label,
            color = if (highlighted) c.accent else c.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}
