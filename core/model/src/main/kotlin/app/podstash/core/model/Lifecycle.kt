package app.podstash.core.model

import java.time.Instant

/**
 * Episode lifecycle transitions (ARCHITECTURE.md §4.1). Pure: returns the updated episode plus the side effects
 * the data layer must carry out, so the rules can be tested without a database.
 */
object Lifecycle {
    data class Result(
        val episode: Episode,
        val removeFromQueue: Boolean = false,
        val deleteFile: Boolean = false,
    )

    /**
     * Finished or marked played: PLAYED, position reset, out of the queue, file deleted, metadata kept forever.
     * Audiobook chapters keep their file until the book is removed (design/AUDIOBOOKS.md).
     */
    fun markPlayed(
        episode: Episode,
        now: Instant,
    ): Result =
        if (episode.downloadState == DownloadState.LOCAL) {
            Result(
                episode = episode.copy(playState = PlayState.PLAYED, positionMs = 0, playedAt = now, updatedAt = now),
                removeFromQueue = true,
            )
        } else {
            markPlayedAndDelete(episode, now)
        }

    private fun markPlayedAndDelete(
        episode: Episode,
        now: Instant,
    ): Result =
        Result(
            episode =
                episode.copy(
                    playState = PlayState.PLAYED,
                    positionMs = 0,
                    playedAt = now,
                    downloadState = DownloadState.NONE,
                    localPath = null,
                    updatedAt = now,
                ),
            removeFromQueue = true,
            deleteFile = episode.localPath != null || episode.downloadState != DownloadState.NONE,
        )

    /** Marking unplayed is allowed; the file downloads again on demand. */
    fun markUnplayed(
        episode: Episode,
        now: Instant,
    ): Result = Result(episode.copy(playState = PlayState.NEW, positionMs = 0, playedAt = null, updatedAt = now))

    fun startPlayback(
        episode: Episode,
        now: Instant,
    ): Result =
        if (episode.playState == PlayState.IN_PROGRESS) {
            Result(episode)
        } else {
            Result(episode.copy(playState = PlayState.IN_PROGRESS, playedAt = null, updatedAt = now))
        }

    /** Where a fresh episode starts: after the intro skip, unless it already has a position. */
    fun startPositionMs(
        episode: Episode,
        introSkipMs: Long,
    ): Long =
        when {
            episode.positionMs > 0 -> episode.positionMs
            episode.durationMs in 1..introSkipMs -> 0
            else -> introSkipMs.coerceAtLeast(0)
        }

    /** "Mark this and all older as played": the target plus every older, not yet played episode of the same podcast. */
    fun thisAndOlder(
        target: Episode,
        all: List<Episode>,
    ): List<Episode> =
        all.filter {
            it.podcastId == target.podcastId && !it.isPlayed && (it.id == target.id || it.publishedAt <= target.publishedAt)
        }
}
