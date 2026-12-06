package app.podstash.core.feed

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.time.Instant

class FeedDatesTest {
    private fun d(s: String?) = FeedDates.parseDate(s)

    @Test fun rfc1123() = assertThat(d("Fri, 04 Dec 2026 22:35:02 +0000")).isEqualTo(Instant.parse("2026-12-04T22:35:02Z"))

    @Test fun singleDigitDay() = assertThat(d("Fri, 4 Dec 2026 15:00:00 +0000")).isEqualTo(Instant.parse("2026-12-04T15:00:00Z"))

    @Test fun offset() = assertThat(d("Sun, 06 Dec 2026 06:00:00 +0100")).isEqualTo(Instant.parse("2026-12-06T05:00:00Z"))

    @Test fun colonOffset() = assertThat(d("Sun, 06 Dec 2026 06:00:00 +01:00")).isEqualTo(Instant.parse("2026-12-06T05:00:00Z"))

    @Test fun gmt() = assertThat(d("Sat, 5 Dec 2026 10:15:00 GMT")).isEqualTo(Instant.parse("2026-12-05T10:15:00Z"))

    @Test fun namedZoneNoWeekday() = assertThat(d("04 Dec 2026 23:59:59 EST")).isEqualTo(Instant.parse("2026-12-05T04:59:59Z"))

    @Test fun noSeconds() = assertThat(d("Mon, 30 Nov 2026 08:00 PST")).isEqualTo(Instant.parse("2026-11-30T16:00:00Z"))

    @Test fun twoDigitYear() = assertThat(d("Mon, 30 Nov 26 08:00:00 +0000")).isEqualTo(Instant.parse("2026-11-30T08:00:00Z"))

    @Test fun fullMonthName() = assertThat(d("Monday, 30 November 2026 08:00:00 GMT")).isEqualTo(Instant.parse("2026-11-30T08:00:00Z"))

    @Test fun noZone() = assertThat(d("Mon, 30 Nov 2026 08:00:00")).isEqualTo(Instant.parse("2026-11-30T08:00:00Z"))

    @Test fun iso() {
        assertThat(d("2026-12-01T08:30:00Z")).isEqualTo(Instant.parse("2026-12-01T08:30:00Z"))
        assertThat(d("2026-12-01T08:30:00+02:00")).isEqualTo(Instant.parse("2026-12-01T06:30:00Z"))
        assertThat(d("2026-12-01")).isEqualTo(Instant.parse("2026-12-01T00:00:00Z"))
    }

    @Test fun garbage() {
        assertThat(d("yesterday-ish")).isNull()
        assertThat(d("")).isNull()
        assertThat(d(null)).isNull()
        assertThat(d("Mon, 30 Foo 2026 08:00:00 GMT")).isNull()
        assertThat(d("Mon, 31 Feb 2026 08:00:00 GMT")).isNull()
    }

    @Test fun durations() {
        assertThat(FeedDates.parseDurationMs("1:02:03")).isEqualTo(3_723_000)
        assertThat(FeedDates.parseDurationMs("01:33:33")).isEqualTo(5_613_000)
        assertThat(FeedDates.parseDurationMs("45:30")).isEqualTo(2_730_000)
        assertThat(FeedDates.parseDurationMs("3600")).isEqualTo(3_600_000)
        assertThat(FeedDates.parseDurationMs("125.7")).isEqualTo(125_700)
        assertThat(FeedDates.parseDurationMs(" 90 ")).isEqualTo(90_000)
        assertThat(FeedDates.parseDurationMs("about an hour")).isEqualTo(0)
        assertThat(FeedDates.parseDurationMs("1:2:3:4")).isEqualTo(0)
        assertThat(FeedDates.parseDurationMs("-5")).isEqualTo(0)
        assertThat(FeedDates.parseDurationMs(null)).isEqualTo(0)
    }
}
