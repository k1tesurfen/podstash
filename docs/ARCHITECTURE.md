# podstash — Architecture & Stack

Status: agreed 2026-12-06. This document is the source of truth for technical decisions.
Change it deliberately (and note why) rather than drifting away from it in code.

## 1. Product summary

A personal, Android-only podcast player, built to the architect's exact taste.
The architect makes the decisions; an AI agent implements everything.

**Core idea:** subscribe to free RSS feeds → new episodes download automatically →
they land in the queue according to per-podcast rules → play with silence trimming
and speed adjustment → once played, the file is deleted and the episode stays
marked as played.

### Goals (v1)
- Look and feel exactly like the agreed HTML design prototype (`/design`). **Nothing Material, nothing "Android-y".**
- Reliable background feed refresh and auto-download.
- High-quality playback effects: speed, trim silence (Mild / Medium / Max), volume boost.
- Fast "clear the pile" workflow from the lock screen (see §4.4).

### Non-goals (v1)
- No backend / server, no account, no cloud backup.
- No Chromecast, no home-screen widget.
- No previous/next-episode buttons anywhere (deliberate).
- No Android Auto and no Wear OS app yet, but the architecture is prepared for both (§8).
- No paid / private feeds.
- No playlists (the Up Next queue is the only list), no folders, no starring, no bookmarks, no sharing,
  no new-episode notifications, no personalised recommendations (design review round 1, see `design/DECISIONS.md`).
  Discover shows Apple's public charts (Trending, Categories) since 2026-12-10, the same for everyone.

## 2. Devices & SDK levels

| | |
|---|---|
| Phone | Nothing Phone 3, Nothing OS 5 (Android 17) |
| Watch (future) | OnePlus Watch 2R (Wear OS) |
| `minSdk` | 33 (Android 13) for all modules, so `:core:*` can be reused on Wear OS |
| `targetSdk` / `compileSdk` | latest stable |

## 3. Stack

| Layer | Choice | Notes |
|---|---|---|
| Language | **Kotlin** (latest stable) | Coroutines + Flow for all async work |
| Build | **Gradle, Kotlin DSL**, version catalog (`gradle/libs.versions.toml`), convention plugins in `build-logic/` | All versions pinned in the catalog. CI must be green from the first commit |
| UI | **Jetpack Compose without Material**: `compose.foundation`, `compose.ui`, `compose.animation` only | `androidx.compose.material*` is **forbidden** in every module, enforced by a build check (dependency guard) |
| Design system | `:core:designsystem`: our own theme (colors, type, shapes, spacing, motion) via `CompositionLocal`s plus our own components (buttons, toggles, segmented controls, sheets, sliders, tabs) | Tokens are generated or transcribed from `design/tokens` (§6) |
| Navigation | Navigation 3 (Compose) | Fully custom transitions |
| Playback | **AndroidX Media3**: ExoPlayer + **`MediaLibraryService`** + `MediaSession` | `MediaLibraryService` (not `MediaSessionService`) so Android Auto browsing can be added later |
| Silence trimming | Custom Media3 `AudioProcessor`, based on Media3's `SilenceSkippingAudioProcessor`, with three tuned presets | Counts the time saved for stats |
| Speed | Media3 `PlaybackParameters` (Sonic, keeps pitch) | 0.5x–3.0x in 0.1 steps |
| Volume boost | `LoudnessEnhancer` attached to the audio session, or a small compressor `AudioProcessor` | Decide during implementation based on how it sounds |
| Persistence | **Room** (SQLite) for domain data; **DataStore (Preferences)** for global settings | Schema exported to `schemas/`, migrations tested |
| Networking | **OkHttp** | Conditional GET (ETag / Last-Modified) for feeds |
| Feed parsing | Our own streaming parser on `XmlPullParser` (RSS 2.0, iTunes namespace, Podcasting 2.0 tags where useful, OPML) | Full control over edge cases and our custom OPML attribute (§4.6) |
| Serialization | kotlinx.serialization | iTunes Search API responses, OPML extras |
| Discovery | **iTunes Search API** + **Apple podcast charts** (free, no key) | Search; Trending and Categories from Apple's public charts (US or DE store), no personalised recommendations |
| Images | **Coil 3** | Disk cache for cover art |
| Background work | **WorkManager** | Periodic feed refresh, downloads, cleanup |
| DI | **Hilt** | |
| Testing | JUnit 5 / JUnit 4 (Robolectric), **Turbine**, **Robolectric**, **Roborazzi** screenshot tests, Room migration tests | Screenshot tests are mandatory for every screen and design-system component |
| Static analysis | ktlint (formatting), detekt, Android Lint | Run in CI |
| CI / CD | **GitHub Actions** + **Gradle Play Publisher** → **Google Play internal testing track** | A tagged commit leads to a signed `.aab` uploaded to the internal track |
| Signing | Play App Signing; upload key stored as a GitHub Actions secret | Never committed |

### Tooling workflow
- The agent works entirely from the CLI: `./gradlew` (build, test, screenshots), `adb` over Wireless Debugging to the real phone (`install`, `logcat`, `screencap`, `uiautomator dump`, `dumpsys media_session`, `dumpsys jobscheduler`), and a headless emulator when no phone is connected.
- Android Studio is installed for the SDK/emulator/JDK and used for what it does best: Profiler (memory, battery), the interactive debugger for hard bugs, and Compose previews.

## 4. Behaviour (domain rules)

### 4.1 Episode lifecycle

```mermaid
stateDiagram-v2
    [*] --> Discovered: feed refresh
    Discovered --> Played: older than import cutoff (§4.6)
    Discovered --> New
    New --> Queued: auto-queue rule (§4.2)
    New --> Downloaded: auto-download
    Queued --> Downloaded: auto-download
    Downloaded --> InProgress: playback starts
    InProgress --> Played: finished (§4.4) / marked played
    New --> Played: marked played
    Played --> [*]: file deleted, removed from queue, state kept
```

- **Played** means: playback state `PLAYED`, removed from the queue, local file deleted, metadata kept forever (so it never shows up as new again).
- Marking an episode as unplayed is allowed. It re-downloads on demand.
- "Mark this and all older as played" is available on any episode.

### 4.2 Auto-queue
Per podcast, one of:
- `TOP`: new episodes are inserted at the top of the queue (they play next). Example: daily news.
- `BOTTOM`: new episodes are appended to the end of the queue.
- `OFF`: not queued automatically.

Several new episodes from one refresh are inserted in release order (oldest first).

### 4.3 Settings precedence
Every playback setting has a **global default** and an optional **per-podcast override**
(the "All podcasts / This podcast" switch):
speed, trim-silence level (off / mild / medium / max), volume boost, skip-back seconds,
skip-forward seconds, auto-download on/off.
Resolution: `podcast override ?: global default`.

**Auto skipping (per podcast only, v1):** skip the first *X* seconds (intro) and the last *Y* seconds (outro).
- Intro: playback of a fresh episode starts at *X*.
- Outro: reaching `duration − Y` counts as finished (§4.4).
- Both are recorded as `autoSkippedMs` for the stats.

**Global-only playback behaviours (Settings → General, design round 2):**
- Rewind on resume: after a pause, resume a few seconds earlier (longer pause → bigger rewind, capped).
- Autoplay: when Up Next is empty, continue with the newest unplayed episode of the same podcast.
- Remaining time can be shown adjusted for speed and the outro skip.
- Keep screen awake while the player is visible; optionally open the full player when playback starts.
- Sleep timer: minutes or end of episode; auto restart when resuming within 5 min; shake to restart.
- Streaming: episodes that aren't downloaded can be streamed (optional warning on metered networks).

### 4.4 Finishing an episode
- An episode counts as finished when playback ends **or** the position is moved to within the
  last *N* seconds (default 10 s, configurable) and stays there, or playback continues from there.
  This makes "drag the lock-screen scrubber to the end" work as a quick skip.
- On finish: mark played → remove from queue → delete file → start the next queue item automatically.

### 4.5 System media controls (lock screen / notification shade)
Exposed through the Media3 `MediaSession` with custom command buttons:
- skip back / skip forward (per-podcast seconds) in the slots where previous/next normally go,
- play/pause, seekable scrubber.
- **No** previous/next-episode commands, no speed or star actions.
- The OS owns the card's layout (play/pause always takes the large slot); the app only chooses the actions.

### 4.6 Import (OPML)
- Import OPML exported from Pocket Casts (or any app).
- Optional custom attribute per podcast to set the played cutoff:

  ```xml
  <opml xmlns:podstash="https://podstash.app/ns/1.0" version="2.0">
    <body>
      <outline type="rss" text="More or Less" xmlUrl="https://…"
               podstash:playedThrough="2026-11-30" />
      <!-- or: podstash:playedThroughTitle="Episode title" -->
    </body>
  </opml>
  ```

  Episodes released on or before the cutoff are marked played; newer ones stay unplayed.
- The same cutoff can be set in the app per podcast after import.
- Other apps ignore the unknown attribute, so the file stays valid OPML.

### 4.7 Feed refresh & downloads
- Periodic refresh via WorkManager (default every 1 h; 15 min is the platform minimum) plus pull-to-refresh.
- Conditional GET; parse only changed feeds.
- Auto-download of new episodes (global switch + per-podcast switch), with configurable "unmetered network only" and "enough free storage" constraints.
- Auto-queue has a global limit (default 100); at the limit either stop adding or only add `TOP` podcasts.
- Downloads use a long-running foreground worker with a progress notification.
- Watch out for OEM background restrictions on Nothing OS; verify on the real device.

### 4.8 Unsubscribing
Unsubscribing deletes every downloaded file of that podcast, removes its episodes from the queue and
forgets the feed. Listening history stays in the stats tables so yearly totals stay correct.

### 4.9 Statistics
Statistics are a first-class feature (architect's priority). They can't be reconstructed afterwards,
so **listening events are logged from the first release**:
- total time listened, per day (activity heatmap), per podcast,
- time saved by: manual skipping, variable speed, trim silence, auto skipping (intro/outro),
- a yearly review ("Playback"-style) generated from the event log (planned for v1.x).

### 4.10 Appearance
- Three themes: `DARK` (default), `EXTRA_DARK` (true black for AMOLED), `LIGHT`. Explicit choice; no "follow system".
- Accent colour from a curated enum (`SKY`, `TEAL`, `GREEN`, `AMBER`, `ORANGE`, `PINK`, `VIOLET`).
  Each accent has a dark-theme and a light-theme shade, all verified for WCAG AA contrast (4.5:1);
  there is no free colour picker, so contrast can't break.
- `:core:designsystem` exposes the tokens from `design/prototype/tokens.css` (`[data-theme]` / `[data-accent]` blocks)
  as one `PodstashColors` instance per theme × accent. Derived colours (toggle, selection, muted accent, heatmap levels)
  are computed from the accent, never hard-coded.
- A Roborazzi screenshot test runs every screen in all three themes.
- Stored in DataStore; applied instantly without restarting the app.

## 5. Module layout

```
:app                    Phone UI (screens, navigation), Hilt entry point
:core:model             Pure Kotlin domain models & rules (no Android deps)
:core:data              Room DB, DataStore, repositories, WorkManager workers
:core:feed              OkHttp client, RSS/OPML parsing, iTunes Search
:core:playback          MediaLibraryService, ExoPlayer setup, audio processors, queue/finish logic
:core:designsystem      Theme, tokens, custom components (no Material)
:core:testing           Fakes, test fixtures, sample feeds
build-logic/            Gradle convention plugins
design/                 HTML prototype, tokens, flow spec (FLOWS.md, written during implementation), review tool
```

Later: `:wear` (Compose for Wear OS, standalone), and optionally `server/` (home lab).

### Data model (initial sketch)

| Entity | Key fields |
|---|---|
| `Podcast` | `id`, `feedUrl`, `title`, `author`, `artworkUrl`, `description`, `websiteUrl`, `etag`, `lastModified`, `lastRefreshedAt`, `autoQueueMode`, `autoDownload`, `introSkipMs`, `outroSkipMs`, `playedThroughCutoff`, nullable per-podcast overrides (§4.3: speed, trim level, boost, skip back/forward) |
| `Episode` | `id` (stable: hash of `feedUrl` + `guid`), `podcastId`, `guid`, `title`, `publishedAt`, `durationMs`, `audioUrl`, `mimeType`, `sizeBytes`, `description`, `chaptersUrl`, `playState` (NEW / IN_PROGRESS / PLAYED), `positionMs`, `downloadState`, `localPath`, `playedAt`, `updatedAt` |
| `QueueEntry` | `episodeId`, `position` |
| `SkipSegment` | `episodeId`, `startMs`, `endMs`, `kind` (e.g. AD), `source`. **Table exists in v1, filled in v2** |
| `ListeningSession` | `id`, `episodeId`, `podcastId`, `startedAt`, `endedAt`, `listenedMs` (wall-clock), `contentMs` (audio covered), `savedBySpeedMs`, `savedBySilenceMs`, `skippedMs`, `autoSkippedMs`. The raw event log every stat and the yearly review is derived from |
| `ListeningDay` | `date`, aggregated totals (cached rollup of `ListeningSession` for fast heatmap / stats screens) |

Every mutable row carries `updatedAt` so a future sync (watch / home-lab server) can merge state.

## 6. Design workflow

1. **HTML/CSS prototype** in `design/prototype/`: clickable, phone-sized, the visual source of truth.
2. **Review tool** (`design/server.py`): the architect clicks elements in the browser to remove
   or comment on them. Decisions are written to `design/feedback/feedback.json` (+ `feedback.md`),
   which the agent reads and applies. See `design/README.md`.
3. **Tokens** (`design/prototype/tokens.css`): colors, type scale, spacing, radii, motion.
   Mirrored 1:1 into `:core:designsystem`.
4. **Flow spec** (`design/FLOWS.md`): behaviour the mock-up can't show (gestures, empty and error states, transitions).
5. **Translation to Compose**, verified with Roborazzi screenshots that are compared against the prototype.

## 7. Quality gates
- CI: build, unit tests, Robolectric tests, screenshot verification, ktlint, detekt, Lint, dependency guard (no Material).
- Every new screen or component ships with screenshot tests.
- Domain rules (§4) are covered by plain JVM unit tests in `:core:model` / `:core:data`.

## 8. Prepared for later (v2+)

| Feature | What v1 does to prepare |
|---|---|
| **Ad skipping** (home-lab server: Whisper transcription + LLM ad detection) | `SkipSegment` table; the player already honours skip segments |
| **Android Auto** | `MediaLibraryService` with a browsable tree (queue, podcasts) |
| **Wear OS standalone app** | `:core:*` modules free of phone UI, `minSdk` 33 |
| **Phone ↔ watch sync** (likely via the home-lab server on the Tailnet) | Stable episode IDs, `updatedAt` on every mutable row |
| **Optional "keep only newest unplayed" rule for news podcasts** | Auto-queue rules live in one place in `:core:model` |
| **Yearly review ("Playback"-style)** | `ListeningSession` event log from day one |
| **Audiobooks (local files)** | Done (schema v3), see `design/AUDIOBOOKS.md` and §9. They replace the planned *Files* feature (2026-12-10) |
| **Music from the home NAS** (own tab, streamed or downloaded) | Idea for v3 or later, nothing prepared yet |

## 9. Implementation notes (deviations and pinned choices)

Decisions made while implementing, with the reason. Versions live in `gradle/libs.versions.toml`.

| Date | Decision | Why |
|---|---|---|
| 2026-12-06 | Kotlin **2.4.21**, not 2.5.0 | Hilt 2.61 can only read Kotlin metadata up to 2.4. Bump when Hilt supports 2.5 |
| 2026-12-06 | `compileSdk` **37.2** (minor SDK), `targetSdk` 37 | The Dec 2026 AndroidX/Compose releases require compiling against 37.1+ |
| 2026-12-06 | detekt **1.23.8** with its own Kotlin pinned to 2.0.21 | detekt 2.x is still alpha. 1.23 is the latest stable and runs isolated from the project's Kotlin |
| 2026-12-06 | No `compose-ui-tooling` (Android Studio previews) | It depends on `material3`, which the guard forbids. Previews aren't used; screenshot tests replace them |
| 2026-12-06 | `ksp.incremental=false` | KSP 2.3.15 + Kotlin 2.4 fail on incremental builds ("Number of loaded files in snapshots differs"). The project is small; full KSP runs are fast |
| 2026-12-06 | Application ID `app.podstash` (debug builds: `app.podstash.debug`) | Matches the OPML namespace domain. Final once uploaded to Play (M6) |
| 2026-12-06 | No-Material guard is a Gradle task (`checkNoMaterial`) wired into `preBuild` | Inspects the *resolved* graph, so BOM constraints don't trip it but any real artifact does |
| 2026-12-06 | JDK **21** for building and testing (bytecode target stays 17) | Robolectric needs Java 21 to run Android 16/17 sandboxes |
| 2026-12-06 | Back catalogue of a new subscription is never auto-queued or auto-downloaded | Only episodes that appear in later refreshes are "new releases". Otherwise subscribing to a show with 500 episodes would flood Up Next |
| 2026-12-06 | New episodes only count as releases if published within 7 days before the previous refresh | Protects Up Next when a publisher re-publishes the archive under new guids |
| 2026-12-06 | Downloads: one sequential worker, resumable `.part` files with HTTP Range; foreground notification is best effort | Android may refuse foreground services started from the background. Normal work + resume is robust either way |
| 2026-12-06 | No `POST_NOTIFICATIONS` permission requested | The architect wants no notifications. The media notification is exempt; the download progress notice simply stays hidden |
| 2026-12-06 | Debug builds have an adb command receiver (`subscribe`, `refresh`, `download`) | Lets background work be tested on the phone independently of the UI. Not in release builds |
| 2026-12-06 | Effects sheet scope: "This podcast" copies the global effects into the podcast; "All podcasts" removes the podcast's own effects | Same as Pocket Casts; the scope switch shows whether a podcast has its own effects |
| 2026-12-06 | Rewind on resume: none < 10 s pause, 3 s < 1 min, 10 s < 10 min, 20 s < 1 h, else 30 s | "Longer pause, bigger rewind, capped" (§4.3) made concrete |
| 2026-12-06 | ExoPlayer holds only the current episode; Up Next stays in the database | No previous/next semantics to fight, the queue has one source of truth, finishing = mark played + load the next queue item |
| 2026-12-06 | Trim silence: one Media3 `SilenceSkippingAudioProcessor` per preset behind a switching processor, custom `AudioProcessorChain` (trim → Sonic) | Media3's processor fixes its tuning at construction. Presets: Mild keeps pauses < 400 ms and 40 % of longer ones; Medium 250 ms / 20 %; Mad Max 120 ms / 5 %. Tests confirm Mild < Medium < Mad Max |
| 2026-12-06 | Volume boost: `LoudnessEnhancer` at +8 dB on the player's audio session | Simplest, no extra processing in the pipeline. To be judged by ear on the phone |
| 2026-12-06 | Lock screen: custom skip back/forward buttons in the back/forward slots; previous/next/seek-back/seek-forward/speed commands removed from the session | Verified with `dumpsys media_session`: no SKIP_TO_PREVIOUS/NEXT actions. Media3 only ships numbered icons for 5/10/15/30 s, so 45 s shows a plain skip-forward icon |
| 2026-12-06 | Headphone/Bluetooth previous/next → skip back/forward (`onMediaButtonEvent`) | Verified on the emulator with `cmd media_session dispatch next/previous` |
| 2026-12-06 | Auto-advance doesn't stream on a metered network when "Warn on mobile data" is on; the next episode loads paused and is queued for download | The warning can't be asked from the lock screen |
| 2026-12-06 | Durations come from the player once loaded, not from the feed | Feeds with dynamic ad insertion report wrong durations (seen: 20:18 in the feed, 24:12 actual) |
| 2026-12-06 | A listening session is closed on pause/finish/episode switch and every 10 min of playback; buffering after a seek doesn't split it | Stats survive a crash with at most 10 min lost; skips while paused are logged too |
| 2026-12-06 | Cleartext (http) traffic allowed app-wide | Real feeds serve artwork and audio over http (BBC, Hardcore History). Blocking it broke covers on the phone |
| 2026-12-06 | Import cutoff title matching ignores case, whitespace and typographic quotes/dashes | Feeds write ’ and – where people type ' and - (two of the architect's markings failed otherwise) |
| 2026-12-06 | Schema v2 (Room auto-migration, tested): `podcast.lastRefreshError`, table `imported_stats` | Library hint for failed refreshes; lifetime stats imported from Pocket Casts |
| 2026-12-06 | Imported stats are only totals (`<podstash:stats …/>` in the OPML head, ISO-8601 durations), one baseline per source, added to every total but never to the heatmap | Pocket Casts has no per-day export. Re-importing replaces instead of doubling |
| 2026-12-06 | OPML export marks each podcast with its newest played episode and writes the lifetime totals | Moving to another install (debug → Play build) is export + import, nothing is lost but the heatmap history |
| 2026-12-06 | Schema v3 (Room auto-migration, tested with v2 data): `podcast.kind/narrator/series/seriesNumber/year`, `episode.chapterNumber`, `listening_session.audiobook`, `listening_day.audiobookListenedMs` | Audiobooks share the podcast tables (design/AUDIOBOOKS.md). Every existing row becomes `kind = PODCAST` |
| 2026-12-06 | A book's `feedUrl` is the placeholder `podstash-audiobook:<id>`; chapters are `DownloadState.LOCAL` files in `files/audiobooks/<id>/` | Keeps `feedUrl` unique and non-null. A separate folder and state mean *Delete all downloads*, the orphan cleanup and *Remove download* never touch books; refresh and OPML export skip them |
| 2026-12-06 | Own ID3v2 reader (2.2–2.4) for MP3 tags; m4a/m4b/ogg/opus/flac via `MediaMetadataRetriever` | `MediaMetadataRetriever` can't read the comment tag (→ description). Pure Kotlin, so it is unit-tested |
| 2026-12-06 | Chapter order: (disc, track) when every file has a distinct one, else natural file-name order | The spec's "track tag" plus the disc number, so CD rips whose tracks restart per disc stay in order |
| 2026-12-06 | Import copies only the audio files and the chosen cover; it runs app-wide and holds the folder permission only while copying | A book folder can contain other files (e.g. a `feed.xml` with private URLs). Leaving Discover doesn't cancel a long copy |
| 2026-12-06 | After a book's last chapter only Up Next continues: no same-podcast autoplay for books. The next chapter plays even if it was played before | Autoplay would pick a skipped chapter out of order; "a book always continues with its next chapter" |
| 2026-12-06 | Library: drag & drop reorders within a section (podcasts / audiobooks); *Latest* sorts books by when they were added; *Name* uses natural order | Books have no release dates. The grid drag now works on item keys, which also fixed an off-by-one with the top bar |
| 2026-12-06 | Stats: imported totals count as podcasts; Profile's *Podcasts* number excludes books | Pocket Casts history has no audiobooks |
| 2026-12-10 | Schema v4 (Room auto-migration, tested with v3 data): `podcast.episodeSort` (default `NEWEST`), `podcast.episodeGroup` (default `NONE`) | Podcast page ⋮ menu remembers sort and grouping per podcast (design/FLOWS.md §10). Sorting/grouping is pure (`EpisodeOrder` in `:core:model`) |
| 2026-12-10 | Discover charts: top per store from `itunes.apple.com/<store>/rss/toppodcasts/limit=25/json` (fallback `rss.marketingtools.apple.com/api/v2/<store>/podcasts/top/25`, which sometimes takes 30 s or answers HTTP 502), top per category from `itunes.apple.com/<store>/rss/toppodcasts/limit=50/genre=<id>/json`, feed URLs via one batched `itunes.apple.com/lookup`; store US or DE in settings (`discover.chartStore`, default US) | Architect's request (design/FLOWS.md §6.1). Free, no key, no tracking; charts are cached app-wide for an hour (Discover is rebuilt on every tab switch), chart calls time out after 15 s, a tap on the error retries. Tapping a chart podcast opens a preview (description read from its feed) instead of following right away |
| 2026-12-10 | Screenshot tests are split into two classes per theme (`…ScreensTest`, `…MoreScreensTest`) | Robolectric's native renderer returned an empty frame for one screen depending on which test ran first in the JVM; JUnit's order is hash-based and the Robolectric runner ignores `@FixMethodOrder` |
