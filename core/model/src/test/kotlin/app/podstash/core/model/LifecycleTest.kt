package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class LifecycleTest {
    private val now = day(20)

    @Test fun `mark played resets position, deletes file, leaves queue, keeps metadata`() {
        val r = Lifecycle.markPlayed(ep("a", positionMs = 1_000, localPath = "/files/a.mp3", playState = PlayState.IN_PROGRESS), now)
        assertThat(r.episode.playState).isEqualTo(PlayState.PLAYED)
        assertThat(r.episode.positionMs).isEqualTo(0)
        assertThat(r.episode.localPath).isNull()
        assertThat(r.episode.downloadState).isEqualTo(DownloadState.NONE)
        assertThat(r.episode.playedAt).isEqualTo(now)
        assertThat(r.episode.updatedAt).isEqualTo(now)
        assertThat(r.episode.title).isEqualTo("Episode a")
        assertThat(r.removeFromQueue).isTrue()
        assertThat(r.deleteFile).isTrue()
    }

    @Test fun `mark played without a file has nothing to delete`() {
        assertThat(Lifecycle.markPlayed(ep("a"), now).deleteFile).isFalse()
    }

    @Test fun `mark played while downloading cancels the download`() {
        val downloading = ep("a").copy(downloadState = DownloadState.DOWNLOADING)
        assertThat(Lifecycle.markPlayed(downloading, now).deleteFile).isTrue()
    }

    @Test fun `mark unplayed goes back to NEW`() {
        val r = Lifecycle.markUnplayed(ep("a", playState = PlayState.PLAYED).copy(playedAt = day(2)), now)
        assertThat(r.episode.playState).isEqualTo(PlayState.NEW)
        assertThat(r.episode.playedAt).isNull()
        assertThat(r.removeFromQueue).isFalse()
        assertThat(r.deleteFile).isFalse()
    }

    @Test fun `start playback moves to IN_PROGRESS once`() {
        val r = Lifecycle.startPlayback(ep("a"), now)
        assertThat(r.episode.playState).isEqualTo(PlayState.IN_PROGRESS)
        val again = Lifecycle.startPlayback(r.episode, day(21))
        assertThat(again.episode.updatedAt).isEqualTo(now)
    }

    @Test fun `start playback of a played episode replays it`() {
        assertThat(Lifecycle.startPlayback(ep("a", playState = PlayState.PLAYED), now).episode.playState).isEqualTo(PlayState.IN_PROGRESS)
    }

    @Test fun `fresh episodes start after the intro skip`() {
        assertThat(Lifecycle.startPositionMs(ep("a"), 15_000)).isEqualTo(15_000)
        assertThat(Lifecycle.startPositionMs(ep("a"), 0)).isEqualTo(0)
    }

    @Test fun `episodes with a position resume there, not at the intro`() {
        assertThat(Lifecycle.startPositionMs(ep("a", positionMs = 1_075_000), 15_000)).isEqualTo(1_075_000)
    }

    @Test fun `an intro longer than the episode is ignored`() {
        assertThat(Lifecycle.startPositionMs(ep("a", durationMs = 10_000), 15_000)).isEqualTo(0)
    }

    @Test fun `this and all older selects older unplayed episodes of the same podcast`() {
        val all =
            listOf(
                ep("new", day(10)),
                ep("target", day(8)),
                ep("old", day(5)),
                ep("older-played", day(3), playState = PlayState.PLAYED),
                ep("other-podcast", day(1), podcastId = "p2"),
                ep("same-day", day(8, hour = 3)),
            )
        assertThat(Lifecycle.thisAndOlder(all[1], all).map { it.id }).containsExactly("target", "old", "same-day")
    }
}
