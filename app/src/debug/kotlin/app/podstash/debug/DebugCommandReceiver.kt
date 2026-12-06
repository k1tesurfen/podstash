package app.podstash.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.sync.FeedSync
import app.podstash.core.data.work.WorkScheduler
import app.podstash.core.playback.PlaybackConnection
import app.podstash.core.playback.PlaybackEngine
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Debug-only adb hooks for testing background work on a device before the UI exists:
 * `subscribe --es url <feed>`, `refresh`, `download`.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@AndroidEntryPoint
class DebugCommandReceiver : BroadcastReceiver() {
    @Inject lateinit var sync: FeedSync

    @Inject lateinit var work: WorkScheduler

    @Inject lateinit var engine: PlaybackEngine

    @Inject lateinit var connection: PlaybackConnection

    @Inject lateinit var episodes: EpisodeRepository

    @Inject lateinit var podcasts: PodcastRepository

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    "subscribe" -> {
                        Log.i(TAG, "subscribe: ${sync.subscribe(intent.getStringExtra("url").orEmpty())}")
                    }

                    "refresh" -> {
                        work.refreshNow().also { Log.i(TAG, "refresh enqueued") }
                    }

                    "download" -> {
                        work.schedule().also { Log.i(TAG, "downloads enqueued") }
                    }

                    "play" -> {
                        withContext(Dispatchers.Main) {
                            connection.connect()
                            val id =
                                intent.getStringExtra("id")
                                    ?: podcasts.all().firstOrNull()?.let { p -> episodes.forPodcast(p.id).firstOrNull()?.id }
                            Log.i(TAG, "play $id: ${id?.let { engine.play(it, confirmMetered = true) }}")
                        }
                    }

                    "applycutoffs" -> {
                        podcasts.all().forEach { p ->
                            val cutoff = p.playedThroughCutoff ?: return@forEach
                            val ids =
                                cutoff.episodesToMarkPlayed(
                                    episodes.forPodcast(p.id).filter {
                                        !it.isPlayed
                                    },
                                    java.time.ZoneId.systemDefault(),
                                )
                            episodes.markPlayed(ids)
                            Log.i(TAG, "cutoff ${p.title}: ${ids.size} marked played")
                        }
                    }

                    "pause" -> {
                        withContext(Dispatchers.Main) { engine.pause() }
                    }

                    "resume" -> {
                        withContext(Dispatchers.Main) { engine.resume() }
                    }

                    "seek" -> {
                        withContext(Dispatchers.Main) { engine.seekTo(intent.getLongExtra("ms", 0)) }
                    }

                    "state" -> {
                        Log.i(TAG, "state: ${engine.state.value.copy(item = null)} episode=${engine.state.value.item?.episode?.title}")
                    }

                    else -> {
                        Log.w(TAG, "unknown command ${intent.action}")
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    private companion object {
        const val TAG = "podstash-debug"
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}
