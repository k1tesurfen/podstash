package app.podstash.core.model

/** Sorting and grouping of a podcast's episode list (podcast page ⋮ menu). Pure, so it is unit tested. */
object EpisodeOrder {
    /** One section of the list. [title] is null when the list is not grouped. */
    data class Section(
        val title: String?,
        val episodes: List<Episode>,
    )

    fun sort(
        episodes: List<Episode>,
        sort: EpisodeSort,
    ): List<Episode> {
        // ties (same date, title or length) fall back to newest first, so the order is stable between refreshes
        val newest = compareByDescending<Episode> { it.publishedAt }.thenBy { it.id }
        val cmp: Comparator<Episode> =
            when (sort) {
                EpisodeSort.NEWEST -> newest

                EpisodeSort.OLDEST -> compareBy<Episode> { it.publishedAt }.thenBy { it.id }

                EpisodeSort.TITLE_AZ -> Comparator<Episode> { a, b -> naturalCompare(a.title, b.title) }.then(newest)

                EpisodeSort.TITLE_ZA -> Comparator<Episode> { a, b -> naturalCompare(b.title, a.title) }.then(newest)

                // unknown length (0) goes to the end in both directions
                EpisodeSort.SHORTEST -> compareBy<Episode> { it.durationMs <= 0 }.thenBy { it.durationMs }.then(newest)

                EpisodeSort.LONGEST -> compareBy<Episode> { it.durationMs <= 0 }.thenByDescending { it.durationMs }.then(newest)
            }
        return episodes.sortedWith(cmp)
    }

    /** Sorted sections; empty sections are left out. */
    fun arrange(
        episodes: List<Episode>,
        sort: EpisodeSort,
        group: EpisodeGroup,
    ): List<Section> {
        val sorted = sort(episodes, sort)
        val split: Pair<Pair<String, String>, (Episode) -> Boolean> =
            when (group) {
                EpisodeGroup.NONE -> return if (sorted.isEmpty()) emptyList() else listOf(Section(null, sorted))
                EpisodeGroup.DOWNLOADED -> ("Downloaded" to "Not downloaded") to { it.isDownloaded }
                EpisodeGroup.UNPLAYED -> ("Unplayed" to "Played") to { !it.isPlayed }
            }
        val (yes, no) = sorted.partition(split.second)
        return listOfNotNull(
            Section(split.first.first, yes).takeIf { yes.isNotEmpty() },
            Section(split.first.second, no).takeIf { no.isNotEmpty() },
        )
    }

    /** Case-insensitive, with digit runs compared as numbers: "Episode 2" before "Episode 10". */
    fun naturalCompare(
        a: String,
        b: String,
    ): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                val si = i
                val sj = j
                while (i < a.length && a[i].isDigit()) i++
                while (j < b.length && b[j].isDigit()) j++
                val na = a.substring(si, i).trimStart('0')
                val nb = b.substring(sj, j).trimStart('0')
                if (na.length != nb.length) return na.length - nb.length
                val c = na.compareTo(nb)
                if (c != 0) return c
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                i++
                j++
            }
        }
        return (a.length - i) - (b.length - j)
    }
}
