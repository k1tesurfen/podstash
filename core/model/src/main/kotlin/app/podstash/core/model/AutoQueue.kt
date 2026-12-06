package app.podstash.core.model

import java.time.Instant

/**
 * Auto-queue rules (ARCHITECTURE.md §4.2, §4.7). The only place they live, so a later
 * "keep only newest unplayed" rule for news podcasts (§8) slots in here.
 */
object AutoQueue {
    data class Candidate(
        val episodeId: String,
        val mode: AutoQueueMode,
        val publishedAt: Instant,
    )

    /**
     * Returns the new Up Next order after a refresh discovered [candidates].
     *
     * - `TOP` episodes go to the top, `BOTTOM` episodes to the end, `OFF` episodes are ignored.
     * - Several episodes from one refresh keep release order (oldest first) within their group.
     * - Episodes already queued, or [excluded] (e.g. the one playing right now), are not added again.
     * - At [limit]: `STOP` adds nothing more (TOP episodes get the free slots first); `ONLY_TOP` still
     *   adds TOP episodes beyond the limit but no BOTTOM episodes.
     */
    fun apply(
        queue: List<String>,
        candidates: List<Candidate>,
        limit: Int,
        limitAction: QueueLimitAction,
        excluded: Set<String> = emptySet(),
    ): List<String> {
        val present = queue.toHashSet() + excluded
        val fresh =
            candidates
                .filter { it.mode != AutoQueueMode.OFF && it.episodeId !in present }
                .distinctBy { it.episodeId }
                .sortedWith(compareBy<Candidate> { it.publishedAt }.thenBy { it.episodeId })
        val top = fresh.filter { it.mode == AutoQueueMode.TOP }.map { it.episodeId }
        val bottom = fresh.filter { it.mode == AutoQueueMode.BOTTOM }.map { it.episodeId }

        var free = (limit - queue.size).coerceAtLeast(0)
        val addTop =
            when (limitAction) {
                QueueLimitAction.ONLY_TOP -> top
                QueueLimitAction.STOP -> top.take(free)
            }
        free = (free - addTop.size).coerceAtLeast(0)
        val addBottom = bottom.take(free)
        return addTop + queue + addBottom
    }
}
