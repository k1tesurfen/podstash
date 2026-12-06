package app.podstash.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.data.work.WorkScheduler
import app.podstash.core.model.AutoQueueMode
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.LibraryItem
import app.podstash.core.model.Podcast
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.playback.PlaybackEngine
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsState(
    val settings: GlobalSettings = GlobalSettings(),
    val podcasts: List<LibraryItem> = emptyList(),
    val downloadedCount: Int = 0,
    val downloadedBytes: Long = 0,
    val audiobookCount: Int = 0,
    val audiobookBytes: Long = 0,
)

@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val repo: SettingsRepository,
        private val podcasts: PodcastRepository,
        private val episodes: EpisodeRepository,
        private val engine: PlaybackEngine,
        private val work: WorkScheduler,
    ) : ViewModel() {
        val state: StateFlow<SettingsState> =
            combine(
                repo.settings,
                podcasts.observeLibrary(),
                episodes.observeDownloadedCount(),
                episodes.observeDownloadedBytes(),
                episodes.observeAudiobookBytes(),
            ) { s, all, n, b, books ->
                val (audiobooks, feeds) = all.partition { it.podcast.isAudiobook }
                SettingsState(s, feeds, n, b, audiobookCount = audiobooks.size, audiobookBytes = books)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsState())

        fun update(transform: (GlobalSettings) -> GlobalSettings) =
            viewModelScope.launch {
                val before = repo.current()
                repo.update(transform)
                if (repo.current().refreshIntervalMinutes != before.refreshIntervalMinutes) work.schedulePeriodicRefresh()
            }

        /** Auto add to Up Next overview: tap cycles Top → Bottom → Off. */
        fun cycleAutoQueue(podcastId: String) =
            viewModelScope.launch {
                podcasts.update(podcastId) {
                    it.copy(
                        autoQueueMode =
                            when (it.autoQueueMode) {
                                AutoQueueMode.TOP -> AutoQueueMode.BOTTOM
                                AutoQueueMode.BOTTOM -> AutoQueueMode.OFF
                                AutoQueueMode.OFF -> AutoQueueMode.TOP
                            },
                    )
                }
            }

        fun deleteAllDownloads(onDone: () -> Unit) =
            viewModelScope.launch {
                engine.state.value.item?.let { if (it.episode.isDownloaded) Unit }
                episodes.deleteAllDownloads()
                onDone()
            }
    }

@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel(assistedFactory = PodcastSettingsViewModel.Factory::class)
class PodcastSettingsViewModel
    @AssistedInject
    constructor(
        @Assisted val podcastId: String,
        private val podcasts: PodcastRepository,
        private val episodes: EpisodeRepository,
        private val engine: PlaybackEngine,
        repo: SettingsRepository,
        private val covers: app.podstash.core.data.audiobook.AudiobookCovers,
        private val artHues: app.podstash.ArtHueResolver,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(podcastId: String): PodcastSettingsViewModel
        }

        /** Book settings → Cover: copies the picked image file into the book and recomputes the tint from it. */
        fun setCover(
            resolver: android.content.ContentResolver,
            uri: android.net.Uri,
            onResult: (String) -> Unit,
        ) = viewModelScope.launch {
            val r =
                try {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { resolver.openInputStream(uri) }?.use {
                        covers.replace(podcastId, it)
                    } ?: app.podstash.core.data.audiobook.AudiobookCovers.Result.Failed("Couldn't open the file")
                } catch (e: java.io.IOException) {
                    app.podstash.core.data.audiobook.AudiobookCovers.Result.Failed(e.message ?: "Couldn't read the file")
                }
            when (r) {
                app.podstash.core.data.audiobook.AudiobookCovers.Result.Replaced -> {
                    onResult("Cover changed")
                    artHues.resolveMissing()
                }

                is app.podstash.core.data.audiobook.AudiobookCovers.Result.Failed -> {
                    onResult("Couldn't change the cover: ${r.reason}")
                }
            }
        }

        /** Sets the "played through" cutoff and marks everything up to it as played (ARCHITECTURE.md §4.6). */
        fun setCutoff(date: java.time.LocalDate?) =
            viewModelScope.launch {
                val cutoff = date?.let { app.podstash.core.model.ImportCutoff.ByDate(it) }
                podcasts.update(podcastId) { it.copy(playedThroughCutoff = cutoff) }
                if (cutoff != null) {
                    val ids =
                        cutoff.episodesToMarkPlayed(
                            episodes.forPodcast(podcastId).filter {
                                !it.isPlayed
                            },
                            java.time.ZoneId.systemDefault(),
                        )
                    engine.stopIfPlaying(ids)
                    episodes.markPlayed(ids)
                }
            }

        val podcast: StateFlow<Podcast?> = podcasts.observe(podcastId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
        val settings: StateFlow<GlobalSettings> =
            repo.settings.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                GlobalSettings(),
            )

        /** "Custom for this podcast": copies the global effects in, or drops the podcast's own effects. */
        fun setCustomEffects(on: Boolean) =
            viewModelScope.launch {
                val defaults = settings.value.defaultsFor(podcast.value)
                podcasts.update(podcastId) { it.copy(overrides = SettingsPrecedence.withEffectsScope(it.overrides, defaults, on)) }
            }

        fun update(transform: (Podcast) -> Podcast) = viewModelScope.launch { podcasts.update(podcastId, transform) }

        fun unfollow(onDone: () -> Unit) =
            viewModelScope.launch {
                val plan = podcasts.unfollow(podcastId, engine.state.value.episodeId)
                plan.stopPlaybackOf?.let { engine.stop() }
                onDone()
            }
    }
