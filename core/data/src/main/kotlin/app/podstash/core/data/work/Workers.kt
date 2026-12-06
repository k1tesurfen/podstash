package app.podstash.core.data.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.podstash.core.data.R
import app.podstash.core.data.settings.SettingsRepository
import app.podstash.core.data.sync.DownloadOutcome
import app.podstash.core.data.sync.DownloadScheduler
import app.podstash.core.data.sync.EpisodeDownloader
import app.podstash.core.data.sync.FeedSync
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Periodic feed refresh (ARCHITECTURE.md §4.7): every refresh interval while a network is available. */
@HiltWorker
class RefreshWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val sync: FeedSync,
        private val downloader: EpisodeDownloader,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val results = sync.refreshAll()
            downloader.cleanupOrphans()
            // a few failing feeds are normal (servers down); only retry when everything failed (likely offline)
            return if (results.isNotEmpty() && results.all { it.error != null }) Result.retry() else Result.success()
        }
    }

/**
 * Downloads every queued episode, one after another. Tries to run as a foreground worker with a quiet progress
 * notification; if Android refuses that from the background it simply runs as normal work and resumes
 * partial files on the next run.
 */
@HiltWorker
class DownloadWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted params: WorkerParameters,
        private val downloader: EpisodeDownloader,
        private val settings: SettingsRepository,
    ) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val needStorage = if (settings.current().autoDownloadOnlyEnoughStorage) MIN_FREE_BYTES else null
            var retry = false
            var id = downloader.next()
            while (!isStopped && id != null && !retry) {
                runCatching { setForeground(foregroundInfo("Downloading", 0, 0)) }
                val outcome = downloader.download(id, needStorage) { title, done, total -> report(title, done, total) }
                retry = outcome is DownloadOutcome.Retry
                id = downloader.next()
            }
            return if (retry) Result.retry() else Result.success()
        }

        private fun report(
            title: String,
            done: Long,
            total: Long,
        ) {
            runCatching {
                val pct = if (total > 0) (done * 100 / total).toInt() else 0
                applicationContext.getSystemService(NotificationManager::class.java).notify(
                    NOTIFICATION_ID,
                    notification(
                        title,
                        pct,
                        total > 0,
                    ),
                )
            }
        }

        private fun foregroundInfo(
            title: String,
            pct: Int,
            total: Long,
        ) = ForegroundInfo(NOTIFICATION_ID, notification(title, pct, total > 0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

        private fun notification(
            title: String,
            pct: Int,
            determinate: Boolean,
        ) = NotificationCompat.Builder(applicationContext, ensureChannel(applicationContext))
            .setSmallIcon(R.drawable.ic_notification_download)
            .setContentTitle(title)
            .setProgress(100, pct, !determinate)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        companion object {
            private const val NOTIFICATION_ID = 4201
            const val CHANNEL_ID = "downloads"
            private const val MIN_FREE_BYTES = 500L * 1024 * 1024

            fun ensureChannel(context: Context): String {
                val nm = context.getSystemService(NotificationManager::class.java)
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(CHANNEL_ID, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                            setShowBadge(false)
                        },
                    )
                }
                return CHANNEL_ID
            }
        }
    }

/** Schedules the background work. Called at app start and whenever the relevant settings change. */
@Singleton
class WorkScheduler
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val settings: SettingsRepository,
    ) : DownloadScheduler {
        private val wm get() = WorkManager.getInstance(context)

        suspend fun schedulePeriodicRefresh() {
            val minutes = settings.current().refreshIntervalMinutes.coerceAtLeast(15).toLong()
            val request =
                PeriodicWorkRequestBuilder<RefreshWorker>(minutes, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            wm.enqueueUniquePeriodicWork(REFRESH_PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        /** Pull-to-refresh and "refresh now". */
        fun refreshNow() {
            val request =
                OneTimeWorkRequestBuilder<RefreshWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            wm.enqueueUniqueWork(REFRESH_NOW, ExistingWorkPolicy.KEEP, request)
        }

        override suspend fun schedule() {
            val s = settings.current()
            val constraints =
                Constraints.Builder()
                    .setRequiredNetworkType(if (s.autoDownloadOnlyUnmetered) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .setRequiresStorageNotLow(s.autoDownloadOnlyEnoughStorage)
                    .build()
            val request = OneTimeWorkRequestBuilder<DownloadWorker>().setConstraints(constraints).build()
            wm.enqueueUniqueWork(DOWNLOADS, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }

        companion object {
            const val REFRESH_PERIODIC = "refresh-periodic"
            const val REFRESH_NOW = "refresh-now"
            const val DOWNLOADS = "downloads"
        }
    }
