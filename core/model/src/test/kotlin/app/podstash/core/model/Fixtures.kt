package app.podstash.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

internal fun day(
    d: Int,
    hour: Int = 6,
): Instant = LocalDate.of(2026, 11, d).atTime(hour, 0).toInstant(ZoneOffset.UTC)

internal fun ep(
    id: String,
    published: Instant = day(1),
    podcastId: String = "p1",
    title: String = "Episode $id",
    playState: PlayState = PlayState.NEW,
    durationMs: Long = 3_600_000,
    positionMs: Long = 0,
    localPath: String? = null,
) = Episode(
    id = id,
    podcastId = podcastId,
    guid = id,
    title = title,
    publishedAt = published,
    durationMs = durationMs,
    audioUrl = "https://example.com/$id.mp3",
    playState = playState,
    positionMs = positionMs,
    localPath = localPath,
    downloadState = if (localPath != null) DownloadState.DOWNLOADED else DownloadState.NONE,
)

internal fun podcast(
    id: String = "p1",
    overrides: PlaybackOverrides = PlaybackOverrides(),
    intro: Long = 0,
    outro: Long = 0,
) = Podcast(
    id = id,
    feedUrl = "https://example.com/$id.xml",
    title = "Podcast $id",
    overrides = overrides,
    introSkipMs = intro,
    outroSkipMs = outro,
)
