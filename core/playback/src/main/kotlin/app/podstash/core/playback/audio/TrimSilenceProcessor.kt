package app.podstash.core.playback.audio

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import app.podstash.core.model.TrimSilence
import java.nio.ByteBuffer

/**
 * Silence trimming with three presets (ARCHITECTURE.md §3), built on Media3's [SilenceSkippingAudioProcessor].
 * That class fixes its tuning at construction, so this processor keeps one instance per preset and switches
 * between them whenever the audio pipeline is (re)configured. The player triggers that by toggling
 * skip-silence (see [PodstashAudioChain]).
 */
class TrimSilenceProcessor : AudioProcessor {
    private val processors: Map<TrimSilence, SilenceSkippingAudioProcessor> =
        mapOf(
            // minimum silence to act on, share of silence kept, max silence kept, volume kept when muting, threshold
            TrimSilence.MILD to SilenceSkippingAudioProcessor(400_000, 0.4f, 1_000_000, 10, 1024),
            TrimSilence.MEDIUM to SilenceSkippingAudioProcessor(250_000, 0.2f, 500_000, 10, 1024),
            TrimSilence.MAX to SilenceSkippingAudioProcessor(120_000, 0.05f, 200_000, 0, 1536),
        ).onEach { it.value.setEnabled(true) }

    /** Level to use from the next configure on. */
    @Volatile var level: TrimSilence = TrimSilence.MILD

    /** Whether skip-silence is on at all (driven by the player through the audio chain). */
    @Volatile var enabled: Boolean = false

    private var active: SilenceSkippingAudioProcessor? = null
    private var sampleRateHz: Int = 0
    private var skippedBefore: Long = 0

    /** Frames removed since the processor was created, across preset switches and resets. */
    val skippedFrames: Long get() = skippedBefore + (active?.skippedFrames ?: 0)

    /** [skippedFrames] in milliseconds of media time. */
    val skippedMs: Long get() = if (sampleRateHz > 0) skippedFrames * 1000 / sampleRateHz else 0

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        retireActive()
        sampleRateHz = inputAudioFormat.sampleRate
        val chosen = if (enabled && level != TrimSilence.OFF) processors.getValue(level) else null
        active = chosen
        return chosen?.configure(inputAudioFormat) ?: AudioFormat.NOT_SET
    }

    override fun isActive(): Boolean = active?.isActive == true

    override fun queueInput(inputBuffer: ByteBuffer) {
        active?.queueInput(inputBuffer)
    }

    override fun queueEndOfStream() {
        active?.queueEndOfStream()
    }

    override fun getOutput(): ByteBuffer = active?.output ?: AudioProcessor.EMPTY_BUFFER

    override fun isEnded(): Boolean = active?.isEnded ?: true

    @Deprecated("Deprecated in Java")
    override fun flush() {
        active?.flush(AudioProcessor.StreamMetadata.DEFAULT)
    }

    override fun flush(streamMetadata: AudioProcessor.StreamMetadata) {
        active?.flush(streamMetadata)
    }

    override fun reset() {
        retireActive()
        active = null
    }

    /** Media3 resets an instance's counter on reset(); keep the running total. */
    private fun retireActive() {
        active?.let {
            skippedBefore += it.skippedFrames
            it.reset()
        }
    }
}
