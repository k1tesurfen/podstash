package app.podstash.core.model

/** ARCHITECTURE.md §4.1. Played = finished or marked played; the file is deleted but the row is kept. */
enum class PlayState { NEW, IN_PROGRESS, PLAYED }

/** [LOCAL]: an audiobook chapter copied into podstash's storage. Kept when played; deleted with the book. */
enum class DownloadState { NONE, QUEUED, DOWNLOADING, DOWNLOADED, FAILED, LOCAL }

/** A feed podcast, or a local audiobook stored in the same tables (design/AUDIOBOOKS.md, schema v3). */
enum class PodcastKind { PODCAST, AUDIOBOOK }

/** ARCHITECTURE.md §4.2: where new episodes of a podcast land in Up Next. */
enum class AutoQueueMode { TOP, BOTTOM, OFF }

/** Trim-silence level; the effects sheet shows Mild / Medium / Mad Max. */
enum class TrimSilence { OFF, MILD, MEDIUM, MAX }

/** What auto-queue does when Up Next is at its limit (Settings → Auto add to Up Next). */
enum class QueueLimitAction { STOP, ONLY_TOP }

/** Which Apple store Discover's Trending and Categories come from (design/FLOWS.md §6.1). [code] is the store in URLs. */
enum class ChartStore(
    val code: String,
) {
    US("us"),
    DE("de"),
}

enum class LibrarySort { MANUAL, NAME, LATEST_EPISODE }

/** Library grid size. There is deliberately no list layout (design round 2). */
enum class LibraryLayout { LARGE, SMALL }

/** v2 ad detection fills these; v1 already honours them during playback (ARCHITECTURE.md §8). */
enum class SkipSegmentKind { AD, INTRO, OUTRO, OTHER }

enum class SkipSegmentSource { SERVER, FEED, MANUAL }

/** Episode order on a podcast page, remembered per podcast (podcast page ⋮ → Sort episodes). */
enum class EpisodeSort { NEWEST, OLDEST, TITLE_AZ, TITLE_ZA, SHORTEST, LONGEST }

/** Sections on a podcast page, remembered per podcast (podcast page ⋮ → Group episodes). */
enum class EpisodeGroup { NONE, DOWNLOADED, UNPLAYED }
