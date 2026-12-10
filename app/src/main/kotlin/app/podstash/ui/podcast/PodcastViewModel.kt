package app.podstash.ui.podcast

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.data.sync.FeedSync
import app.podstash.core.model.Audiobook
import app.podstash.core.model.BookProgress
import app.podstash.core.model.DownloadState
import app.podstash.core.model.Episode
import app.podstash.core.model.EpisodeGroup
import app.podstash.core.model.EpisodeOrder
import app.podstash.core.model.EpisodeSort
import app.podstash.core.model.Podcast
import app.podstash.core.playback.PlaybackEngine
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

data class PodcastState(
    val podcast: Podcast? = null,
    val episodes: List<Episode> = emptyList(),
    val visible: List<Episode> = emptyList(),
    val playedCount: Int = 0,
    val showPlayed: Boolean = false,
    val query: String = "",
    val selection: Set<String> = emptySet(),
    val detailsExpanded: Boolean = true,
    val nextEpisodeHint: String? = null,
    // audiobooks (design/AUDIOBOOKS.md): every chapter in book order, played ones dimmed
    val chapters: List<Episode> = emptyList(),
    val book: BookProgress? = null,
    val continueChapter: Episode? = null,
    /** The episode/chapter loaded in the player, and whether it is playing right now. */
    val playingId: String? = null,
    val playing: Boolean = false,
    /** Episodes in Up Next (row icon). */
    val queued: Set<String> = emptySet(),
    /** [visible] sorted and grouped as chosen in the ⋮ menu. */
    val sections: List<EpisodeOrder.Section> = emptyList(),
) {
    val selecting: Boolean get() = selection.isNotEmpty()
}

@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel(assistedFactory = PodcastViewModel.Factory::class)
class PodcastViewModel
    @AssistedInject
    constructor(
        @Assisted val podcastId: String,
        private val podcasts: PodcastRepository,
        private val episodes: EpisodeRepository,
        private val queue: QueueRepository,
        private val engine: PlaybackEngine,
        private val sync: FeedSync,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(podcastId: String): PodcastViewModel
        }

        private val ui = MutableStateFlow(PodcastState())

        val state: StateFlow<PodcastState> =
            combine(
                podcasts.observe(podcastId),
                episodes.observeForPodcast(podcastId),
                ui,
                engine.state,
                queue.observeIds(),
            ) { p, eps, u, now, queueIds ->
                val playingId = now.episodeId
                // the episode in the player stays in the list (with its progress); it is only played once it's finished
                val all = eps
                val q = u.query.trim().lowercase()
                val filtered = all.filter { (u.showPlayed || !it.isPlayed) && (q.isEmpty() || it.title.lowercase().contains(q)) }
                val sections = EpisodeOrder.arrange(filtered, p?.episodeSort ?: EpisodeSort.NEWEST, p?.episodeGroup ?: EpisodeGroup.NONE)
                u.copy(
                    podcast = p,
                    episodes = all,
                    visible = sections.flatMap { it.episodes },
                    sections = sections,
                    playedCount = all.count { it.isPlayed },
                    nextEpisodeHint = if (p?.isAudiobook == true) null else nextEpisodeHint(eps),
                    chapters = if (p?.isAudiobook == true) Audiobook.ordered(eps) else emptyList(),
                    book = if (p?.isAudiobook == true) Audiobook.progress(eps) else null,
                    continueChapter = if (p?.isAudiobook == true) Audiobook.continueChapter(eps) else null,
                    playingId = playingId,
                    playing = now.playing,
                    queued = queueIds.toSet() + listOfNotNull(playingId),
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PodcastState())

        fun setQuery(q: String) = ui.update { it.copy(query = q) }

        fun toggleShowPlayed() = ui.update { it.copy(showPlayed = !it.showPlayed) }

        fun toggleDetails() = ui.update { it.copy(detailsExpanded = !it.detailsExpanded) }

        fun startSelection(id: String) = ui.update { it.copy(selection = setOf(id)) }

        fun toggleSelection(id: String) =
            ui.update {
                it.copy(
                    selection =
                        if (id in
                            it.selection
                        ) {
                            it.selection - id
                        } else {
                            it.selection + id
                        },
                )
            }

        fun selectAll() = ui.update { it.copy(selection = state.value.visible.map { e -> e.id }.toSet()) }

        /** Long-press while selecting: adds every visible episode above (or below) [id], including it. */
        fun selectAbove(id: String) = selectRange(id, above = true)

        fun selectBelow(id: String) = selectRange(id, above = false)

        private fun selectRange(
            id: String,
            above: Boolean,
        ) = ui.update {
            val ids = state.value.visible.map { e -> e.id }
            val i = ids.indexOf(id)
            if (i < 0) return@update it
            it.copy(selection = it.selection + (if (above) ids.subList(0, i + 1) else ids.subList(i, ids.size)))
        }

        fun clearSelection() = ui.update { it.copy(selection = emptySet()) }

        fun markSelectedPlayed(onDone: (Int) -> Unit) =
            withSelection { ids ->
                episodes.markPlayed(ids)
                onDone(ids.size)
            }

        fun markSelectedUnplayed(onDone: (Int) -> Unit) =
            withSelection { ids ->
                episodes.markUnplayed(ids)
                onDone(ids.size)
            }

        /** Oldest first, so a run of episodes plays in release order whether it goes to the top or the end. */
        fun queueSelected(
            top: Boolean,
            onDone: (Int) -> Unit,
        ) = withSelection { ids ->
            val ordered = state.value.episodes.filter { it.id in ids }.sortedBy { it.publishedAt }.map { it.id }
            if (top) queue.addToTop(ordered) else queue.addToBottom(ordered)
            onDone(ids.size)
        }

        fun downloadSelected(onDone: (Int) -> Unit) =
            withSelection { ids ->
                episodes.requestDownload(ids)
                onDone(ids.size)
            }

        fun removeSelectedDownloads(onDone: (Int) -> Unit) =
            withSelection { ids ->
                episodes.removeDownload(ids)
                onDone(ids.size)
            }

        /** Finished book → Listen again: every chapter unplayed (positions back to 0), then chapter 1 plays. */
        fun listenAgain(play: (String) -> Unit) =
            viewModelScope.launch {
                val chapters = Audiobook.ordered(state.value.episodes)
                val first = chapters.firstOrNull() ?: return@launch
                episodes.markUnplayed(chapters.map { it.id })
                play(first.id)
            }

        fun markThisAndOlder(id: String) = viewModelScope.launch { episodes.markThisAndOlderPlayed(id) }

        fun markPlayed(id: String) = viewModelScope.launch { episodes.markPlayed(listOf(id)) }

        fun markUnplayed(id: String) = viewModelScope.launch { episodes.markUnplayed(listOf(id)) }

        fun addToQueue(
            id: String,
            top: Boolean,
        ) = viewModelScope.launch { if (top) queue.addToTop(listOf(id)) else queue.addToBottom(listOf(id)) }

        /** ⋮ → Sort episodes: saved on the podcast, so it is remembered (and exported in the OPML). */
        fun setSort(sort: EpisodeSort) = viewModelScope.launch { podcasts.update(podcastId) { it.copy(episodeSort = sort) } }

        /** ⋮ → Group episodes. */
        fun setGroup(group: EpisodeGroup) = viewModelScope.launch { podcasts.update(podcastId) { it.copy(episodeGroup = group) } }

        /** ⋮ → Refresh episode list: this podcast only. [onDone] gets a short message for a toast. */
        fun refresh(onDone: (String) -> Unit) =
            viewModelScope.launch {
                val r = sync.refresh(podcastId)
                onDone(
                    when {
                        r.error != null -> "Refresh failed: ${r.error}"
                        r.newEpisodes == 1 -> "1 new episode"
                        r.newEpisodes > 1 -> "${r.newEpisodes} new episodes"
                        else -> "No new episodes"
                    },
                )
            }

        /** What ⋮ → Download all would fetch: unplayed episodes that are not downloaded or on their way. */
        fun downloadAllCandidates(): List<Episode> =
            state.value.episodes.filter { !it.isPlayed && it.downloadState in setOf(DownloadState.NONE, DownloadState.FAILED) }

        fun downloadAll(onDone: (Int) -> Unit) =
            viewModelScope.launch {
                val ids = downloadAllCandidates().sortedBy { it.publishedAt }.map { it.id }
                episodes.requestDownload(ids)
                onDone(ids.size)
            }

        /** ⋮ → Mark all as played (Pocket Casts' "Archive all"; podstash has no separate archive state). */
        fun markAllPlayed(onDone: (Int) -> Unit) =
            viewModelScope.launch {
                val ids = state.value.episodes.filterNot { it.isPlayed }.map { it.id }
                episodes.markPlayed(ids)
                onDone(ids.size)
            }

        fun download(id: String) = viewModelScope.launch { episodes.requestDownload(listOf(id)) }

        fun removeDownload(id: String) = viewModelScope.launch { episodes.removeDownload(listOf(id)) }

        private fun withSelection(block: suspend (Set<String>) -> Unit) =
            viewModelScope.launch {
                val ids = ui.value.selection
                ui.update { it.copy(selection = emptySet()) }
                if (ids.isNotEmpty()) block(ids)
            }

        /** "Next episode Wednesday": median gap of the last releases added to the newest one. */
        private fun nextEpisodeHint(eps: List<Episode>): String? {
            val dates = eps.map { it.publishedAt }.sortedDescending().take(8)
            if (dates.size < 3) return null
            val gaps = dates.zipWithNext { a, b -> Duration.between(b, a).toHours() }.sorted()
            val median = gaps[gaps.size / 2]
            if (median <= 0) return null
            val next = dates.first().plus(Duration.ofHours(median))
            val now = Instant.now()
            return when {
                median >= 24 * 21 -> {
                    "New episodes about every ${median / 24 / 7} weeks"
                }

                next.isBefore(now) -> {
                    "Next episode expected soon"
                }

                Duration.between(now, next).toDays() < 7 -> {
                    val d = next.atZone(ZoneId.systemDefault()).dayOfWeek
                    "Next episode ${d.displayName()}"
                }

                else -> {
                    "New episodes about every ${median / 24} days"
                }
            }
        }

        private fun DayOfWeek.displayName() = name.lowercase().replaceFirstChar { it.uppercase() }
    }
