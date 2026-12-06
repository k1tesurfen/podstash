package app.podstash.core.model

/** How far a book is listened: tile progress bar / check badge, "3 of 13 · 2 h 40 m left" on the book page. */
data class BookProgress(
    val chapterCount: Int,
    val playedCount: Int,
    val totalMs: Long,
    /** Played chapters plus the position inside started ones. */
    val listenedMs: Long,
) {
    val remainingMs: Long get() = (totalMs - listenedMs).coerceAtLeast(0)
    val finished: Boolean get() = chapterCount > 0 && playedCount == chapterCount
    val started: Boolean get() = playedCount > 0 || listenedMs > 0

    /** 0–1 for the tile's progress bar (by duration; by chapters when durations are unknown). */
    val fraction: Float
        get() =
            when {
                finished -> 1f
                totalMs > 0 -> (listenedMs.toFloat() / totalMs).coerceIn(0f, 1f)
                chapterCount > 0 -> playedCount.toFloat() / chapterCount
                else -> 0f
            }
}

/** Audiobook rules (design/AUDIOBOOKS.md). Chapters are episodes with a [Episode.chapterNumber]. */
object Audiobook {
    /** Book order. */
    fun ordered(
        chapters: List<Episode>,
    ): List<Episode> = chapters.sortedWith(compareBy<Episode> { it.chapterNumber ?: Int.MAX_VALUE }.thenBy { it.id })

    /**
     * What plays after [finished]: a book always continues with its next chapter (in book order, whether or not that
     * chapter was played before), regardless of Up Next. Null after the last chapter: then Up Next continues.
     */
    fun nextChapter(
        finished: Episode,
        chapters: List<Episode>,
    ): Episode? {
        val n = finished.chapterNumber ?: return null
        return ordered(chapters).firstOrNull { it.podcastId == finished.podcastId && (it.chapterNumber ?: 0) > n }
    }

    /**
     * The chapter behind "Continue": the started chapter listened to most recently, else the first unplayed chapter
     * after the last played one, else the first unplayed chapter. Null when the book is finished.
     */
    fun continueChapter(chapters: List<Episode>): Episode? {
        val book = ordered(chapters)
        book.filter { !it.isPlayed && (it.positionMs > 0 || it.playState == PlayState.IN_PROGRESS) }
            .maxByOrNull { it.updatedAt }
            ?.let { return it }
        val lastPlayed = book.indexOfLast { it.isPlayed }
        return book.drop(lastPlayed + 1).firstOrNull { !it.isPlayed } ?: book.firstOrNull { !it.isPlayed }
    }

    fun progress(chapters: List<Episode>): BookProgress =
        BookProgress(
            chapterCount = chapters.size,
            playedCount = chapters.count { it.isPlayed },
            totalMs = chapters.sumOf { it.durationMs.coerceAtLeast(0) },
            listenedMs =
                chapters.sumOf {
                    when {
                        it.isPlayed -> it.durationMs.coerceAtLeast(0)
                        it.durationMs > 0 -> it.positionMs.coerceIn(0, it.durationMs)
                        else -> 0
                    }
                },
        )

    /**
     * Where a newly added book goes in the library's drag & drop order: "ordered by series and number by default".
     * Inserted before the first existing book that sorts after it; manual reordering of the others is kept.
     */
    fun insertionIndex(
        existing: List<Podcast>,
        new: Podcast,
    ): Int {
        val i = existing.indexOfFirst { libraryOrder.compare(it, new) > 0 }
        return if (i < 0) existing.size else i
    }

    /** Series (or the title for books without one), then number, then title; text compared naturally. */
    val libraryOrder: Comparator<Podcast> =
        Comparator { a, b ->
            NaturalOrder.compare(a.series ?: a.title, b.series ?: b.title).takeIf { it != 0 }
                ?: compareValues(a.seriesNumber ?: Double.MAX_VALUE, b.seriesNumber ?: Double.MAX_VALUE).takeIf { it != 0 }
                ?: NaturalOrder.compare(a.title, b.title)
        }

    /** Audio files podstash can add as chapters. */
    val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "m4b", "aac", "ogg", "opus", "flac")

    /** Cover files that win over any other image in the folder (lower index = preferred). */
    private val COVER_NAMES = listOf("cover", "folder", "front")
    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    fun isAudio(fileName: String): Boolean = fileName.substringAfterLast('.', "").lowercase() in AUDIO_EXTENSIONS

    /** `cover.*`, `folder.*`, `front.*`, or the only image in the folder; null → embedded cover or placeholder. */
    fun coverFile(fileNames: List<String>): String? {
        val images = fileNames.filter { it.substringAfterLast('.', "").lowercase() in IMAGE_EXTENSIONS }
        COVER_NAMES.forEach { name ->
            images.firstOrNull { it.substringBeforeLast('.').equals(name, ignoreCase = true) }?.let { return it }
        }
        return images.singleOrNull()
    }

    /** One audio file of a book folder with what its tags say about the order. */
    data class ChapterFile(
        val fileName: String,
        val track: Int? = null,
        val disc: Int? = null,
    )

    /**
     * Chapter order: by (disc, track) tags when every file has a distinct one, else natural sort of the file names
     * ("2" before "10").
     */
    fun chapterOrder(files: List<ChapterFile>): List<ChapterFile> {
        val keys = files.map { f -> f.track?.let { (f.disc ?: 1) to it } }
        val byTags = keys.none { it == null } && keys.distinct().size == keys.size
        return if (byTags) {
            files.sortedWith(
                compareBy<ChapterFile>({ it.disc ?: 1 }, { it.track }).thenComparator {
                    a,
                    b,
                    ->
                    NaturalOrder.compare(a.fileName, b.fileName)
                },
            )
        } else {
            files.sortedWith { a, b -> NaturalOrder.compare(a.fileName, b.fileName) }
        }
    }
}

/** "Natural" text order: digit runs compare as numbers ("Kapitel 2" < "Kapitel 10"), letters ignore case. */
object NaturalOrder : Comparator<String> {
    private val chunk = Regex("\\d+|\\D+")

    override fun compare(
        a: String,
        b: String,
    ): Int {
        val x = chunk.findAll(a).map { it.value }.toList()
        val y = chunk.findAll(b).map { it.value }.toList()
        for (i in 0 until minOf(x.size, y.size)) {
            val p = x[i]
            val q = y[i]
            val c =
                if (p[0].isDigit() && q[0].isDigit()) {
                    p.trimStart('0').length.compareTo(q.trimStart('0').length).takeIf { it != 0 }
                        ?: p.trimStart('0').compareTo(q.trimStart('0'))
                } else {
                    p.compareTo(q, ignoreCase = true)
                }
            if (c != 0) return c
        }
        return x.size.compareTo(y.size).takeIf { it != 0 } ?: a.compareTo(b)
    }
}
