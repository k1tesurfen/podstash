package app.podstash.core.playback

import android.content.ComponentName
import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps a MediaController bound to [PodstashPlaybackService] while the app is in use. Binding starts the service,
 * which owns the MediaSession and moves itself to the foreground as soon as audio plays. The UI itself talks to
 * [PlaybackEngine] directly (same process).
 */
@UnstableApi
@Singleton
class PlaybackConnection
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) {
        private var future: ListenableFuture<MediaController>? = null

        fun connect() {
            if (future != null) return
            val token = SessionToken(context, ComponentName(context, PodstashPlaybackService::class.java))
            future = MediaController.Builder(context, token).buildAsync()
        }

        fun disconnect() {
            future?.let { MediaController.releaseFuture(it) }
            future = null
        }
    }
