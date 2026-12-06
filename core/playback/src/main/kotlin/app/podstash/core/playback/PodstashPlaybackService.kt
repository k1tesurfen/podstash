package app.podstash.core.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.repository.QueueRepository
import app.podstash.core.model.EpisodeItem
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Hosts the MediaSession (ARCHITECTURE.md §4.5): lock screen, notification shade, headphones, Bluetooth.
 * A [MediaLibraryService] rather than a plain session service so Android Auto browsing can be added later (§8);
 * the browse tree already exposes Up Next and the podcasts.
 */
@UnstableApi
@AndroidEntryPoint
class PodstashPlaybackService : MediaLibraryService() {
    @Inject lateinit var engine: PlaybackEngine

    @Inject lateinit var queue: QueueRepository

    @Inject lateinit var podcasts: PodcastRepository

    @Inject lateinit var episodes: EpisodeRepository

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: MediaLibrarySession? = null

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this).build().apply {
                setSmallIcon(R.drawable.ic_notification_play)
            },
        )
        val launch =
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            }
        session =
            MediaLibrarySession.Builder(this, engine.player, Callback())
                .setId("podstash")
                .apply { launch?.let(::setSessionActivity) }
                .setMediaButtonPreferences(buttons(15, 45))
                .build()
        scope.launch { engine.skipSeconds.collect { (back, fwd) -> session?.setMediaButtonPreferences(buttons(back, fwd)) } }
        scope.launch { engine.restore() }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // swiping the app away while paused ends the service; while playing, keep playing
        if (session?.player?.isPlaying != true) pauseAllPlayersAndStopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        session?.release()
        session = null
        engine.release()
        super.onDestroy()
    }

    private inner class Callback : MediaLibrarySession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands =
                MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    .add(SessionCommand(CMD_SKIP_BACK, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SKIP_FORWARD, Bundle.EMPTY))
                    .build()
            val playerCommands =
                MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS.buildUpon()
                    .removeAll(*PlaybackEngine.BLOCKED_COMMANDS)
                    .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setAvailablePlayerCommands(playerCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                CMD_SKIP_BACK -> engine.skipBack()
                CMD_SKIP_FORWARD -> engine.skipForward()
                else -> return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        /** Headphone / Bluetooth previous and next mean skip back and forward: there is no episode skipping. */
        override fun onMediaButtonEvent(
            session: MediaSession,
            controllerInfo: MediaSession.ControllerInfo,
            intent: Intent,
        ): Boolean {
            @Suppress("DEPRECATION")
            val event = intent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            val action =
                when (event.keyCode) {
                    in FORWARD_KEYS -> engine::skipForward
                    in BACK_KEYS -> engine::skipBack
                    else -> return false
                }
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) action()
            return true
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            isForPlayback: Boolean,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            scope.future {
                val (item, position) = engine.resumptionItem() ?: throw UnsupportedOperationException("Nothing to resume")
                MediaSession.MediaItemsWithStartPosition(listOf(item), 0, position)
            }

        // ---- browse tree (prepared for Android Auto): root → Up Next, Podcasts → episodes

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> {
            // System UI asks for a "recent" root to offer resuming the last episode after a reboot
            val root = if (params?.isRecent == true) folder(RECENT, "Recent") else folder(ROOT, "podstash")
            return Futures.immediateFuture(LibraryResult.ofItem(root, params))
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            scope.future {
                val children: List<MediaItem> =
                    when {
                        parentId == ROOT -> {
                            listOf(folder(UP_NEXT, "Up Next"), folder(PODCASTS, "Podcasts"))
                        }

                        parentId == RECENT -> {
                            listOfNotNull(engine.resumptionItem()?.first)
                        }

                        parentId == UP_NEXT -> {
                            queue.observe().first().map(::playable)
                        }

                        parentId == PODCASTS -> {
                            podcasts.all().map { folder("$PODCAST_PREFIX${it.id}", it.title, it.artworkUrl) }
                        }

                        parentId.startsWith(PODCAST_PREFIX) -> {
                            val p = podcasts.get(parentId.removePrefix(PODCAST_PREFIX))
                            episodes.forPodcast(parentId.removePrefix(PODCAST_PREFIX)).filter { !it.isPlayed }
                                .map { playable(EpisodeItem(it, p?.title.orEmpty(), p?.artworkUrl, p?.artHue)) }
                        }

                        else -> {
                            emptyList()
                        }
                    }
                val from = (page * pageSize).coerceAtMost(children.size)
                LibraryResult.ofItemList(children.subList(from, (from + pageSize).coerceAtMost(children.size)), params)
            }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            scope.future {
                // a browser picked an episode: let the engine play it with all rules applied
                mediaItems.firstOrNull()?.mediaId?.let { engine.play(it) }
                mutableListOf()
            }
    }

    private fun folder(
        id: String,
        title: String,
        art: String? = null,
    ) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(title).setIsBrowsable(true).setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS).setArtworkUri(art?.toUri()).build(),
    ).build()

    private fun playable(item: EpisodeItem) =
        MediaItem.Builder().setMediaId(item.episode.id).setMediaMetadata(
            MediaMetadata.Builder().setTitle(item.episode.title).setArtist(item.podcastTitle).setIsBrowsable(false).setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE).setArtworkUri(item.artworkUrl?.toUri()).build(),
        ).build()

    /** Skip back / forward in the slots where previous / next would go. Play/pause is drawn by the OS. */
    private fun buttons(
        backSec: Int,
        fwdSec: Int,
    ): List<CommandButton> =
        listOf(
            CommandButton.Builder(backIcon(backSec))
                .setDisplayName("Skip back $backSec seconds")
                .setSessionCommand(SessionCommand(CMD_SKIP_BACK, Bundle.EMPTY))
                .setSlots(CommandButton.SLOT_BACK)
                .build(),
            CommandButton.Builder(forwardIcon(fwdSec))
                .setDisplayName("Skip forward $fwdSec seconds")
                .setSessionCommand(SessionCommand(CMD_SKIP_FORWARD, Bundle.EMPTY))
                .setSlots(CommandButton.SLOT_FORWARD)
                .build(),
        )

    private fun backIcon(s: Int) =
        when (s) {
            5 -> CommandButton.ICON_SKIP_BACK_5
            10 -> CommandButton.ICON_SKIP_BACK_10
            15 -> CommandButton.ICON_SKIP_BACK_15
            30 -> CommandButton.ICON_SKIP_BACK_30
            else -> CommandButton.ICON_SKIP_BACK
        }

    private fun forwardIcon(s: Int) =
        when (s) {
            5 -> CommandButton.ICON_SKIP_FORWARD_5
            10 -> CommandButton.ICON_SKIP_FORWARD_10
            15 -> CommandButton.ICON_SKIP_FORWARD_15
            30 -> CommandButton.ICON_SKIP_FORWARD_30
            else -> CommandButton.ICON_SKIP_FORWARD
        }

    private companion object {
        const val CMD_SKIP_BACK = "app.podstash.SKIP_BACK"
        const val CMD_SKIP_FORWARD = "app.podstash.SKIP_FORWARD"
        val FORWARD_KEYS = setOf(KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
        val BACK_KEYS = setOf(KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD, KeyEvent.KEYCODE_MEDIA_REWIND)
        const val ROOT = "root"
        const val RECENT = "recent"
        const val UP_NEXT = "upnext"
        const val PODCASTS = "podcasts"
        const val PODCAST_PREFIX = "podcast:"
    }
}
