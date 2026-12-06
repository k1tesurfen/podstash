package app.podstash.core.model

import java.time.Instant

data class Podcast(
    val id: String,
    val feedUrl: String,
    val title: String,
    val author: String = "",
    val artworkUrl: String? = null,
    val description: String = "",
    val websiteUrl: String? = null,
    val category: String? = null,
    /** Artwork hue in degrees (tints the player, mini player, podcast header). Computed from the artwork. */
    val artHue: Float? = null,
    val autoQueueMode: AutoQueueMode = AutoQueueMode.BOTTOM,
    val introSkipMs: Long = 0,
    val outroSkipMs: Long = 0,
    val playedThroughCutoff: ImportCutoff? = null,
    val overrides: PlaybackOverrides = PlaybackOverrides(),
    val sortIndex: Int = 0,
    val lastRefreshedAt: Instant? = null,
    /** Why the last refresh failed, or null. */
    val lastRefreshError: String? = null,
    val subscribedAt: Instant = Instant.EPOCH,
    val updatedAt: Instant = Instant.EPOCH,
)

data class Episode(
    val id: String,
    val podcastId: String,
    val guid: String,
    val title: String,
    val publishedAt: Instant,
    val durationMs: Long = 0,
    val audioUrl: String,
    val mimeType: String? = null,
    val sizeBytes: Long = 0,
    val description: String = "",
    val chaptersUrl: String? = null,
    val playState: PlayState = PlayState.NEW,
    val positionMs: Long = 0,
    val downloadState: DownloadState = DownloadState.NONE,
    val localPath: String? = null,
    val playedAt: Instant? = null,
    val updatedAt: Instant = Instant.EPOCH,
) {
    val isPlayed: Boolean get() = playState == PlayState.PLAYED
    val isDownloaded: Boolean get() = downloadState == DownloadState.DOWNLOADED && localPath != null
}

data class SkipSegment(
    val episodeId: String,
    val startMs: Long,
    val endMs: Long,
    val kind: SkipSegmentKind,
    val source: SkipSegmentSource,
)

/** Library grid entry. */
data class LibraryItem(
    val podcast: Podcast,
    val unplayedCount: Int,
    val latestEpisodeAt: Instant?,
)

/** Episode plus the podcast bits a list row or the player needs. */
data class EpisodeItem(
    val episode: Episode,
    val podcastTitle: String,
    val artworkUrl: String?,
    val artHue: Float?,
)
