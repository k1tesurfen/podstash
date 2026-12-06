package app.podstash.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import app.podstash.core.data.sync.FeedSync
import app.podstash.core.data.work.WorkScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Debug-only adb hooks for testing background work on a device before the UI exists:
 * `subscribe --es url <feed>`, `refresh`, `download`.
 */
@AndroidEntryPoint
class DebugCommandReceiver : BroadcastReceiver() {
    @Inject lateinit var sync: FeedSync

    @Inject lateinit var work: WorkScheduler

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    "subscribe" -> Log.i(TAG, "subscribe: ${sync.subscribe(intent.getStringExtra("url").orEmpty())}")
                    "refresh" -> work.refreshNow().also { Log.i(TAG, "refresh enqueued") }
                    "download" -> work.schedule().also { Log.i(TAG, "downloads enqueued") }
                    else -> Log.w(TAG, "unknown command ${intent.action}")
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
