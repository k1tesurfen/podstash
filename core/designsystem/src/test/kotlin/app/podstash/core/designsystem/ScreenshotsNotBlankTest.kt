package app.podstash.core.designsystem

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Guards against an empty frame being recorded as a reference screenshot. */
class ScreenshotsNotBlankTest {
    @Test fun `no reference screenshot is blank`() {
        val blank = File("src/test/screenshots").listFiles { f -> f.extension == "png" }.orEmpty().filter { it.length() < MIN_BYTES }
        assertTrue("Blank reference screenshots (re-record): ${blank.map { it.name }}", blank.isEmpty())
    }

    private companion object {
        const val MIN_BYTES = 8_000
    }
}
