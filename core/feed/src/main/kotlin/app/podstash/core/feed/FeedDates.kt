package app.podstash.core.feed

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeParseException

/** Lenient parsing of the date and duration formats found in real feeds. */
object FeedDates {
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val NAMED_ZONES =
        mapOf(
            "GMT" to 0,
            "UT" to 0,
            "UTC" to 0,
            "Z" to 0,
            "EST" to -5,
            "EDT" to -4,
            "CST" to -6,
            "CDT" to -5,
            "MST" to -7,
            "MDT" to -6,
            "PST" to -8,
            "PDT" to -7,
            "BST" to 1,
            "CET" to 1,
            "CEST" to 2,
            "MEZ" to 1,
            "MESZ" to 2,
            "EET" to 2,
            "EEST" to 3,
        )

    // [Day,] d Mon yyyy HH:mm[:ss] [zone]
    private val RFC822 =
        Regex(
            """^(?:[A-Za-z]{2,9},?\s*)?(\d{1,2})\s+([A-Za-z]{3,9})\.?\s+(\d{2,4})\s+""" +
                """(\d{1,2}):(\d{2})(?::(\d{2}))?(?:\.\d+)?\s*([A-Za-z]{1,5}|[+-]\d{2}:?\d{2})?""",
        )

    /** RFC 822/1123 (with common deviations) or ISO 8601. Returns null when nothing matches. */
    fun parseDate(raw: String?): Instant? {
        val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        RFC822.find(s)?.let { m -> rfc822(m)?.let { return it } }
        return iso(s)
    }

    private fun rfc822(m: MatchResult): Instant? {
        val (d, mon, y, hh, mm) = m.destructured
        val ss = m.groupValues[6].ifEmpty { "0" }
        val month = MONTHS.indexOf(mon.take(3).lowercase()) + 1
        if (month == 0) return null
        val year = y.toInt().let { if (it < 100) 2000 + it else it }
        val offset = zoneOffset(m.groupValues[7]) ?: return null
        return runCatching { LocalDateTime.of(year, month, d.toInt(), hh.toInt(), mm.toInt(), ss.toInt()).toInstant(offset) }.getOrNull()
    }

    private fun zoneOffset(zone: String): ZoneOffset? {
        if (zone.isEmpty()) return ZoneOffset.UTC
        NAMED_ZONES[zone.uppercase()]?.let { return ZoneOffset.ofHours(it) }
        val digits = zone.replace(":", "")
        if (digits.length == 5 && (digits[0] == '+' || digits[0] == '-')) {
            val sign = if (digits[0] == '-') -1 else 1
            return runCatching {
                ZoneOffset.ofHoursMinutes(sign * digits.substring(1, 3).toInt(), sign * digits.substring(3, 5).toInt())
            }.getOrNull()
        }
        return ZoneOffset.UTC // unknown military/named zone: better slightly off than dropped
    }

    private fun iso(s: String): Instant? =
        try {
            OffsetDateTime.parse(s).toInstant()
        } catch (_: DateTimeParseException) {
            try {
                Instant.parse(s)
            } catch (_: DateTimeParseException) {
                try {
                    LocalDateTime.parse(s).toInstant(ZoneOffset.UTC)
                } catch (_: DateTimeParseException) {
                    runCatching { LocalDate.parse(s.take(10)).atStartOfDay().toInstant(ZoneOffset.UTC) }.getOrNull()
                }
            }
        }

    /** `itunes:duration`: "H:MM:SS", "MM:SS", "SSSS" or "SSSS.s". Returns 0 when unknown. */
    fun parseDurationMs(raw: String?): Long {
        val s = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return 0
        val parts = s.split(':')
        if (parts.size > 3) return 0
        val numbers = parts.map { it.trim().toDoubleOrNull() ?: return 0 }
        val seconds = numbers.fold(0.0) { acc, n -> acc * 60 + n }
        return if (seconds < 0) 0 else Math.round(seconds * 1000)
    }
}
