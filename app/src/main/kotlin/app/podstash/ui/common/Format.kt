package app.podstash.ui.common

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

/** Formatting helpers matching the prototype (`fmt`, `mins`, `dateStr` in app.js). */
object Format {
    /** "17:55" or "1:02:03". */
    fun clock(ms: Long): String {
        val s = (ms.coerceAtLeast(0) / 1000.0).roundToLong()
        val h = s / 3600
        val m = (s % 3600) / 60
        val x = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, x) else "%d:%02d".format(m, x)
    }

    /** "45m" or "1h 5m". */
    fun minutes(ms: Long): String {
        val s = ms.coerceAtLeast(0) / 1000
        return if (s >= 3600) "${s / 3600}h ${((s % 3600) / 60.0).roundToLong()}m" else "${(s / 60.0).roundToLong()}m"
    }

    /** Book progress: "2 h 40 m", "40 m". Rounds up, so the last seconds read "1 m", not "0 m". */
    fun hoursMinutes(ms: Long): String {
        val totalMin = kotlin.math.ceil(ms.coerceAtLeast(0) / 60_000.0).toLong()
        val h = totalMin / 60
        val m = totalMin % 60
        return if (h > 0) "$h h $m m" else "$m m"
    }

    /** Series number without a needless ".0": 1.0 → "1", 2.5 → "2.5". */
    fun number(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()

    /** "6 DEC 2026" (episode list overline). */
    fun date(
        instant: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK).format(instant.atZone(zone)).uppercase(Locale.UK)

    /** "1,1x" with the device's decimal separator, as in the effects sheet. */
    fun speed(speed: Float): String = String.format(Locale.getDefault(), "%.1fx", speed)

    /** "1.1×" for summaries. */
    fun speedShort(speed: Float): String = String.format(Locale.getDefault(), "%.1f×", speed)

    /** Stats hero: "290 days 5 hours", "3 hours 12 minutes", "12 minutes". */
    fun longDuration(ms: Long): String {
        val totalMin = ms.coerceAtLeast(0) / 60_000
        val days = totalMin / (24 * 60)
        val hours = (totalMin % (24 * 60)) / 60
        val mins = totalMin % 60
        return when {
            days > 0 -> "${plural(days, "day")} ${plural(hours, "hour")}"
            hours > 0 -> "${plural(hours, "hour")} ${plural(mins, "minute")}"
            else -> plural(mins, "minute")
        }
    }

    /** Stats audiobook split: "31 hours", "1 hour", "45 minutes" (never days). */
    fun hoursTotal(ms: Long): String {
        val totalMin = ms.coerceAtLeast(0) / 60_000
        return if (totalMin >= 60) plural(totalMin / 60, "hour") else plural(totalMin, "minute")
    }

    /** Stat cards: "7d 2h", "3h 12m", "12m". */
    fun compactDuration(ms: Long): String {
        val totalMin = ms.coerceAtLeast(0) / 60_000
        val d = totalMin / (24 * 60)
        val h = (totalMin % (24 * 60)) / 60
        val m = totalMin % 60
        return when {
            d > 0 -> "${d}d ${h}h"
            h > 0 -> "${h}h ${m}m"
            else -> "${m}m"
        }
    }

    /** "11 hours, 3 minutes, 25 seconds" (time saved hint in the effects sheet). */
    fun spelledOut(ms: Long): String {
        val s = ms.coerceAtLeast(0) / 1000
        val parts =
            listOfNotNull(
                (s / 3600).takeIf { it > 0 }?.let { plural(it, "hour") },
                ((s % 3600) / 60).takeIf { it > 0 }?.let { plural(it, "minute") },
                plural(s % 60, "second"),
            )
        return parts.joinToString(", ")
    }

    fun seconds(s: Int): String = if (s == 0) "Off" else "$s s"

    fun bytes(b: Long): String =
        when {
            b >= 1_000_000_000 -> String.format(Locale.getDefault(), "%.1f GB", b / 1e9)
            b >= 1_000_000 -> String.format(Locale.getDefault(), "%.0f MB", b / 1e6)
            else -> String.format(Locale.getDefault(), "%.0f KB", b / 1e3)
        }

    private fun plural(
        n: Long,
        word: String,
    ) = "$n $word${if (n == 1L) "" else "s"}"
}
