package app.podstash.core.model

import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

class StableIdsTest {
    @Test fun `ids are stable and 32 hex chars`() {
        val a = StableIds.episodeId("https://feeds.example.com/show.xml", "guid-1")
        assertThat(a).hasLength(32)
        assertThat(a).matches("[0-9a-f]{32}")
        assertThat(StableIds.episodeId("https://feeds.example.com/show.xml", "guid-1")).isEqualTo(a)
    }

    @Test fun `scheme and host case and trailing slash don't matter`() {
        assertThat(StableIds.podcastId("HTTPS://Feeds.Example.com/Show/")).isEqualTo(StableIds.podcastId("https://feeds.example.com/Show"))
    }

    @Test fun `path case does matter`() {
        assertThat(StableIds.podcastId("https://e.com/A")).isNotEqualTo(StableIds.podcastId("https://e.com/a"))
    }

    @Test fun `different guids or feeds give different ids`() {
        val f = "https://e.com/f"
        assertThat(StableIds.episodeId(f, "1")).isNotEqualTo(StableIds.episodeId(f, "2"))
        assertThat(StableIds.episodeId(f, "1")).isNotEqualTo(StableIds.episodeId("https://e.com/g", "1"))
        assertThat(StableIds.podcastId(f)).isNotEqualTo(StableIds.episodeId(f, ""))
    }
}
