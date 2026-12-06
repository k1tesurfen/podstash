package app.podstash.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.data.work.WorkScheduler
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.LibraryItem
import app.podstash.core.model.LibraryLayout
import app.podstash.core.model.LibrarySort
import app.podstash.core.model.NaturalOrder
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class LibraryState(
    /** Podcasts. */
    val items: List<LibraryItem> = emptyList(),
    /** Audiobooks: their own section below the podcasts (design/AUDIOBOOKS.md). */
    val books: List<LibraryItem> = emptyList(),
    val loaded: Boolean = false,
    val sort: LibrarySort = LibrarySort.MANUAL,
    val layout: LibraryLayout = LibraryLayout.SMALL,
    val badges: Boolean = true,
) {
    /** Podcasts whose last refresh failed (quiet hint in the library). */
    val failing: List<LibraryItem> get() = items.filter { it.podcast.lastRefreshError != null }
}

@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        private val podcasts: PodcastRepository,
        private val settings: SettingsRepository,
        private val work: WorkScheduler,
        workManager: WorkManager,
    ) : ViewModel() {
        val state: StateFlow<LibraryState> =
            combine(podcasts.observeLibrary(), settings.settings) { all, s ->
                val (books, items) = all.partition { it.podcast.isAudiobook }
                LibraryState(
                    items = sorted(items, s.librarySort),
                    books = sorted(books, s.librarySort),
                    loaded = true,
                    sort = s.librarySort,
                    layout = s.libraryLayout,
                    badges = s.showUnplayedBadges,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryState())

        /** True while a pull-to-refresh is running. */
        val refreshing: StateFlow<Boolean> =
            workManager.getWorkInfosForUniqueWorkFlow(WorkScheduler.REFRESH_NOW)
                .map { infos -> infos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED } }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

        fun refresh() = work.refreshNow()

        fun update(transform: (GlobalSettings) -> GlobalSettings) = viewModelScope.launch { settings.update(transform) }

        fun saveOrder(ids: List<String>) = viewModelScope.launch { podcasts.reorder(ids) }

        private val LibraryItem.sortName: String get() = podcast.title.lowercase().removePrefix("the ")

        private fun sorted(
            items: List<LibraryItem>,
            sort: LibrarySort,
        ) = when (sort) {
            LibrarySort.MANUAL -> items
            LibrarySort.NAME -> items.sortedWith { a, b -> NaturalOrder.compare(a.sortName, b.sortName) }
            LibrarySort.LATEST_EPISODE -> items.sortedByDescending { it.latestEpisodeAt ?: Instant.EPOCH }
        }
    }
