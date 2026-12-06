package app.podstash.core.playback

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import app.podstash.core.model.TrimSilence
import app.podstash.core.playback.audio.TrimSilenceProcessor
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

class TrimSilenceProcessorTest {
    private val rate = 44_100
    private val format = AudioProcessor.AudioFormat(rate, 1, C.ENCODING_PCM_16BIT)

    /** 1 s tone, [silenceSec] s of silence, 1 s tone, as 16-bit mono PCM. */
    private fun pcm(silenceSec: Double): ByteBuffer {
        val tone = { n: Int -> (0 until n).map { (sin(2 * PI * 440 * it / rate) * 12_000).toInt().toShort() } }
        val samples = tone(rate) + List((rate * silenceSec).toInt()) { 0.toShort() } + tone(rate)
        val buf = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { buf.putShort(it) }
        buf.flip()
        return buf
    }

    /** Runs the buffer through the processor and returns the number of output frames. */
    private fun run(
        p: TrimSilenceProcessor,
        input: ByteBuffer,
    ): Long {
        p.configure(format)
        p.flush(AudioProcessor.StreamMetadata.DEFAULT)
        var out = 0L
        val chunk = 4096
        while (input.hasRemaining()) {
            val slice = input.slice().order(ByteOrder.nativeOrder())
            slice.limit(minOf(chunk, input.remaining()))
            val before = slice.remaining()
            p.queueInput(slice)
            input.position(input.position() + (before - slice.remaining()))
            out += p.output.remaining() / 2
        }
        p.queueEndOfStream()
        while (!p.isEnded) {
            val o = p.output
            if (!o.hasRemaining()) break
            out += o.remaining() / 2
        }
        return out
    }

    @Test fun `disabled processor is inactive and passes nothing through itself`() {
        val p = TrimSilenceProcessor()
        p.enabled = false
        assertThat(p.configure(format)).isEqualTo(AudioProcessor.AudioFormat.NOT_SET)
        assertThat(p.isActive).isFalse()
    }

    @Test fun `OFF level is inactive even when enabled`() {
        val p =
            TrimSilenceProcessor().apply {
                enabled = true
                level = TrimSilence.OFF
            }
        assertThat(p.configure(format)).isEqualTo(AudioProcessor.AudioFormat.NOT_SET)
    }

    @Test fun `each preset removes silence, stronger presets remove more`() {
        val removed =
            TrimSilence.entries.filter { it != TrimSilence.OFF }.associateWith { level ->
                val p =
                    TrimSilenceProcessor().apply {
                        enabled = true
                        this.level = level
                    }
                val outFrames = run(p, pcm(silenceSec = 2.0))
                assertThat(p.isActive).isTrue()
                val inFrames = rate * 4L
                assertThat(p.skippedFrames).isGreaterThan(0)
                assertThat(outFrames + p.skippedFrames).isAtMost(inFrames)
                p.skippedMs
            }
        assertThat(removed.getValue(TrimSilence.MILD)).isLessThan(removed.getValue(TrimSilence.MEDIUM))
        assertThat(removed.getValue(TrimSilence.MEDIUM)).isLessThan(removed.getValue(TrimSilence.MAX))
        // Mad Max keeps at most ~200 ms of a 2 s pause
        assertThat(removed.getValue(TrimSilence.MAX)).isAtLeast(1_700)
    }

    @Test fun `short pauses below the threshold are kept by mild`() {
        val p =
            TrimSilenceProcessor().apply {
                enabled = true
                level = TrimSilence.MILD
            }
        run(p, pcm(silenceSec = 0.3))
        assertThat(p.skippedMs).isEqualTo(0)
    }

    @Test fun `skipped total survives preset switches`() {
        val p =
            TrimSilenceProcessor().apply {
                enabled = true
                level = TrimSilence.MAX
            }
        run(p, pcm(2.0))
        val first = p.skippedFrames
        p.level = TrimSilence.MEDIUM
        run(p, pcm(2.0))
        assertThat(p.skippedFrames).isGreaterThan(first)
        p.reset()
        assertThat(p.skippedFrames).isAtLeast(first)
    }
}
