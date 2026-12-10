package app.podstash

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import app.podstash.core.data.work.WorkScheduler
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageResult
import coil3.request.SuccessResult
import coil3.request.crossfade
import coil3.request.transitionFactory
import coil3.transition.CrossfadeTransition
import coil3.transition.Transition
import coil3.transition.TransitionTarget
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class PodstashApplication :
    Application(),
    Configuration.Provider,
    SingletonImageLoader.Factory {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var workScheduler: WorkScheduler

    @Inject lateinit var okHttp: OkHttpClient

    /** App-wide scope for fire-and-forget work that must outlive a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    /** Cover art: Coil with the app's OkHttp client and a disk cache (ARCHITECTURE.md §3). */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { okHttp })) }
            .transitionFactory(NetworkOnlyCrossfade)
            .build()

    override fun onCreate() {
        super.onCreate()
        appScope.launch { workScheduler.schedulePeriodicRefresh() }
    }
}

/**
 * Fade covers in only when they come from the network. From the disk cache (app start, returning from another app)
 * they appear at once: a 200 ms fade there just looks like flicker (architect 2026-12-10).
 */
private object NetworkOnlyCrossfade : Transition.Factory {
    private val fade = CrossfadeTransition.Factory()

    override fun create(
        target: TransitionTarget,
        result: ImageResult,
    ): Transition =
        if (result is SuccessResult && result.dataSource == DataSource.NETWORK) {
            fade.create(target, result)
        } else {
            Transition.Factory.NONE.create(target, result)
        }
}
