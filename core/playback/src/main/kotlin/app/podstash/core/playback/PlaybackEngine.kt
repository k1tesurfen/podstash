package app.podstash.core.playback

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.ConnectivityManager
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.data.repository.StatsRepository
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.model.EpisodeItem
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.Lifecycle
import app.podstash.core.model.PlaybackRules
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.model.SleepTimer
import app.podstash.core.model.TrimSilence
import app.podstash.core.playback.audio.PodstashAudioChain
import app.podstash.core.playback.audio.PodstashRenderersFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The player and every playback rule (ARCHITECTURE.md §4.3–§4.5, §4.9).
 *
 * ExoPlayer only ever holds the current episode; Up Next lives in the database. When an episode finishes it is
 * marked played (file deleted, out of the queue) and the next queue item is loaded. The [player] exposed to the
 * MediaSession is a wrapper that turns previous/next into skip back/forward and routes seeks through the finish rule.
 * All methods must be called on the main thread.
 */
@UnstableApi
@Singleton
class PlaybackEngine
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val episodes: EpisodeRepository,
        private val podcasts: PodcastRepository,
        private val queue: QueueRepository,
        private val stats: StatsRepository,
        private val settingsRepo: SettingsRepository,
        private val http: OkHttpClient,
        private val clock: Clock,
    ) {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val chain = PodstashAudioChain()
        private var exo: ExoPlayer? = null
        private var facade: Player? = null
        private var settings = GlobalSettings()
        private var tracker = PlaybackTracker(settings.finishThresholdSec * 1000L)
        private var tickJob: Job? = null
        private var podcastJob: Job? = null
        private var graceJob: Job? = null
        private var pausedAtMs: Long? = null
        private var pendingIntroSkipMs = 0L
        private var lastSaveMs = 0L
        private var sessionOpenedMs = 0L
        private var finishing = false
        private var loadingEpisodeId: String? = null
        private var loudness: LoudnessEnhancer? = null
        private val shake = ShakeDetector(context) { scope.launch { onShake() } }

        private val _state = MutableStateFlow(NowPlaying())
        val state: StateFlow<NowPlaying> = _state.asStateFlow()

        private val _events = MutableSharedFlow<PlaybackEvent>(extraBufferCapacity = 8)
        val events: SharedFlow<PlaybackEvent> = _events.asSharedFlow()

        /** Skip back / forward seconds of the current episode, for the lock-screen buttons. */
        val skipSeconds: Flow<Pair<Int, Int>> = state.map { it.effective.skipBackSec to it.effective.skipForwardSec }.distinctUntilChanged()

        init {
            scope.launch {
                settingsRepo.settings.collect {
                    val thresholdChanged = it.finishThresholdSec != settings.finishThresholdSec
                    settings = it
                    if (thresholdChanged && tracker.currentEpisodeId == null) tracker = PlaybackTracker(it.finishThresholdSec * 1000L)
                    recomputeEffective()
                    updateShake()
                }
            }
        }

        /** The player for the MediaSession (created on first use). */
        val player: Player
            get() {
                ensurePlayer()
                return facade!!
            }

        private fun ensurePlayer(): ExoPlayer {
            exo?.let { return it }
            val dataSource = DefaultDataSource.Factory(context, OkHttpDataSource.Factory(http))
            val p =
                ExoPlayer.Builder(context, PodstashRenderersFactory(context, chain))
                    .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
                    .setAudioAttributes(
                        AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(),
                        true,
                    )
                    .setHandleAudioBecomingNoisy(true)
                    .setWakeMode(C.WAKE_MODE_NETWORK)
                    .build()
            p.addListener(listener)
            exo = p
            facade = SessionPlayer(p)
            attachLoudness(p.audioSessionId)
            return p
        }

        // ------------------------------------------------------------------ commands

        suspend fun play(
            episodeId: String,
            confirmMetered: Boolean = false,
        ): PlayResult {
            if (episodeId == state.value.episodeId) {
                resume()
                return PlayResult.Started
            }
            val item = episodes.observeItem(episodeId).first() ?: return PlayResult.Failed("Episode not found")
            val local = localFile(item)
            if (local == null) {
                if (!settings.streamIfNotDownloaded) {
                    episodes.requestDownload(listOf(episodeId))
                    return PlayResult.DownloadQueued
                }
                if (settings.warnStreamingOnMobile && isMetered() && !confirmMetered) return PlayResult.NeedsMeteredConfirmation
            }
            // an interrupted episode goes back to the top of Up Next; an interrupted book waits at its position
            state.value.item?.episode?.let { current ->
                saveProgress()
                closeSession()
                if (PlaybackRules.requeueWhenInterrupted(current)) queue.addToTop(listOf(current.id))
            }
            queue.remove(listOf(episodeId))
            load(item, local, playWhenReady = true)
            return PlayResult.Started
        }

        fun togglePlayPause() {
            if (exo?.isPlaying == true) pause() else resume()
        }

        fun resume() {
            val p = exo
            if (p == null || p.mediaItemCount == 0) {
                scope.launch { if (restore()) resume() }
                return
            }
            sleepTimer = SleepTimer.onResume(sleepTimer, clock.millis(), settings.sleepAutoRestart)
            if (p.playbackState == Player.STATE_IDLE) p.prepare()
            p.play()
        }

        fun pause() {
            exo?.pause()
        }

        fun skipBack() = seekBy(-state.value.effective.skipBackSec * 1000L)

        fun skipForward() = seekBy(state.value.effective.skipForwardSec * 1000L)

        private fun seekBy(deltaMs: Long) {
            val p = exo ?: return
            seekTo(p.currentPosition + deltaMs)
        }

        /** A seek by the user (scrubber, lock screen, skip buttons). Seeking into the last seconds finishes the episode. */
        fun seekTo(positionMs: Long) {
            val p = exo ?: return
            val duration = currentDuration()
            val target = if (duration > 0) positionMs.coerceIn(0, duration) else positionMs.coerceAtLeast(0)
            val from = p.currentPosition
            // record first: seeking makes ExoPlayer report "not playing" synchronously while it buffers
            tracker.onManualSeek(from, target, clock.millis())
            p.seekTo(target)
            _state.update { it.copy(positionMs = target) }
            graceJob?.cancel()
            graceJob =
                scope.launch {
                    delay(1_600)
                    tick()
                }
        }

        /** Player menu "Mark as played" (and multi-select on the playing episode). */
        fun markCurrentPlayed() {
            scope.launch { finishCurrent() }
        }

        /** Unfollow or "delete all downloads" may remove what's playing. */
        fun stopIfPlaying(episodeIds: Collection<String>) {
            if (state.value.episodeId in episodeIds) stop()
        }

        fun stop() {
            closeSession()
            exo?.stop()
            exo?.clearMediaItems()
            tracker = PlaybackTracker(settings.finishThresholdSec * 1000L)
            _state.value = NowPlaying(sleepTimer = sleepTimer)
            scope.launch { settingsRepo.setLastEpisodeId(null) }
        }

        // ------------------------------------------------------------------ sleep timer

        private var sleepTimer: SleepTimer = SleepTimer.Off
            set(value) {
                field = value
                _state.update { it.copy(sleepTimer = value) }
                if (value !is SleepTimer.Running) exo?.volume = 1f
                updateShake()
            }

        fun setSleepTimer(minutes: Int) {
            sleepTimer = SleepTimer.start(minutes, clock.millis())
        }

        fun setSleepEndOfEpisode() {
            sleepTimer = SleepTimer.EndOfEpisode
        }

        fun sleepOff() {
            sleepTimer = SleepTimer.Off
        }

        private fun onShake() {
            if (!settings.sleepShakeToRestart) return
            val before = sleepTimer
            sleepTimer = SleepTimer.onShake(before, clock.millis())
            if (before is SleepTimer.Expired && sleepTimer is SleepTimer.Running) resume()
        }

        private fun updateShake() {
            val t = sleepTimer
            val active =
                settings.sleepShakeToRestart &&
                    (
                        t is SleepTimer.Running ||
                            (t is SleepTimer.Expired && clock.millis() - t.stoppedAtMs <= SleepTimer.AUTO_RESTART_WINDOW_MS)
                    )
            shake.setActive(active)
        }

        // ------------------------------------------------------------------ loading

        /** Loads the last episode, paused at its saved position. Returns true if something was loaded. */
        suspend fun restore(): Boolean {
            if ((exo?.mediaItemCount ?: 0) > 0) return true
            val id = settingsRepo.lastEpisodeId() ?: queue.ids().firstOrNull() ?: return false
            val item = episodes.observeItem(id).first() ?: return false
            if (item.episode.isPlayed) return false
            if (id == queue.ids().firstOrNull()) queue.remove(listOf(id))
            load(item, localFile(item), playWhenReady = false)
            return true
        }

        private suspend fun load(
            item: EpisodeItem,
            local: File?,
            playWhenReady: Boolean,
        ) {
            val p = ensurePlayer()
            val ep = item.episode
            val podcast = podcasts.get(ep.podcastId)
            val effective = SettingsPrecedence.resolve(settings.defaultsFor(podcast), podcast)
            val start = Lifecycle.startPositionMs(ep, effective.introSkipMs)
            pendingIntroSkipMs = if (ep.positionMs == 0L && start > 0) start else 0
            val metadata =
                MediaMetadata.Builder()
                    .setTitle(ep.title)
                    .setArtist(item.podcastTitle)
                    .setAlbumTitle(item.podcastTitle)
                    .setArtworkUri(item.artworkUrl?.toUri())
                    .setDurationMs(ep.durationMs.takeIf { it > 0 })
                    .build()
            val uri = local?.toUri() ?: ep.audioUrl.toUri()
            loadingEpisodeId = ep.id
            p.setMediaItem(MediaItem.Builder().setMediaId(ep.id).setUri(uri).setMediaMetadata(metadata).build(), start)
            tracker = PlaybackTracker(settings.finishThresholdSec * 1000L)
            tracker.startEpisode(
                PlaybackTracker.Meta(
                    ep.id,
                    ep.podcastId,
                    item.podcastTitle,
                    ep.title,
                    ep.durationMs,
                    effective.outroSkipMs,
                    episodes.skipSegments(ep.id),
                    audiobook = ep.isChapter,
                ),
                start,
                chain.trim.skippedMs,
            )
            pausedAtMs = null
            _state.value =
                NowPlaying(
                    item = item,
                    podcast = podcast,
                    positionMs = start,
                    durationMs = ep.durationMs,
                    effective = effective,
                    sleepTimer = sleepTimer,
                    streaming = local == null,
                )
            applyEffects()
            observePodcast(ep.podcastId)
            settingsRepo.setLastEpisodeId(ep.id)
            if (playWhenReady || local != null) p.prepare()
            p.playWhenReady = playWhenReady
        }

        private fun localFile(item: EpisodeItem): File? = item.episode.localPath?.let(::File)?.takeIf { it.exists() }

        private fun observePodcast(podcastId: String) {
            podcastJob?.cancel()
            podcastJob =
                scope.launch {
                    podcasts.observe(podcastId).collect { p ->
                        _state.update { it.copy(podcast = p) }
                        recomputeEffective()
                    }
                }
        }

        private fun recomputeEffective() {
            val s = _state.value
            if (s.item == null) {
                _state.update { it.copy(effective = SettingsPrecedence.resolve(settings.playback, null)) }
                return
            }
            val effective = SettingsPrecedence.resolve(settings.defaultsFor(s.podcast), s.podcast)
            if (effective != s.effective) {
                _state.update { it.copy(effective = effective) }
                applyEffects()
            }
        }

        /** Speed, trim silence and volume boost of the current episode (podcast override ?: global default). */
        private fun applyEffects() {
            val p = exo ?: return
            val e = _state.value.effective
            p.playbackParameters = PlaybackParameters(e.speed)
            val trim = e.trimSilence
            if (trim == TrimSilence.OFF) {
                p.skipSilenceEnabled = false
            } else {
                if (chain.trim.level != trim) {
                    chain.trim.level = trim
                    // the preset is picked when the audio pipeline reconfigures: toggle to force that
                    if (p.skipSilenceEnabled) p.skipSilenceEnabled = false
                }
                p.skipSilenceEnabled = true
            }
            loudness?.enabled = e.volumeBoost
            tracker.updateOutro(e.outroSkipMs)
        }

        private fun attachLoudness(sessionId: Int) {
            loudness?.release()
            loudness =
                if (sessionId == C.AUDIO_SESSION_ID_UNSET) {
                    null
                } else {
                    runCatching {
                        LoudnessEnhancer(sessionId).apply {
                            setTargetGain(BOOST_GAIN_MB)
                            enabled = _state.value.effective.volumeBoost
                        }
                    }.getOrNull()
                }
        }

        // ------------------------------------------------------------------ progress, finishing

        private fun currentDuration(): Long = exo?.duration?.takeIf { it != C.TIME_UNSET && it > 0 } ?: _state.value.durationMs

        private fun tick() {
            val p = exo ?: return
            val id = _state.value.episodeId ?: return
            val position = p.currentPosition
            val duration = currentDuration()
            if (duration != _state.value.durationMs && duration > 0) {
                tracker.updateDuration(duration)
                scope.launch { episodes.saveDuration(id, duration) }
            }
            val now = clock.millis()
            val r = tracker.onTick(position, p.isPlaying, p.playbackParameters.speed, chain.trim.skippedMs, now)
            r.autoSeekTo?.let { p.seekTo(it) }
            _state.update {
                it.copy(
                    positionMs = r.autoSeekTo ?: position,
                    durationMs = duration,
                    buffering =
                        p.playbackState == Player.STATE_BUFFERING,
                )
            }
            if (r.finish) {
                scope.launch { finishCurrent() }
                return
            }
            sleepTick(p, now)
            if (now - lastSaveMs > SAVE_EVERY_MS) saveProgress()
            if (p.isPlaying && now - sessionOpenedMs > SESSION_FLUSH_MS) {
                closeSession()
                openSession()
            }
        }

        private fun sleepTick(
            p: ExoPlayer,
            now: Long,
        ) {
            val t = sleepTimer
            if (t !is SleepTimer.Running) return
            val expired = SleepTimer.tick(t, now)
            if (expired != null) {
                p.pause()
                sleepTimer = expired
            } else {
                val left = t.endsAtMs - now
                p.volume = if (left < FADE_MS) (left.toFloat() / FADE_MS).coerceIn(0.05f, 1f) else 1f
            }
        }

        private suspend fun finishCurrent() {
            if (finishing) return
            val current = _state.value.item ?: return
            finishing = true
            try {
                closeSession()
                val now = clock.millis()
                val expired = SleepTimer.onEpisodeFinished(sleepTimer, now)
                if (expired != null) sleepTimer = expired
                val ep = current.episode
                val siblings = if (ep.isChapter || settings.autoplay) episodes.forPodcast(ep.podcastId) else emptyList()
                val decision =
                    PlaybackRules.afterFinish(
                        finished = ep,
                        bookChapters = if (ep.isChapter) siblings else emptyList(),
                        queueHead = queue.ids().firstOrNull(),
                        autoplay = settings.autoplay,
                        podcastEpisodes = siblings,
                    )
                if (decision is PlaybackRules.Next.Queue) queue.remove(listOf(decision.episodeId))
                episodes.markPlayed(listOf(ep.id))
                val next = decision.episodeId?.let { episodes.observeItem(it).first() }
                _events.tryEmit(
                    PlaybackEvent.Finished(
                        ep.title,
                        next?.episode?.title,
                        autoplay = decision is PlaybackRules.Next.Autoplay,
                        nextChapter = decision is PlaybackRules.Next.Chapter,
                    ),
                )
                if (next == null) {
                    stop()
                } else {
                    val local = localFile(next)
                    val canStream = settings.streamIfNotDownloaded && !(settings.warnStreamingOnMobile && isMetered())
                    if (local == null && !canStream) episodes.requestDownload(listOf(next.episode.id))
                    load(next, local, playWhenReady = expired == null && (local != null || canStream))
                }
            } finally {
                finishing = false
            }
        }

        private fun saveProgress() {
            val id = _state.value.episodeId ?: return
            val p = exo ?: return
            lastSaveMs = clock.millis()
            val pos = p.currentPosition
            scope.launch { episodes.savePosition(id, pos) }
        }

        private fun openSession() {
            sessionOpenedMs = clock.millis()
            tracker.onPlay(clock.instant())
        }

        private fun closeSession() {
            tracker.closeSession(clock.instant())?.let { scope.launch { stats.record(it) } }
        }

        private fun startTicker() {
            tickJob?.cancel()
            tickJob =
                scope.launch {
                    while (isActive) {
                        tick()
                        delay(TICK_MS)
                    }
                }
        }

        private val listener =
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    val p = exo ?: return
                    _state.update { it.copy(playing = isPlaying) }
                    if (isPlaying) {
                        // rewind on resume (also after audio-focus pauses, e.g. a phone call)
                        val pausedAt = pausedAtMs
                        if (pausedAt != null && settings.rewindOnResume) {
                            val back = PlaybackRules.rewindOnResumeMs(clock.millis() - pausedAt)
                            if (back > 0) {
                                val to = (p.currentPosition - back).coerceAtLeast(0)
                                p.seekTo(to)
                                tracker.onInternalSeek(to)
                            }
                        }
                        pausedAtMs = null
                        openSession()
                        if (pendingIntroSkipMs > 0) {
                            tracker.onAutoSkip(0, pendingIntroSkipMs)
                            _events.tryEmit(PlaybackEvent.IntroSkipped((pendingIntroSkipMs / 1000).toInt()))
                            pendingIntroSkipMs = 0
                        }
                        _state.value.episodeId?.let { scope.launch { episodes.startPlayback(it) } }
                        startTicker()
                    } else if (p.playWhenReady && p.playbackState == Player.STATE_BUFFERING) {
                        // buffering (e.g. right after a seek) is not a pause: keep the session and the ticker
                        Unit
                    } else {
                        tickJob?.cancel()
                        tick()
                        if (pausedAtMs == null) pausedAtMs = clock.millis()
                        closeSession()
                        saveProgress()
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    _state.update { it.copy(buffering = playbackState == Player.STATE_BUFFERING) }
                    if (playbackState == Player.STATE_READY) {
                        val d = currentDuration()
                        if (d > 0) tracker.updateDuration(d)
                    }
                    if (playbackState == Player.STATE_ENDED && tracker.onEnded()) scope.launch { finishCurrent() }
                }

                override fun onPlayerError(error: PlaybackException) {
                    _state.update { it.copy(error = error.errorCodeName, playing = false) }
                    _events.tryEmit(PlaybackEvent.Message(if (_state.value.streaming) "Couldn't stream this episode" else "Playback error"))
                }

                override fun onAudioSessionIdChanged(audioSessionId: Int) = attachLoudness(audioSessionId)

                override fun onMediaItemTransition(
                    mediaItem: MediaItem?,
                    reason: Int,
                ) {
                    // an item set from outside (e.g. system playback resumption) that we didn't load ourselves
                    val id = mediaItem?.mediaId ?: return
                    if (id != _state.value.episodeId && id != loadingEpisodeId) {
                        scope.launch {
                            val item = episodes.observeItem(id).first() ?: return@launch
                            load(item, localFile(item), playWhenReady = exo?.playWhenReady == true)
                        }
                    }
                }
            }

        private fun isMetered(): Boolean = context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

        /** MediaItem the system can offer for "resume playback" after a reboot (Android 13+ media resumption). */
        suspend fun resumptionItem(): Pair<MediaItem, Long>? {
            val id = settingsRepo.lastEpisodeId() ?: return null
            val item = episodes.observeItem(id).first() ?: return null
            val metadata =
                MediaMetadata.Builder().setTitle(
                    item.episode.title,
                ).setArtist(item.podcastTitle).setArtworkUri(item.artworkUrl?.toUri()).build()
            val uri = localFile(item)?.toUri() ?: item.episode.audioUrl.toUri()
            return MediaItem.Builder().setMediaId(id).setUri(uri).setMediaMetadata(metadata).build() to item.episode.positionMs
        }

        fun release() {
            closeSession()
            saveProgress()
            tickJob?.cancel()
            shake.setActive(false)
            loudness?.release()
            loudness = null
            exo?.removeListener(listener)
            exo?.release()
            exo = null
            facade = null
        }

        /**
         * What the MediaSession (lock screen, notification, headphones, Bluetooth) sees: no previous/next,
         * previous/next requests become skip back/forward, every seek goes through [seekTo].
         */
        private inner class SessionPlayer(
            player: ExoPlayer,
        ) : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands =
                super.getAvailableCommands().buildUpon().removeAll(
                    *BLOCKED_COMMANDS,
                ).build()

            override fun isCommandAvailable(command: Int): Boolean = command !in BLOCKED_COMMANDS && super.isCommandAvailable(command)

            override fun play() = resume()

            override fun pause() = this@PlaybackEngine.pause()

            override fun setPlayWhenReady(playWhenReady: Boolean) = if (playWhenReady) resume() else this@PlaybackEngine.pause()

            override fun stop() = this@PlaybackEngine.pause()

            override fun seekTo(positionMs: Long) = this@PlaybackEngine.seekTo(positionMs)

            override fun seekTo(
                mediaItemIndex: Int,
                positionMs: Long,
            ) = this@PlaybackEngine.seekTo(positionMs)

            override fun seekBack() = skipBack()

            override fun seekForward() = skipForward()

            override fun seekToPrevious() = skipBack()

            override fun seekToPreviousMediaItem() = skipBack()

            override fun seekToNext() = skipForward()

            override fun seekToNextMediaItem() = skipForward()

            override fun getSeekBackIncrement(): Long = _state.value.effective.skipBackSec * 1000L

            override fun getSeekForwardIncrement(): Long = _state.value.effective.skipForwardSec * 1000L
        }

        companion object {
            private const val TICK_MS = 500L
            private const val SAVE_EVERY_MS = 5_000L
            private const val SESSION_FLUSH_MS = 10 * 60_000L
            private const val FADE_MS = 5_000L

            /** +8 dB: voices clearly louder without obvious pumping (to be tuned by ear on the phone). */
            private const val BOOST_GAIN_MB = 800

            val BLOCKED_COMMANDS =
                intArrayOf(
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_BACK,
                    Player.COMMAND_SEEK_FORWARD,
                    Player.COMMAND_SET_SPEED_AND_PITCH,
                    Player.COMMAND_SET_SHUFFLE_MODE,
                    Player.COMMAND_SET_REPEAT_MODE,
                )
        }
    }
