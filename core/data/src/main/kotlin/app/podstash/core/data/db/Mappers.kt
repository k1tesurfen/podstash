package app.podstash.core.data.db

import app.podstash.core.model.BookProgress
import app.podstash.core.model.Episode
import app.podstash.core.model.EpisodeItem
import app.podstash.core.model.ImportCutoff
import app.podstash.core.model.ImportedStats
import app.podstash.core.model.LibraryItem
import app.podstash.core.model.ListeningDay
import app.podstash.core.model.ListeningSession
import app.podstash.core.model.PlaybackOverrides
import app.podstash.core.model.Podcast
import app.podstash.core.model.SkipSegment
import java.time.Instant
import java.time.LocalDate

internal fun Long.toInstant(): Instant = Instant.ofEpochMilli(this)

fun PodcastEntity.toModel() =
    Podcast(
        id = id,
        feedUrl = feedUrl,
        title = title,
        author = author,
        artworkUrl = artworkUrl,
        description = description,
        websiteUrl = websiteUrl,
        category = category,
        artHue = artHue,
        autoQueueMode = autoQueueMode,
        introSkipMs = introSkipMs,
        outroSkipMs = outroSkipMs,
        playedThroughCutoff = cutoffDate?.let { ImportCutoff.ByDate(LocalDate.parse(it)) } ?: cutoffTitle?.let { ImportCutoff.ByTitle(it) },
        overrides = PlaybackOverrides(speed, trimSilence, volumeBoost, skipBackSec, skipForwardSec, autoDownload),
        sortIndex = sortIndex,
        lastRefreshedAt = lastRefreshedAt?.toInstant(),
        lastRefreshError = lastRefreshError,
        subscribedAt = subscribedAt.toInstant(),
        updatedAt = updatedAt.toInstant(),
        kind = kind,
        narrator = narrator,
        series = series,
        seriesNumber = seriesNumber,
        year = year,
        episodeSort = episodeSort,
        episodeGroup = episodeGroup,
    )

/** Applies the user-editable fields of [p] onto this row, keeping feed bookkeeping (etag, …). */
fun PodcastEntity.withSettingsFrom(
    p: Podcast,
    now: Long,
) = copy(
    autoQueueMode = p.autoQueueMode,
    introSkipMs = p.introSkipMs,
    outroSkipMs = p.outroSkipMs,
    cutoffDate = (p.playedThroughCutoff as? ImportCutoff.ByDate)?.date?.toString(),
    cutoffTitle = (p.playedThroughCutoff as? ImportCutoff.ByTitle)?.title,
    speed = p.overrides.speed,
    trimSilence = p.overrides.trimSilence,
    volumeBoost = p.overrides.volumeBoost,
    skipBackSec = p.overrides.skipBackSec,
    skipForwardSec = p.overrides.skipForwardSec,
    autoDownload = p.overrides.autoDownload,
    artHue = p.artHue ?: artHue,
    episodeSort = p.episodeSort,
    episodeGroup = p.episodeGroup,
    // a feed would overwrite these on the next refresh; books have no feed, so their names are editable in the app
    title = if (kind == app.podstash.core.model.PodcastKind.AUDIOBOOK) p.title.trim().ifEmpty { title } else title,
    author = if (kind == app.podstash.core.model.PodcastKind.AUDIOBOOK) p.author.trim() else author,
    narrator = if (kind == app.podstash.core.model.PodcastKind.AUDIOBOOK) p.narrator.trim() else narrator,
    updatedAt = now,
)

fun EpisodeEntity.toModel() =
    Episode(
        id = id,
        podcastId = podcastId,
        guid = guid,
        title = title,
        publishedAt = publishedAt.toInstant(),
        durationMs = durationMs,
        audioUrl = audioUrl,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        description = description,
        chaptersUrl = chaptersUrl,
        playState = playState,
        positionMs = positionMs,
        downloadState = downloadState,
        localPath = localPath,
        playedAt = playedAt?.toInstant(),
        updatedAt = updatedAt.toInstant(),
        chapterNumber = chapterNumber,
    )

fun Episode.toEntity(
    firstSeenAt: Long,
    downloadedBytes: Long = 0,
) = EpisodeEntity(
    id = id,
    podcastId = podcastId,
    guid = guid,
    title = title,
    publishedAt = publishedAt.toEpochMilli(),
    durationMs = durationMs,
    audioUrl = audioUrl,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    description = description,
    chaptersUrl = chaptersUrl,
    playState = playState,
    positionMs = positionMs,
    downloadState = downloadState,
    localPath = localPath,
    downloadedBytes = downloadedBytes,
    playedAt = playedAt?.toEpochMilli(),
    firstSeenAt = firstSeenAt,
    updatedAt = updatedAt.toEpochMilli(),
    chapterNumber = chapterNumber,
)

fun EpisodeWithPodcast.toModel() = EpisodeItem(episode.toModel(), podcastTitle, podcastArtworkUrl, podcastArtHue)

fun PodcastWithCounts.toModel() =
    LibraryItem(
        podcast.toModel(),
        unplayedCount,
        latestEpisodeAt?.toInstant(),
        bookProgress =
            if (podcast.kind == app.podstash.core.model.PodcastKind.AUDIOBOOK) {
                BookProgress(episodeCount, episodeCount - unplayedCount, totalMs, listenedMs)
            } else {
                null
            },
    )

fun SkipSegmentEntity.toModel() = SkipSegment(episodeId, startMs, endMs, kind, source)

fun ListeningSession.toEntity(now: Long) =
    ListeningSessionEntity(
        id,
        episodeId,
        podcastId,
        podcastTitle,
        episodeTitle,
        startedAt.toEpochMilli(),
        endedAt.toEpochMilli(),
        listenedMs,
        contentMs,
        savedBySpeedMs,
        savedBySilenceMs,
        skippedMs,
        autoSkippedMs,
        now,
        audiobook,
    )

fun ListeningSessionEntity.toModel() =
    ListeningSession(
        id,
        episodeId,
        podcastId,
        podcastTitle,
        episodeTitle,
        startedAt.toInstant(),
        endedAt.toInstant(),
        listenedMs,
        contentMs,
        savedBySpeedMs,
        savedBySilenceMs,
        skippedMs,
        autoSkippedMs,
        audiobook,
    )

fun ListeningDayEntity.toModel() =
    ListeningDay(
        LocalDate.parse(date),
        listenedMs,
        contentMs,
        savedBySpeedMs,
        savedBySilenceMs,
        skippedMs,
        autoSkippedMs,
        sessionCount,
        audiobookListenedMs,
    )

fun ListeningDay.toEntity(now: Long) =
    ListeningDayEntity(
        date.toString(),
        listenedMs,
        contentMs,
        savedBySpeedMs,
        savedBySilenceMs,
        skippedMs,
        autoSkippedMs,
        sessionCount,
        now,
        audiobookListenedMs,
    )

fun ImportedStatsEntity.toModel() =
    ImportedStats(source, LocalDate.parse(asOf), listenedMs, skippedMs, savedBySpeedMs, savedBySilenceMs, autoSkippedMs)

fun ImportedStats.toEntity(now: Long) =
    ImportedStatsEntity(source, asOf.toString(), listenedMs, skippedMs, savedBySpeedMs, savedBySilenceMs, autoSkippedMs, now)
