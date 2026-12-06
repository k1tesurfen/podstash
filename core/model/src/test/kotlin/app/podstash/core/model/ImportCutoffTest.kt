package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ImportCutoffTest {
    private val eps =
        listOf(
            ep("e1", day(1), title = "Finding Mexico City's real death toll"),
            ep("e2", day(10), title = "Explaining maths without Numbers"),
            ep("e3", day(20, hour = 23), title = "The medical trial that changed everything"),
            ep("e4", day(30), title = "Wales jab success"),
        )

    @Test fun `date cutoff marks everything on or before that day`() {
        val c = ImportCutoff.ByDate(LocalDate.of(2026, 11, 20))
        assertThat(c.episodesToMarkPlayed(eps, ZoneOffset.UTC)).containsExactly("e1", "e2", "e3")
    }

    @Test fun `date cutoff is evaluated in the given zone`() {
        // e3 is 20 Nov 23:00 UTC = 21 Nov 00:00 in Berlin, so it is after a 20 Nov cutoff there
        val c = ImportCutoff.ByDate(LocalDate.of(2026, 11, 20))
        assertThat(c.episodesToMarkPlayed(eps, ZoneId.of("Europe/Berlin"))).containsExactly("e1", "e2")
    }

    @Test fun `date before every episode marks nothing`() {
        assertThat(ImportCutoff.ByDate(LocalDate.of(2020, 1, 1)).episodesToMarkPlayed(eps, ZoneOffset.UTC)).isEmpty()
    }

    @Test fun `title cutoff marks that episode and everything older`() {
        val c = ImportCutoff.ByTitle("Explaining maths without Numbers")
        assertThat(c.episodesToMarkPlayed(eps, ZoneOffset.UTC)).containsExactly("e1", "e2")
    }

    @Test fun `title cutoff matches case- and whitespace-insensitively`() {
        val c = ImportCutoff.ByTitle("  the MEDICAL trial   that changed everything ")
        assertThat(c.episodesToMarkPlayed(eps, ZoneOffset.UTC)).containsExactly("e1", "e2", "e3")
    }

    @Test fun `title cutoff ignores typographic quotes and dashes`() {
        val eps =
            listOf(
                ep("a", day(1), title = "Finding Mexico City\u2019s real death toll"),
                ep("b", day(2), title = "Part one \u2013 the start"),
            )
        val curly = ImportCutoff.ByTitle("Finding Mexico City's real death toll")
        assertThat(curly.episodesToMarkPlayed(eps, ZoneOffset.UTC)).containsExactly("a")
        assertThat(ImportCutoff.ByTitle("Part one - the start").episodesToMarkPlayed(eps, ZoneOffset.UTC)).containsExactly("a", "b")
    }

    @Test fun `unknown title marks nothing`() {
        assertThat(ImportCutoff.ByTitle("Nope").episodesToMarkPlayed(eps, ZoneOffset.UTC)).isEmpty()
    }

    @Test fun `parses the OPML attributes`() {
        assertThat(ImportCutoff.fromOpml("2026-11-30", null)).isEqualTo(ImportCutoff.ByDate(LocalDate.of(2026, 11, 30)))
        assertThat(ImportCutoff.fromOpml("2026-11-30T12:00:00Z", null)).isEqualTo(ImportCutoff.ByDate(LocalDate.of(2026, 11, 30)))
        assertThat(ImportCutoff.fromOpml(null, "Episode title")).isEqualTo(ImportCutoff.ByTitle("Episode title"))
        assertThat(ImportCutoff.fromOpml("garbage", "Fallback")).isEqualTo(ImportCutoff.ByTitle("Fallback"))
        assertThat(ImportCutoff.fromOpml("2026-11-30", "Both")).isEqualTo(ImportCutoff.ByDate(LocalDate.of(2026, 11, 30)))
        assertThat(ImportCutoff.fromOpml(" ", "")).isNull()
        assertThat(ImportCutoff.fromOpml(null, null)).isNull()
    }
}
