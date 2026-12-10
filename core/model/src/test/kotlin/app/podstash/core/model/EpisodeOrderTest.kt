package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class EpisodeOrderTest {
    private val a = ep("a", published = day(1), title = "Episode 10", durationMs = 1_000)
    private val b = ep("b", published = day(2), title = "episode 2", durationMs = 3_000)
    private val c = ep("c", published = day(3), title = "Bonus", durationMs = 0, playState = PlayState.PLAYED)
    private val d = ep("d", published = day(4), title = "Episode 2", durationMs = 2_000, localPath = "/x")
    private val all = listOf(b, d, a, c)

    private fun ids(list: List<Episode>) = list.map { it.id }

    @Test fun `newest and oldest by release date`() {
        assertThat(ids(EpisodeOrder.sort(all, EpisodeSort.NEWEST))).containsExactly("d", "c", "b", "a").inOrder()
        assertThat(ids(EpisodeOrder.sort(all, EpisodeSort.OLDEST))).containsExactly("a", "b", "c", "d").inOrder()
    }

    @Test fun `titles sort naturally and ignore case, ties newest first`() {
        assertThat(ids(EpisodeOrder.sort(all, EpisodeSort.TITLE_AZ))).containsExactly("c", "d", "b", "a").inOrder()
        assertThat(ids(EpisodeOrder.sort(all, EpisodeSort.TITLE_ZA))).containsExactly("a", "d", "b", "c").inOrder()
    }

    @Test fun `unknown length goes last in both directions`() {
        assertThat(ids(EpisodeOrder.sort(all, EpisodeSort.SHORTEST))).containsExactly("a", "d", "b", "c").inOrder()
        assertThat(ids(EpisodeOrder.sort(all, EpisodeSort.LONGEST))).containsExactly("b", "d", "a", "c").inOrder()
    }

    @Test fun `no grouping is one untitled section`() {
        val s = EpisodeOrder.arrange(all, EpisodeSort.OLDEST, EpisodeGroup.NONE)
        assertThat(s).hasSize(1)
        assertThat(s[0].title).isNull()
        assertThat(EpisodeOrder.arrange(emptyList(), EpisodeSort.NEWEST, EpisodeGroup.NONE)).isEmpty()
    }

    @Test fun `grouping keeps the sort inside each section and drops empty sections`() {
        val played = EpisodeOrder.arrange(all, EpisodeSort.OLDEST, EpisodeGroup.UNPLAYED)
        assertThat(played.map { it.title }).containsExactly("Unplayed", "Played").inOrder()
        assertThat(ids(played[0].episodes)).containsExactly("a", "b", "d").inOrder()

        val downloaded = EpisodeOrder.arrange(all, EpisodeSort.NEWEST, EpisodeGroup.DOWNLOADED)
        assertThat(downloaded.map { it.title }).containsExactly("Downloaded", "Not downloaded").inOrder()
        assertThat(ids(downloaded[0].episodes)).containsExactly("d")

        val none = EpisodeOrder.arrange(listOf(a, b), EpisodeSort.NEWEST, EpisodeGroup.DOWNLOADED)
        assertThat(none.map { it.title }).containsExactly("Not downloaded")
    }
}
