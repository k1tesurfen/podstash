package app.podstash

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.scale
import app.podstash.core.data.repository.PodcastRepository
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Computes each podcast's artwork hue (CSS `--art-hue`), which tints the player, mini player and podcast header.
 * Dominant hue of the saturated, mid-brightness pixels of a 48 px thumbnail.
 */
@Singleton
class ArtHueResolver
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
        private val podcasts: PodcastRepository,
    ) {
        suspend fun resolveMissing() {
            podcasts.observeLibrary().first().map { it.podcast }.filter { it.artHue == null && it.artworkUrl != null }.forEach { p ->
                val hue = runCatching { hueOf(p.artworkUrl!!) }.getOrNull() ?: return@forEach
                podcasts.update(p.id) { it.copy(artHue = hue) }
            }
        }

        private suspend fun hueOf(url: String): Float? {
            val request = ImageRequest.Builder(context).data(url).size(48).allowHardware(false).build()
            val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return null
            return dominantHue(result.image.toBitmap().scale(48, 48))
        }

        companion object {
            fun dominantHue(bitmap: Bitmap): Float {
                val buckets = FloatArray(36)
                val hsv = FloatArray(3)
                var fallback = 0f
                for (y in 0 until bitmap.height) {
                    for (x in 0 until bitmap.width) {
                        Color.colorToHSV(bitmap.getPixel(x, y), hsv)
                        val weight = hsv[1] * (1f - kotlin.math.abs(hsv[2] - 0.6f))
                        if (hsv[1] > 0.15f && hsv[2] > 0.15f) buckets[(hsv[0] / 10f).toInt().coerceIn(0, 35)] += weight
                        fallback = hsv[0]
                    }
                }
                val best = buckets.indices.maxBy { buckets[it] }
                return if (buckets[best] > 0f) best * 10f + 5f else fallback
            }
        }
    }
