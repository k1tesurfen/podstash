package app.podstash.core.model

/**
 * Unsubscribing (ARCHITECTURE.md §4.8): delete every downloaded file of the podcast, remove its episodes from
 * the queue, forget the feed. Listening sessions keep their own copy of titles, so stats stay correct.
 */
data class UnfollowPlan(
    val podcastId: String,
    val filesToDelete: List<String>,
    val episodesToDequeue: List<String>,
    val stopPlaybackOf: String?,
) {
    companion object {
        fun of(
            podcastId: String,
            episodes: List<Episode>,
            queue: List<String>,
            nowPlayingEpisodeId: String?,
        ): UnfollowPlan {
            val own = episodes.filter { it.podcastId == podcastId }
            val ownIds = own.map { it.id }.toSet()
            return UnfollowPlan(
                podcastId = podcastId,
                filesToDelete = own.mapNotNull { it.localPath },
                episodesToDequeue = queue.filter { it in ownIds },
                stopPlaybackOf = nowPlayingEpisodeId?.takeIf { it in ownIds },
            )
        }
    }
}
