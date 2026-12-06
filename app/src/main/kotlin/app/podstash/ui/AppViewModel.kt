package app.podstash.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.util.UnstableApi
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.data.repository.StatsRepository
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.model.TrimSilence
import app.podstash.core.playback.NowPlaying
import app.podstash.core.playback.PlayResult
import app.podstash.core.playback.PlaybackEngine
import app.podstash.core.playback.PlaybackEvent
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** App-wide state: settings, what's playing, Up Next size, toasts, and all player actions. */
@androidx.annotation.OptIn(UnstableApi::class)
@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        private val engine: PlaybackEngine,
        private val settingsRepo: SettingsRepository,
        private val podcasts: PodcastRepository,
        private val episodes: EpisodeRepository,
        queue: QueueRepository,
        stats: StatsRepository,
        audiobookImport: app.podstash.ui.discover.AudiobookImportRunner,
    ) : ViewModel() {
        val settings: StateFlow<GlobalSettings> = settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, GlobalSettings())
        val nowPlaying: StateFlow<NowPlaying> = engine.state
        val queueCount: StateFlow<Int> = queue.observeIds().map { it.size }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
        val savedBySilenceMs: StateFlow<Long> = stats.observeSavedBySilenceMs().stateIn(viewModelScope, SharingStarted.Eagerly, 0)

        private val _toasts = Channel<String>(Channel.BUFFERED)
        val toasts = _toasts.receiveAsFlow()

        /** Episode waiting for "stream on mobile data?" confirmation. */
        private val _meteredPrompt = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
        val meteredPrompt: StateFlow<String?> = _meteredPrompt

        /** Fires when the full player should open because playback started (Settings → General). */
        private val _openPlayer = Channel<Unit>(Channel.CONFLATED)
        val openPlayer = _openPlayer.receiveAsFlow()

        init {
            viewModelScope.launch { audiobookImport.results.collect { toast(it) } }
            viewModelScope.launch {
                engine.events.collect { e ->
                    when (e) {
                        is PlaybackEvent.Finished -> {
                            toast(
                                when {
                                    e.nextChapter -> "Chapter finished · next chapter"
                                    e.next == null -> "Finished · marked played"
                                    e.autoplay -> "Finished · autoplay from same podcast"
                                    else -> "Finished · playing next"
                                },
                            )
                        }

                        is PlaybackEvent.IntroSkipped -> {
                            toast("Intro skipped (${e.seconds} s)")
                        }

                        is PlaybackEvent.Message -> {
                            toast(e.text)
                        }
                    }
                }
            }
        }

        fun toast(message: String) {
            _toasts.trySend(message)
        }

        fun play(
            episodeId: String,
            confirmMetered: Boolean = false,
        ) = viewModelScope.launch {
            // the row's button shows pause while its episode plays
            if (nowPlaying.value.episodeId == episodeId && nowPlaying.value.playing) {
                engine.pause()
                return@launch
            }
            when (val r = engine.play(episodeId, confirmMetered)) {
                PlayResult.Started -> if (settings.value.autoOpenPlayer) _openPlayer.trySend(Unit)
                PlayResult.NeedsMeteredConfirmation -> _meteredPrompt.value = episodeId
                PlayResult.DownloadQueued -> toast("Not downloaded yet · downloading")
                is PlayResult.Failed -> toast(r.reason)
            }
        }

        fun confirmMetered(stream: Boolean) {
            val id = _meteredPrompt.value ?: return
            _meteredPrompt.value = null
            if (stream) play(id, confirmMetered = true)
        }

        fun togglePlay() = engine.togglePlayPause()

        fun skipBack() = engine.skipBack()

        fun skipForward() = engine.skipForward()

        fun seekTo(ms: Long) = engine.seekTo(ms)

        fun markCurrentPlayed() = engine.markCurrentPlayed()

        fun removeCurrentDownload() =
            viewModelScope.launch {
                nowPlaying.value.episodeId?.let { episodes.removeDownload(listOf(it)) }
                toast("Download removed · keeps playing by streaming")
            }

        fun setSleepMinutes(m: Int) {
            engine.setSleepTimer(m)
            toast("Sleep timer: $m minutes")
        }

        fun setSleepEndOfEpisode() {
            engine.setSleepEndOfEpisode()
            toast(if (nowPlaying.value.isAudiobook) "Sleep timer: end of chapter" else "Sleep timer: end of episode")
        }

        fun sleepOff() {
            engine.sleepOff()
            toast("Sleep timer off")
        }

        // ---- playback effects sheet: "All podcasts" edits the defaults, "This podcast" the podcast's overrides

        fun setEffectsScope(thisPodcast: Boolean) =
            viewModelScope.launch {
                val podcast = nowPlaying.value.podcast ?: return@launch
                val id = podcast.id
                val defaults = settings.value.defaultsFor(podcast)
                podcasts.update(id) { it.copy(overrides = SettingsPrecedence.withEffectsScope(it.overrides, defaults, thisPodcast)) }
            }

        private fun editEffects(
            onDefaults: (app.podstash.core.model.PlaybackDefaults) -> app.podstash.core.model.PlaybackDefaults,
            onPodcast: (app.podstash.core.model.PlaybackOverrides) -> app.podstash.core.model.PlaybackOverrides,
        ) = viewModelScope.launch {
            val podcast = nowPlaying.value.podcast
            if (podcast != null && podcast.overrides.hasCustomEffects) {
                podcasts.update(podcast.id) { it.copy(overrides = onPodcast(it.overrides)) }
            } else {
                // audiobooks edit Settings → Audiobooks, podcasts the podcast defaults
                settingsRepo.update { it.withDefaultsFor(podcast, onDefaults) }
            }
        }

        fun changeSpeed(delta: Float) {
            val e = nowPlaying.value.effective
            val next = SettingsPrecedence.clampSpeed(e.speed + delta)
            editEffects({ it.copy(speed = next) }, { it.copy(speed = next) })
        }

        fun setTrim(level: TrimSilence) = editEffects({ it.copy(trimSilence = level) }, { it.copy(trimSilence = level) })

        fun setBoost(on: Boolean) = editEffects({ it.copy(volumeBoost = on) }, { it.copy(volumeBoost = on) })

        fun updateSettings(transform: (GlobalSettings) -> GlobalSettings) = viewModelScope.launch { settingsRepo.update(transform) }
    }
