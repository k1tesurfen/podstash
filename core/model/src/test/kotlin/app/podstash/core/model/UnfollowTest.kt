package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class UnfollowTest {
    private val episodes =
        listOf(
            ep("a", localPath = "/f/a.mp3"),
            ep("b"),
            ep("c", localPath = "/f/c.mp3"),
            ep("x", podcastId = "p2", localPath = "/f/x.mp3"),
        )

    @Test fun `deletes own files, dequeues own episodes, keeps the rest`() {
        val plan = UnfollowPlan.of("p1", episodes, queue = listOf("x", "b", "a"), nowPlayingEpisodeId = "x")
        assertThat(plan.filesToDelete).containsExactly("/f/a.mp3", "/f/c.mp3")
        assertThat(plan.episodesToDequeue).containsExactly("b", "a").inOrder()
        assertThat(plan.stopPlaybackOf).isNull()
    }

    @Test fun `stops playback when the playing episode belongs to the podcast`() {
        assertThat(UnfollowPlan.of("p1", episodes, emptyList(), nowPlayingEpisodeId = "c").stopPlaybackOf).isEqualTo("c")
    }

    @Test fun `podcast with nothing downloaded or queued`() {
        val plan = UnfollowPlan.of("p3", episodes, listOf("a"), null)
        assertThat(plan.filesToDelete).isEmpty()
        assertThat(plan.episodesToDequeue).isEmpty()
    }
}
