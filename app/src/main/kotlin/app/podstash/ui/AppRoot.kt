package app.podstash.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.podstash.core.designsystem.component.BottomNav
import app.podstash.core.designsystem.component.DangerButton
import app.podstash.core.designsystem.component.MiniPlayer
import app.podstash.core.designsystem.component.NavItem
import app.podstash.core.designsystem.component.OutlineButton
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.Toast
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.Motion
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.model.TrimSilence
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster
import app.podstash.ui.common.SheetHostState
import app.podstash.ui.common.SheetHostView
import app.podstash.ui.discover.DiscoverScreen
import app.podstash.ui.library.LibraryMenu
import app.podstash.ui.library.LibraryScreen
import app.podstash.ui.library.LibraryViewModel
import app.podstash.ui.nav.CategoryDest
import app.podstash.ui.nav.Destination
import app.podstash.ui.nav.DiscoverDest
import app.podstash.ui.nav.DownloadsDest
import app.podstash.ui.nav.EpisodeDest
import app.podstash.ui.nav.LibraryDest
import app.podstash.ui.nav.PodcastDest
import app.podstash.ui.nav.PodcastEffectsDest
import app.podstash.ui.nav.PodcastSettingsDest
import app.podstash.ui.nav.ProfileDest
import app.podstash.ui.nav.SettingsDest
import app.podstash.ui.nav.SettingsPage
import app.podstash.ui.nav.SettingsPageDest
import app.podstash.ui.nav.StatsDest
import app.podstash.ui.nav.Tab
import app.podstash.ui.nav.UpNextDest
import app.podstash.ui.nav.root
import app.podstash.ui.player.PlayerActions
import app.podstash.ui.player.PlayerScreen
import app.podstash.ui.podcast.EpisodeScreen
import app.podstash.ui.podcast.PodcastScreen
import app.podstash.ui.profile.DownloadsScreen
import app.podstash.ui.profile.ProfileScreen
import app.podstash.ui.profile.StatsScreen
import app.podstash.ui.settings.PodcastSettingsScreen
import app.podstash.ui.settings.SettingsPageScreen
import app.podstash.ui.settings.SettingsScreen
import kotlinx.coroutines.delay

/** The whole app: theme, navigation, mini player + bottom nav, full player, sheets and toasts. */
@Composable
fun PodstashApp(vm: AppViewModel = hiltViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    PodstashTheme(settings.appearance.theme, settings.appearance.accent) {
        val nowState = vm.nowPlaying.collectAsStateWithLifecycle()
        val now = nowState.value
        val queueCount by vm.queueCount.collectAsStateWithLifecycle()
        val savedBySilence = vm.savedBySilenceMs.collectAsStateWithLifecycle()
        val backStack = rememberNavBackStack(LibraryDest)
        var playerOpen by rememberSaveable { mutableStateOf(false) }
        val sheets = remember { SheetHostState() }
        var toast by remember { mutableStateOf<String?>(null) }
        val c = PodstashTheme.colors

        LaunchedEffect(Unit) { vm.toasts.collect { toast = it } }
        LaunchedEffect(toast) {
            if (toast != null) {
                delay(2_200)
                toast = null
            }
        }
        LaunchedEffect(Unit) { vm.openPlayer.collect { playerOpen = true } }
        LaunchedEffect(now.item == null) { if (now.item == null) playerOpen = false }

        // keep the screen on while the player is open and playing (Settings → General)
        val view = LocalView.current
        val keepOn = settings.keepScreenAwake && playerOpen && now.playing
        LaunchedEffect(keepOn) { view.keepScreenOn = keepOn }

        val currentTab = (backStack.lastOrNull() as? Destination)?.tab ?: Tab.LIBRARY

        // the library's search button opens Discover with the search field active
        var focusDiscoverSearch by remember { mutableStateOf(false) }

        fun navigate(d: Destination) = backStack.add(d)

        fun selectTab(t: Tab) {
            playerOpen = false
            backStack.clear()
            backStack.add(t.root())
        }
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val chromeBottom = (if (now.item != null) 64.dp + 8.dp else 0.dp) + 68.dp + navBottom + 24.dp

        CompositionLocalProvider(
            LocalArtHue provides (now.item?.artHue ?: 200f),
            LocalSheetHost provides sheets,
            LocalToaster provides { msg: String -> toast = msg },
            LocalChromePadding provides PaddingValues(bottom = chromeBottom),
        ) {
            Box(Modifier.fillMaxSize().background(c.bg)) {
                // like the prototype's fixed status bar: screens start below it
                NavDisplay(
                    modifier = Modifier.statusBarsPadding(),
                    backStack = backStack,
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
                    transitionSpec = { push() },
                    popTransitionSpec = { pop() },
                    predictivePopTransitionSpec = { pop() },
                    entryProvider =
                        entryProvider {
                            entry<LibraryDest> {
                                val libraryVm: LibraryViewModel = hiltViewModel()
                                LibraryScreen(
                                    onOpenPodcast = { navigate(PodcastDest(it)) },
                                    onSearch = {
                                        focusDiscoverSearch = true
                                        selectTab(Tab.DISCOVER)
                                    },
                                    onOpenMenu = { sheets.show("Podcasts") { LibraryMenu(libraryVm) } },
                                    vm = libraryVm,
                                )
                            }
                            entry<DiscoverDest> {
                                DiscoverScreen(
                                    onOpenPodcast = { navigate(PodcastDest(it)) },
                                    onOpenCategory = { navigate(CategoryDest(it.id, it.name)) },
                                    focusSearch = focusDiscoverSearch,
                                    onSearchFocused = { focusDiscoverSearch = false },
                                )
                            }
                            entry<UpNextDest> {
                                app.podstash.ui.upnext.UpNextScreen(now = nowState.value, onOpenPlayer = {
                                    playerOpen = true
                                }, onPlay = { vm.play(it) })
                            }
                            entry<ProfileDest> {
                                ProfileScreen(onStats = {
                                    navigate(StatsDest)
                                }, onDownloads = { navigate(DownloadsDest) }, onSettings = { navigate(SettingsDest) })
                            }
                            entry<PodcastDest> { key ->
                                PodcastScreen(
                                    podcastId = key.podcastId,
                                    onBack = { backStack.removeAt(backStack.lastIndex) },
                                    onOpenSettings = { navigate(PodcastSettingsDest(key.podcastId)) },
                                    onPlay = { vm.play(it) },
                                    onOpenEpisode = { navigate(EpisodeDest(it)) },
                                )
                            }
                            entry<CategoryDest> { key ->
                                app.podstash.ui.discover.CategoryScreen(
                                    genreId = key.genreId,
                                    name = key.name,
                                    onBack = { backStack.removeAt(backStack.lastIndex) },
                                    onOpenPodcast = { navigate(PodcastDest(it)) },
                                )
                            }
                            entry<EpisodeDest> { key ->
                                EpisodeScreen(
                                    episodeId = key.episodeId,
                                    onBack = { backStack.removeAt(backStack.lastIndex) },
                                    onPlay = { vm.play(it) },
                                    onOpenPodcast = { podcastId ->
                                        // coming from that podcast's page: go back instead of stacking it twice
                                        if (backStack.getOrNull(backStack.lastIndex - 1) == PodcastDest(podcastId)) {
                                            backStack.removeAt(backStack.lastIndex)
                                        } else {
                                            navigate(PodcastDest(podcastId))
                                        }
                                    },
                                )
                            }
                            entry<PodcastSettingsDest> { key ->
                                PodcastSettingsScreen(
                                    podcastId = key.podcastId,
                                    onBack = { backStack.removeAt(backStack.lastIndex) },
                                    onUnfollowed = { selectTab(Tab.LIBRARY) },
                                    onOpenEffects = { navigate(PodcastEffectsDest(key.podcastId)) },
                                )
                            }
                            entry<PodcastEffectsDest> { key ->
                                app.podstash.ui.settings.PodcastEffectsScreen(key.podcastId, onBack = {
                                    backStack.removeAt(backStack.lastIndex)
                                })
                            }
                            entry<StatsDest> { StatsScreen(onBack = { backStack.removeAt(backStack.lastIndex) }) }
                            entry<DownloadsDest> {
                                DownloadsScreen(
                                    onBack = { backStack.removeAt(backStack.lastIndex) },
                                    onPlay = { vm.play(it) },
                                    onOpenEpisode = { navigate(EpisodeDest(it, Tab.PROFILE)) },
                                    onAutoDownloadSettings = { navigate(SettingsPageDest(SettingsPage.AUTO_DOWNLOAD)) },
                                )
                            }
                            entry<SettingsDest> {
                                SettingsScreen(onBack = {
                                    backStack.removeAt(backStack.lastIndex)
                                }, onOpen = { navigate(SettingsPageDest(it)) })
                            }
                            entry<SettingsPageDest> { key ->
                                SettingsPageScreen(key.page, onBack = { backStack.removeAt(backStack.lastIndex) })
                            }
                        },
                )

                // .chrome: floating mini player + bottom navigation
                Column(Modifier.align(Alignment.BottomCenter)) {
                    now.item?.let { item ->
                        MiniPlayer(
                            title = item.podcastTitle,
                            hue = item.artHue ?: 200f,
                            imageUrl = item.artworkUrl,
                            playing = now.playing,
                            progress = if (now.durationMs > 0) now.positionMs.toFloat() / now.durationMs else 0f,
                            queueCount = queueCount,
                            onOpen = { playerOpen = true },
                            onSkipBack = vm::skipBack,
                            onPlayPause = vm::togglePlay,
                            onSkipForward = vm::skipForward,
                            onQueue = { selectTab(Tab.UP_NEXT) },
                        )
                    }
                    BottomNav(
                        items =
                            listOf(
                                NavItem(Tab.LIBRARY, PsIcon.Grid, "Podcasts"),
                                NavItem(Tab.DISCOVER, PsIcon.Search, "Discover"),
                                NavItem(Tab.UP_NEXT, PsIcon.UpNext, "Up Next"),
                                NavItem(Tab.PROFILE, PsIcon.User, "Profile"),
                            ),
                        selected = currentTab,
                        onSelect = ::selectTab,
                    )
                }

                // full player slides up over everything (.player, motion-slow, emphasized)
                AnimatedVisibility(
                    visible = playerOpen && now.item != null,
                    enter = slideInVertically(tween(Motion.SLOW, easing = Motion.easeEmphasized)) { it / 3 } + fadeIn(tween(Motion.SLOW)),
                    exit =
                        slideOutVertically(tween(Motion.MEDIUM, easing = Motion.easeStandard)) {
                            it / 2
                        } + fadeOut(tween(Motion.MEDIUM)),
                ) {
                    BackHandler(enabled = playerOpen) { playerOpen = false }
                    PlayerScreen(
                        nowState = nowState,
                        queueCount = queueCount,
                        adjustedRemaining = settings.adjustedRemaining,
                        savedBySilenceMs = savedBySilence,
                        actions =
                            playerActions(vm, close = { playerOpen = false }, openQueue = { selectTab(Tab.UP_NEXT) }, goToPodcast = {
                                val id = nowState.value.item?.episode?.podcastId ?: return@playerActions
                                playerOpen = false
                                backStack.clear()
                                backStack.add(LibraryDest)
                                backStack.add(PodcastDest(id))
                            }),
                    )
                }

                SheetHostView(sheets)

                val prompt by vm.meteredPrompt.collectAsStateWithLifecycle()
                LaunchedEffect(prompt) {
                    if (prompt != null) {
                        sheets.show("Stream on mobile data?") { dismiss ->
                            PsText(
                                "This episode isn't downloaded. Streaming uses mobile data.",
                                color = c.textSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                            androidx.compose.foundation.layout.Row(
                                Modifier.padding(16.dp).align(Alignment.End),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                            ) {
                                DangerButton("Cancel", {
                                    vm.confirmMetered(false)
                                    dismiss()
                                })
                                OutlineButton("Stream", {
                                    vm.confirmMetered(true)
                                    dismiss()
                                })
                            }
                        }
                    }
                }

                toast?.let {
                    Toast(it, Modifier.align(Alignment.BottomCenter).padding(bottom = chromeBottom + 6.dp))
                }
            }
        }
    }
}

private fun playerActions(
    vm: AppViewModel,
    close: () -> Unit,
    openQueue: () -> Unit,
    goToPodcast: () -> Unit,
) = object : PlayerActions {
    override fun collapse() = close()

    override fun openQueue() = openQueue()

    override fun togglePlay() = vm.togglePlay()

    override fun skipBack() = vm.skipBack()

    override fun skipForward() = vm.skipForward()

    override fun seekTo(ms: Long) = vm.seekTo(ms)

    override fun goToPodcast() = goToPodcast()

    override fun markPlayed() = vm.markCurrentPlayed()

    override fun removeDownload() {
        vm.removeCurrentDownload()
    }

    override fun sleep(minutes: Int) = vm.setSleepMinutes(minutes)

    override fun sleepEndOfEpisode() = vm.setSleepEndOfEpisode()

    override fun sleepOff() = vm.sleepOff()

    override fun effectsScope(thisPodcast: Boolean) {
        vm.setEffectsScope(thisPodcast)
    }

    override fun speed(delta: Float) = vm.changeSpeed(delta)

    override fun trim(level: TrimSilence) {
        vm.setTrim(level)
    }

    override fun boost(on: Boolean) {
        vm.setBoost(on)
    }
}

/** Screen transitions: a short slide + fade (no Material motion). */
private fun push(): ContentTransform =
    (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.easeEmphasized)) { it / 6 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
        (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.easeEmphasized)) { -it / 12 } + fadeOut(tween(Motion.FAST)))

private fun pop(): ContentTransform =
    (slideInHorizontally(tween(Motion.MEDIUM, easing = Motion.easeEmphasized)) { -it / 12 } + fadeIn(tween(Motion.MEDIUM))) togetherWith
        (slideOutHorizontally(tween(Motion.MEDIUM, easing = Motion.easeEmphasized)) { it / 6 } + fadeOut(tween(Motion.FAST)))
