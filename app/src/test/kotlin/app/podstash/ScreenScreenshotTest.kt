package app.podstash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.component.BottomNav
import app.podstash.core.designsystem.component.MiniPlayer
import app.podstash.core.designsystem.component.NavItem
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.SheetPanel
import app.podstash.core.designsystem.component.SheetStyle
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.model.Episode
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.LibraryLayout
import app.podstash.core.model.ThemeMode
import app.podstash.core.model.TrimSilence
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.SheetHostState
import app.podstash.ui.discover.DiscoverContent
import app.podstash.ui.discover.DiscoverState
import app.podstash.ui.library.LibraryContent
import app.podstash.ui.library.LibraryState
import app.podstash.ui.nav.Tab
import app.podstash.ui.player.EffectsSheet
import app.podstash.ui.player.PlayerActions
import app.podstash.ui.player.PlayerMenu
import app.podstash.ui.player.PlayerScreen
import app.podstash.ui.player.SleepSheet
import app.podstash.ui.podcast.PodcastActions
import app.podstash.ui.podcast.PodcastContent
import app.podstash.ui.podcast.PodcastState
import app.podstash.ui.profile.DownloadsContent
import app.podstash.ui.profile.ProfileContent
import app.podstash.ui.profile.StatsContent
import app.podstash.ui.settings.AboutPage
import app.podstash.ui.settings.AppearancePage
import app.podstash.ui.settings.AutoDownloadPage
import app.podstash.ui.settings.AutoQueuePage
import app.podstash.ui.settings.GeneralPage
import app.podstash.ui.settings.OpmlPageContent
import app.podstash.ui.settings.PodcastSettingsContent
import app.podstash.ui.settings.SettingsScreen
import app.podstash.ui.settings.SettingsState
import app.podstash.ui.settings.StoragePage
import app.podstash.ui.upnext.UpNextContent
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every screen and sheet of the prototype, in all three themes (ARCHITECTURE.md §4.10, §7), rendered on the
 * prototype's 412 × 892 dp phone at 2×. Images: app/src/test/screenshots.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [37], qualifiers = "w412dp-h892dp-xhdpi")
abstract class ScreenScreenshotBase(
    protected val theme: ThemeMode,
) {
    protected val f = ScreenFixtures
    protected val settings = GlobalSettings()
    protected val settingsState = SettingsState(settings, f.library, downloadedCount = 34, downloadedBytes = 2_100_000_000)

    protected fun snap(
        name: String,
        tab: Tab? = null,
        content: @Composable () -> Unit,
    ) {
        captureRoboImage(
            filePath = "src/test/screenshots/${name}_${theme.name.lowercase()}.png",
            roborazziOptions = RoborazziOptions(compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.005f)),
        ) {
            PodstashTheme(theme) {
                CompositionLocalProvider(
                    LocalSheetHost provides SheetHostState(),
                    LocalArtHue provides (f.nowPlaying.item?.artHue ?: 200f),
                    LocalChromePadding provides PaddingValues(bottom = if (tab != null) 64.dp + 8.dp + 68.dp + 24.dp else 24.dp),
                ) {
                    Box(Modifier.size(412.dp, 892.dp).background(PodstashTheme.colors.bg)) {
                        Column(Modifier.fillMaxSize()) { content() }
                        if (tab != null) Chrome(tab, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }

    protected val podcastState: PodcastState
        get() {
            // first episode playing (in Up Next, progress ring), second started earlier and queued
            val eps =
                f.episodes().mapIndexed { i, e ->
                    when (i) {
                        0 -> e.copy(playState = app.podstash.core.model.PlayState.IN_PROGRESS, positionMs = e.durationMs / 3)
                        1 -> e.copy(playState = app.podstash.core.model.PlayState.IN_PROGRESS, positionMs = e.durationMs * 3 / 4)
                        else -> e
                    }
                }
            return PodcastState(
                f.podcasts[0],
                eps,
                eps.filter {
                    !it.isPlayed
                },
                eps.count { it.isPlayed },
                nextEpisodeHint = "Next episode Wednesday",
                playingId = eps[0].id,
                playing = true,
                queued = setOf(eps[0].id, eps[1].id),
            ).let { it.copy(sections = listOf(app.podstash.core.model.EpisodeOrder.Section(null, it.visible))) }
        }

    /** Trending / category chart built from the fixture podcasts (no artwork URLs: tinted placeholders). */
    protected val chartsFixture: app.podstash.ui.discover.ChartsState
        get() =
            app.podstash.ui.discover.ChartsState(
                podcasts =
                    f.podcasts.mapIndexed { i, p ->
                        app.podstash.core.feed.ChartPodcast((1000 + i).toString(), p.title, p.author, null, p.category, p.feedUrl)
                    },
            )

    @Composable
    protected fun Chrome(
        tab: Tab,
        modifier: Modifier,
    ) {
        Column(modifier) {
            val n = f.nowPlaying
            MiniPlayer(n.item!!.podcastTitle, n.item!!.artHue!!, false, 0.31f, f.queue.size, {}, {}, {}, {}, {})
            BottomNav(
                listOf(
                    NavItem(Tab.LIBRARY, PsIcon.Grid, "Podcasts"),
                    NavItem(Tab.DISCOVER, PsIcon.Search, "Discover"),
                    NavItem(Tab.UP_NEXT, PsIcon.UpNext, "Up Next"),
                    NavItem(Tab.PROFILE, PsIcon.User, "Profile"),
                ),
                tab,
                {},
            )
        }
    }
}

/** Podcasts tab and player. Split from [MoreScreensScreenshotTest] so each JVM renders fewer frames (see the Roborazzi plugin). */
abstract class ScreenScreenshotTest(
    theme: ThemeMode,
) : ScreenScreenshotBase(theme) {
    // ---- Podcasts tab

    @Test fun library() =
        snap("screen_library", Tab.LIBRARY) {
            LibraryContent(LibraryState(f.library, loaded = true), false, {}, {}, {}, {}, {})
        }

    @Test fun libraryLargeGrid() =
        snap("screen_library_large", Tab.LIBRARY) {
            LibraryContent(LibraryState(f.library, loaded = true, layout = LibraryLayout.LARGE), false, {}, {}, {}, {}, {})
        }

    @Test fun libraryRefreshErrors() =
        snap("screen_library_refresh_errors", Tab.LIBRARY) {
            val items =
                f.library.mapIndexed { i, item ->
                    if (i <
                        2
                    ) {
                        item.copy(podcast = item.podcast.copy(lastRefreshError = "HTTP 404"))
                    } else {
                        item
                    }
                }
            LibraryContent(LibraryState(items, loaded = true), false, {}, {}, {}, {}, {})
        }

    @Test fun libraryEmpty() =
        snap("screen_library_empty", Tab.LIBRARY) {
            LibraryContent(LibraryState(emptyList(), loaded = true), false, {}, {}, {}, {}, {})
        }

    @Test fun libraryWithAudiobooks() =
        snap("screen_library_audiobooks", Tab.LIBRARY) {
            LibraryContent(LibraryState(f.library.take(8), f.bookLibrary, loaded = true), false, {}, {}, {}, {}, {})
        }

    private fun bookState(
        played: Int,
        position: Long = 0,
    ): PodcastState {
        val ch = f.chapters("b1", played, position)
        return PodcastState(
            podcast = f.books[1],
            episodes = ch,
            chapters = ch,
            book = app.podstash.core.model.Audiobook.progress(ch),
            continueChapter = app.podstash.core.model.Audiobook.continueChapter(ch),
        )
    }

    @Test fun audiobook() =
        snap("screen_audiobook", Tab.LIBRARY) {
            app.podstash.ui.podcast.AudiobookContent(bookState(3, 640_000), {}, {}, {}, onOpenChapter = {})
        }

    @Test fun audiobookNotStarted() =
        snap("screen_audiobook_new", Tab.LIBRARY) {
            app.podstash.ui.podcast.AudiobookContent(bookState(0), {}, {}, {}, onOpenChapter = {})
        }

    @Test fun audiobookFinished() =
        snap("screen_audiobook_finished", Tab.LIBRARY) {
            app.podstash.ui.podcast.AudiobookContent(bookState(13), {}, {}, {}, onOpenChapter = {})
        }

    @Test fun audiobookSettings() =
        snap("screen_audiobook_settings") {
            app.podstash.ui.settings.AudiobookSettingsContent(f.books[1], settings, {}, {}, {}, {})
        }

    @Test fun audiobookEffects() =
        snap("screen_audiobook_effects") {
            app.podstash.ui.settings.PodcastEffectsContent(f.books[1], settings, {}, {}, {})
        }

    @Test fun settingsAudiobooks() =
        snap("screen_settings_audiobooks", Tab.PROFILE) { app.podstash.ui.settings.AudiobooksPage(settings, {}, {}) }

    @Test fun sleepTimerChapter() =
        snap("sheet_sleep_chapter") {
            Box(Modifier.fillMaxSize()) {
                Player(0L)
                Box(Modifier.fillMaxSize().background(PodstashTheme.colors.scrim))
                SheetPanel(Modifier.align(Alignment.BottomCenter), SheetStyle.Tinted, "Sleep timer") {
                    SleepSheet(app.podstash.core.model.SleepTimer.Off, NoPlayerActions, audiobook = true) {}
                }
            }
        }

    @Test fun podcast() = snap("screen_podcast", Tab.LIBRARY) { PodcastContent(podcastState, {}, {}, {}, NoPodcastActions) }

    @Test fun podcastPlaying() =
        snap("screen_podcast_playing", Tab.LIBRARY) {
            PodcastContent(podcastState.copy(detailsExpanded = false), {}, {}, {}, NoPodcastActions)
        }

    @Test fun podcastMultiSelect() =
        snap("screen_podcast_select", Tab.LIBRARY) {
            val s = podcastState
            PodcastContent(s.copy(selection = setOf(s.visible.first().id), detailsExpanded = false), {}, {}, {}, NoPodcastActions)
        }

    @Test fun podcastSettings() =
        snap("screen_podcast_settings") {
            PodcastSettingsContent(f.podcasts[0], settings, {}, {}, {}, {}, {})
        }

    @Test fun podcastEffects() =
        snap("screen_podcast_effects") {
            app.podstash.ui.settings.PodcastEffectsContent(f.podcasts[2], settings, {}, {}, {})
        }

    @Test fun podcastEffectsDefaults() =
        snap("screen_podcast_effects_defaults") {
            app.podstash.ui.settings.PodcastEffectsContent(f.podcasts[0], settings, {}, {}, {})
        }

    // ---- player

    @Composable
    private fun Player(savedMs: Long) =
        PlayerScreen(remember { mutableStateOf(f.nowPlaying) }, f.queue.size, true, remember { mutableStateOf(savedMs) }, NoPlayerActions)

    @Test fun player() =
        snap("screen_player") {
            Player(39_805_000L)
        }

    @Test fun playerEffects() =
        snap("sheet_effects") {
            Box(Modifier.fillMaxSize()) {
                Player(39_805_000L)
                Box(Modifier.fillMaxSize().background(PodstashTheme.colors.scrim))
                SheetPanel(Modifier.align(Alignment.BottomCenter), SheetStyle.Tinted, "Playback Effects") {
                    EffectsSheet(f.nowPlaying, 39_805_000L, NoPlayerActions)
                }
            }
        }

    @Test fun playerMenu() =
        snap("sheet_player_menu") {
            Box(Modifier.fillMaxSize()) {
                Player(0L)
                Box(Modifier.fillMaxSize().background(PodstashTheme.colors.scrim))
                SheetPanel(Modifier.align(Alignment.BottomCenter), SheetStyle.Tinted, "Episode") { PlayerMenu(NoPlayerActions) {} }
            }
        }

    @Test fun sleepTimer() =
        snap("sheet_sleep") {
            Box(Modifier.fillMaxSize()) {
                Player(0L)
                Box(Modifier.fillMaxSize().background(PodstashTheme.colors.scrim))
                SheetPanel(Modifier.align(Alignment.BottomCenter), SheetStyle.Tinted, "Sleep timer") {
                    SleepSheet(app.podstash.core.model.SleepTimer.Off, NoPlayerActions) {}
                }
            }
        }
}

/** Up Next, Discover, Profile and settings. */
abstract class MoreScreensScreenshotTest(
    theme: ThemeMode,
) : ScreenScreenshotBase(theme) {
    @Test fun podcastGrouped() =
        snap("screen_podcast_grouped", Tab.LIBRARY) {
            val s = podcastState
            val all = s.episodes.mapIndexed { i, e -> if (i % 3 == 2) e.copy(playState = app.podstash.core.model.PlayState.PLAYED) else e }
            val sections =
                app.podstash.core.model.EpisodeOrder.arrange(
                    all,
                    app.podstash.core.model.EpisodeSort.OLDEST,
                    app.podstash.core.model.EpisodeGroup.UNPLAYED,
                )
            PodcastContent(
                s.copy(
                    episodes = all,
                    visible =
                        sections.flatMap {
                            it.episodes
                        },
                    sections = sections,
                    showPlayed = true,
                    detailsExpanded = false,
                ),
                {},
                {},
                {},
                NoPodcastActions,
            )
        }

    // ---- other tabs

    @Test fun upNext() =
        snap("screen_upnext", Tab.UP_NEXT) {
            // the second item was started earlier: thin progress bar
            val queue =
                f.queue.mapIndexed { i, q ->
                    if (i ==
                        1
                    ) {
                        q.copy(episode = q.episode.copy(positionMs = q.episode.durationMs / 2))
                    } else {
                        q
                    }
                }
            UpNextContent(f.nowPlaying, queue, {}, {}, {}, {})
        }

    @Test fun episode() =
        snap("screen_episode", Tab.LIBRARY) {
            val item = f.nowPlaying.item!!
            val notes =
                "<p>Three kingdoms, one peninsula and centuries of rivalry.</p>" +
                    "<p>Sign up at <a href=\"https://example.com/subscribe\">example.com/subscribe</a> for ad-free episodes.</p>"
            app.podstash.ui.podcast.EpisodeContent(
                app.podstash.ui.podcast.EpisodeState(
                    item.copy(episode = item.episode.copy(description = notes, sizeBytes = 74_000_000)),
                    queued = true,
                ),
                {},
                {},
                {},
                NoEpisodeActions,
            )
        }

    @Test fun upNextEmpty() = snap("screen_upnext_empty", Tab.UP_NEXT) { UpNextContent(f.nowPlaying, emptyList(), {}, {}, {}, {}) }

    @Test fun discoverLibraryFirst() =
        snap("screen_discover_library", Tab.DISCOVER) {
            // a search that matches a followed podcast: it is listed first, then the other iTunes results
            val q = f.podcasts[1].title.take(4)
            DiscoverContent(
                DiscoverState(
                    query = q,
                    results =
                        f.podcasts.take(5).map {
                            app.podstash.core.feed.SearchResult(it.title, it.author, it.feedUrl, null, it.category)
                        },
                    subscribed = setOf(f.podcasts[1].feedUrl),
                    library = listOf(f.podcasts[1]),
                ),
                q,
                {},
                null,
                {},
                {},
                {},
            )
        }

    @Test fun discoverBrowse() =
        snap("screen_discover_browse", Tab.DISCOVER) {
            DiscoverContent(DiscoverState(charts = chartsFixture), "", {}, null, {}, {}, {})
        }

    @Test fun category() =
        snap("screen_category", Tab.DISCOVER) {
            app.podstash.ui.discover.CategoryContent(
                "History",
                app.podstash.ui.discover.CategoryState(
                    podcasts = chartsFixture.podcasts,
                    subscribed = setOfNotNull(chartsFixture.podcasts!![1].feedUrl),
                ),
                {},
                {},
                {},
            )
        }

    @Test fun discover() =
        snap("screen_discover", Tab.DISCOVER) {
            DiscoverContent(
                DiscoverState(
                    query = "history",
                    results =
                        f.podcasts.take(5).map {
                            app.podstash.core.feed.SearchResult(it.title, it.author, it.feedUrl, null, it.category)
                        },
                    subscribed = setOf(f.podcasts[1].feedUrl),
                ),
                "history",
                {},
                null,
                {},
                {},
                {},
            )
        }

    @Test fun profile() = snap("screen_profile", Tab.PROFILE) { ProfileContent(f.stats, {}, {}, {}) }

    @Test fun stats() = snap("screen_stats", Tab.PROFILE) { StatsContent(f.stats, {}, f.today) }

    @Test fun statsWithImport() =
        snap("screen_stats_imported", Tab.PROFILE) {
            val imported =
                app.podstash.core.model.ImportedStats(
                    "Pocket Casts",
                    f.today,
                    listenedMs = (290L * 24 + 5) * 3_600_000,
                    skippedMs = (7L * 24 + 2) * 3_600_000,
                    savedBySpeedMs = (41L * 24 + 4) * 3_600_000,
                    savedBySilenceMs = (7L * 24 + 17) * 3_600_000,
                    autoSkippedMs = 26L * 3_600_000,
                )
            val days = f.stats.days.values.toList()
            StatsContent(
                f.stats.copy(
                    summary = app.podstash.core.model.StatsSummary.of(days, listOf(imported)),
                    imported = listOf(imported),
                ),
                {
                },
                f.today,
            )
        }

    @Test fun statsWithAudiobooks() =
        snap("screen_stats_audiobooks", Tab.PROFILE) {
            val days =
                f.stats.days.values.map { d -> if (d.date.dayOfMonth % 3 == 0) d.copy(audiobookListenedMs = d.listenedMs / 2) else d }
            StatsContent(f.stats.copy(summary = app.podstash.core.model.StatsSummary.of(days)), {}, f.today)
        }

    @Test fun discoverAddingAudiobook() =
        snap("screen_discover_adding", Tab.DISCOVER) {
            DiscoverContent(DiscoverState(charts = chartsFixture), "", {
            }, null, {}, {}, {}, bookProgress = "Adding 2 of 3 · Storm over Saltmarsh · 40 %")
        }

    @Test fun downloads() =
        snap("screen_downloads", Tab.PROFILE) {
            DownloadsContent(app.podstash.ui.profile.DownloadsState(f.queue, queued = setOf(f.queue[0].episode.id)), {
            }, {}, NoDownloadsActions)
        }

    @Test fun downloadsSelecting() =
        snap("screen_downloads_select", Tab.PROFILE) {
            val ids = f.queue.take(3).map { it.episode.id }.toSet()
            DownloadsContent(app.podstash.ui.profile.DownloadsState(f.queue, selection = ids), {}, {}, NoDownloadsActions)
        }

    // ---- settings

    @Test fun settings() = snap("screen_settings", Tab.PROFILE) { SettingsScreen({}, {}) }

    @Test fun settingsGeneral() = snap("screen_settings_general", Tab.PROFILE) { GeneralPage(settings, {}, {}) }

    @Test fun settingsAppearance() =
        snap("screen_settings_appearance", Tab.PROFILE) {
            AppearancePage(settings.copy(appearance = settings.appearance.copy(theme = theme)), {}, {})
        }

    @Test fun settingsStorage() = snap("screen_settings_storage", Tab.PROFILE) { StoragePage(settingsState, {}, {}, {}) }

    @Test fun settingsAutoDownload() = snap("screen_settings_autodownload", Tab.PROFILE) { AutoDownloadPage(settingsState, {}, {}) }

    @Test fun settingsAutoQueue() = snap("screen_settings_autoqueue", Tab.PROFILE) { AutoQueuePage(settingsState, {}, {}, {}) }

    @Test fun settingsOpml() = snap("screen_settings_opml", Tab.PROFILE) { OpmlPageContent(null, {}, {}, {}, {}) }

    @Test fun settingsAbout() = snap("screen_settings_about", Tab.PROFILE) { AboutPage {} }
}

private object NoPodcastActions : PodcastActions {
    override fun query(q: String) = Unit

    override fun toggleShowPlayed() = Unit

    override fun toggleDetails() = Unit

    override fun longPress(id: String) = Unit

    override fun toggleSelect(id: String) = Unit

    override fun exitSelection() = Unit

    override fun selectionPlayed() = Unit

    override fun selectionQueue() = Unit

    override fun selectionDownload() = Unit

    override fun selectionPlayNext() = Unit

    override fun selectRange(id: String) = Unit

    override fun selectionMenu() = Unit

    override fun subscribedTapped() = Unit

    override fun openEpisode(e: Episode) = Unit

    override fun episodeMenu() = Unit
}

private object NoPlayerActions : PlayerActions {
    override fun collapse() = Unit

    override fun openQueue() = Unit

    override fun togglePlay() = Unit

    override fun skipBack() = Unit

    override fun skipForward() = Unit

    override fun seekTo(ms: Long) = Unit

    override fun goToPodcast() = Unit

    override fun markPlayed() = Unit

    override fun removeDownload() = Unit

    override fun sleep(minutes: Int) = Unit

    override fun sleepEndOfEpisode() = Unit

    override fun sleepOff() = Unit

    override fun effectsScope(thisPodcast: Boolean) = Unit

    override fun speed(delta: Float) = Unit

    override fun trim(level: TrimSilence) = Unit

    override fun boost(on: Boolean) = Unit
}

/** One class per theme and half: each runs in its own JVM (see the Roborazzi convention plugin). */
class DarkScreensTest : ScreenScreenshotTest(ThemeMode.DARK)

class ExtraDarkScreensTest : ScreenScreenshotTest(ThemeMode.EXTRA_DARK)

class LightScreensTest : ScreenScreenshotTest(ThemeMode.LIGHT)

class DarkMoreScreensTest : MoreScreensScreenshotTest(ThemeMode.DARK)

class ExtraDarkMoreScreensTest : MoreScreensScreenshotTest(ThemeMode.EXTRA_DARK)

class LightMoreScreensTest : MoreScreensScreenshotTest(ThemeMode.LIGHT)

private object NoEpisodeActions : app.podstash.ui.podcast.EpisodeActions {
    override fun download() = Unit

    override fun upNext() = Unit

    override fun played() = Unit

    override fun thisAndOlder() = Unit
}

private object NoDownloadsActions : app.podstash.ui.profile.DownloadsActions {
    override fun open(id: String) = Unit

    override fun longPress(id: String) = Unit

    override fun exitSelection() = Unit

    override fun removeDownloads() = Unit

    override fun markPlayed() = Unit

    override fun playNext() = Unit

    override fun addToEnd() = Unit

    override fun selectionMenu() = Unit

    override fun menu() = Unit
}
