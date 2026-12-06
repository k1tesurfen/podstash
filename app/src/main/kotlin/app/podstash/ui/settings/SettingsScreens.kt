package app.podstash.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podstash.BuildConfig
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.DangerButton
import app.podstash.core.designsystem.component.Footnote
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.OutlineButton
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.SegmentRow
import app.podstash.core.designsystem.component.SettingsGroup
import app.podstash.core.designsystem.component.SettingsRow
import app.podstash.core.designsystem.component.StepperRow
import app.podstash.core.designsystem.component.SubBar
import app.podstash.core.designsystem.component.ToggleRow
import app.podstash.core.designsystem.component.ValueRow
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.designsystem.theme.podstashColors
import app.podstash.core.model.Accent
import app.podstash.core.model.AutoQueueMode
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.ImportCutoff
import app.podstash.core.model.QueueLimitAction
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.model.ThemeMode
import app.podstash.core.model.TrimSilence
import app.podstash.ui.common.Format
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster
import app.podstash.ui.discover.OpmlViewModel
import app.podstash.ui.nav.SettingsPage
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** `page()` from the prototype: sub bar + scrolling body. */
@Composable
fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    body: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.background(PodstashTheme.colors.surface)) { SubBar(title, onBack) }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(LocalChromePadding.current), content = body)
    }
}

/** Settings list (prototype `settings()`). */
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpen: (SettingsPage) -> Unit,
) {
    SettingsPageScaffold("Settings", onBack) {
        MenuRow(PsIcon.Settings, "General", { onOpen(SettingsPage.GENERAL) }, chevron = true)
        MenuRow(PsIcon.Palette, "Appearance", { onOpen(SettingsPage.APPEARANCE) }, chevron = true)
        MenuRow(PsIcon.File, "Storage & data use", { onOpen(SettingsPage.STORAGE) }, chevron = true)
        MenuRow(PsIcon.Download, "Auto download", { onOpen(SettingsPage.AUTO_DOWNLOAD) }, chevron = true)
        MenuRow(PsIcon.ListPlus, "Auto add to Up Next", { onOpen(SettingsPage.AUTO_QUEUE) }, chevron = true)
        MenuRow(PsIcon.Book, "Audiobooks", { onOpen(SettingsPage.AUDIOBOOKS) }, chevron = true)
        MenuRow(PsIcon.Refresh, "Import & export OPML", { onOpen(SettingsPage.OPML) }, chevron = true)
        MenuRow(PsIcon.Info, "About", { onOpen(SettingsPage.ABOUT) }, chevron = true)
    }
}

@Composable
fun SettingsPageScreen(
    page: SettingsPage,
    onBack: () -> Unit,
    vm: SettingsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    when (page) {
        SettingsPage.GENERAL -> GeneralPage(state.settings, vm::update, onBack)
        SettingsPage.APPEARANCE -> AppearancePage(state.settings, vm::update, onBack)
        SettingsPage.STORAGE -> StoragePage(state, vm::update, vm::deleteAllDownloads, onBack)
        SettingsPage.AUTO_DOWNLOAD -> AutoDownloadPage(state, vm::update, onBack)
        SettingsPage.AUTO_QUEUE -> AutoQueuePage(state, vm::update, vm::cycleAutoQueue, onBack)
        SettingsPage.AUDIOBOOKS -> AudiobooksPage(state.settings, vm::update, onBack)
        SettingsPage.OPML -> OpmlPage(onBack)
        SettingsPage.ABOUT -> AboutPage(onBack)
    }
}

@Composable
fun GeneralPage(
    s: GlobalSettings,
    update: ((GlobalSettings) -> GlobalSettings) -> Unit,
    onBack: () -> Unit,
) {
    val p = s.playback
    SettingsPageScaffold("General", onBack) {
        SettingsGroup(title = "Skip defaults") {
            StepperRow(
                "Skip forward",
                "${Format.seconds(p.skipForwardSec)} · podcasts can override",
                { update { it.copy(playback = it.playback.copy(skipForwardSec = SettingsPrecedence.clampSkip(p.skipForwardSec - 5))) } },
                { update { it.copy(playback = it.playback.copy(skipForwardSec = SettingsPrecedence.clampSkip(p.skipForwardSec + 5))) } },
                decrementEnabled = p.skipForwardSec > SettingsPrecedence.MIN_SKIP_SEC,
                incrementEnabled = p.skipForwardSec < SettingsPrecedence.MAX_SKIP_SEC,
            )
            StepperRow(
                "Skip back",
                "${Format.seconds(p.skipBackSec)} · podcasts can override",
                { update { it.copy(playback = it.playback.copy(skipBackSec = SettingsPrecedence.clampSkip(p.skipBackSec - 5))) } },
                { update { it.copy(playback = it.playback.copy(skipBackSec = SettingsPrecedence.clampSkip(p.skipBackSec + 5))) } },
                decrementEnabled = p.skipBackSec > SettingsPrecedence.MIN_SKIP_SEC,
                incrementEnabled = p.skipBackSec < SettingsPrecedence.MAX_SKIP_SEC,
            )
        }
        SettingsGroup(title = "Player") {
            ToggleRow("Rewind on resume", s.rewindOnResume, { v ->
                update { it.copy(rewindOnResume = v) }
            }, description = "Go back a few seconds when you resume after a pause")
            ToggleRow("Autoplay", s.autoplay, { v ->
                update { it.copy(autoplay = v) }
            }, description = "When Up Next is empty, keep playing episodes from the same podcast")
            ToggleRow(
                "Speed-adjusted remaining time",
                s.adjustedRemaining,
                { v -> update { it.copy(adjustedRemaining = v) } },
                description = "Remaining time accounts for playback speed and auto skips",
            )
            ToggleRow(
                "Keep screen awake",
                s.keepScreenAwake,
                { v -> update { it.copy(keepScreenAwake = v) } },
                description = "The screen won't lock while the player is open and playing",
            )
            ToggleRow("Open player automatically", s.autoOpenPlayer, { v ->
                update { it.copy(autoOpenPlayer = v) }
            }, description = "The full player opens when you start an episode")
        }
        SettingsGroup(title = "Sleep timer") {
            ToggleRow(
                "Auto restart",
                s.sleepAutoRestart,
                { v -> update { it.copy(sleepAutoRestart = v) } },
                description = "Restart the timer if you resume within 5 minutes after it stopped playback",
            )
            ToggleRow(
                "Shake to restart",
                s.sleepShakeToRestart,
                { v -> update { it.copy(sleepShakeToRestart = v) } },
                description = "Shake the phone to restart a running or just-expired timer",
            )
        }
    }
}

/** Settings → Audiobooks: separate playback defaults for books, starting gentle (design/AUDIOBOOKS.md). */
@Composable
internal fun AudiobooksPage(
    s: GlobalSettings,
    update: ((GlobalSettings) -> GlobalSettings) -> Unit,
    onBack: () -> Unit,
) {
    val c = PodstashTheme.colors
    val b = s.audiobookPlayback

    fun edit(transform: (app.podstash.core.model.PlaybackDefaults) -> app.podstash.core.model.PlaybackDefaults) =
        update { it.copy(audiobookPlayback = transform(it.audiobookPlayback)) }
    SettingsPageScaffold("Audiobooks", onBack) {
        SettingsGroup(title = "Playback effects") {
            SettingsRow(
                "Speed",
                leading = { Icon(PsIcon.Gauge, tint = c.textSecondary) },
                trailing = {
                    app.podstash.core.designsystem.component.Stepper(
                        onDecrement = { edit { it.copy(speed = SettingsPrecedence.clampSpeed(b.speed - 0.1f)) } },
                        onIncrement = { edit { it.copy(speed = SettingsPrecedence.clampSpeed(b.speed + 0.1f)) } },
                        value = Format.speed(b.speed),
                        decrementEnabled = b.speed > SettingsPrecedence.MIN_SPEED,
                        incrementEnabled = b.speed < SettingsPrecedence.MAX_SPEED,
                    )
                },
            )
            val trimOn = b.trimSilence != TrimSilence.OFF
            SettingsRow(
                "Trim silence",
                onClick = { edit { it.copy(trimSilence = if (trimOn) TrimSilence.OFF else TrimSilence.MILD) } },
                leading = { Icon(PsIcon.Scissors, tint = c.textSecondary) },
                trailing = { app.podstash.core.designsystem.component.Toggle(trimOn, null) },
            )
            if (trimOn) {
                SegmentRow(
                    "Trim level",
                    listOf(TrimSilence.MILD to "Mild", TrimSilence.MEDIUM to "Medium", TrimSilence.MAX to "Mad Max"),
                    b.trimSilence,
                    { level -> edit { it.copy(trimSilence = level) } },
                    modifier = Modifier.padding(start = 40.dp),
                )
            }
            SettingsRow(
                "Volume boost",
                description = "Voices sound louder",
                onClick = { edit { it.copy(volumeBoost = !b.volumeBoost) } },
                leading = { Icon(PsIcon.Volume, tint = c.textSecondary) },
                trailing = { app.podstash.core.designsystem.component.Toggle(b.volumeBoost, null) },
            )
        }
        SettingsGroup(title = "Skip") {
            StepperRow(
                "Skip back",
                Format.seconds(b.skipBackSec),
                { edit { it.copy(skipBackSec = SettingsPrecedence.clampSkip(b.skipBackSec - 5)) } },
                { edit { it.copy(skipBackSec = SettingsPrecedence.clampSkip(b.skipBackSec + 5)) } },
                decrementEnabled = b.skipBackSec > SettingsPrecedence.MIN_SKIP_SEC,
                incrementEnabled = b.skipBackSec < SettingsPrecedence.MAX_SKIP_SEC,
            )
            StepperRow(
                "Skip forward",
                Format.seconds(b.skipForwardSec),
                { edit { it.copy(skipForwardSec = SettingsPrecedence.clampSkip(b.skipForwardSec - 5)) } },
                { edit { it.copy(skipForwardSec = SettingsPrecedence.clampSkip(b.skipForwardSec + 5)) } },
                decrementEnabled = b.skipForwardSec > SettingsPrecedence.MIN_SKIP_SEC,
                incrementEnabled = b.skipForwardSec < SettingsPrecedence.MAX_SKIP_SEC,
            )
        }
        Footnote(
            "These apply to every audiobook, separately from the podcast defaults. A book can have its own effects and skip " +
                "intervals on its settings page.",
            Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
fun AppearancePage(
    s: GlobalSettings,
    update: ((GlobalSettings) -> GlobalSettings) -> Unit,
    onBack: () -> Unit,
) {
    val a = s.appearance
    val c = PodstashTheme.colors
    SettingsPageScaffold("Appearance", onBack) {
        SectionTitle("Theme")
        Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(ThemeMode.DARK to "Dark", ThemeMode.EXTRA_DARK to "Extra dark", ThemeMode.LIGHT to "Light").forEach { (mode, label) ->
                ThemeCard(mode, a.accent, label, a.theme == mode, Modifier.weight(1f)) {
                    update { it.copy(appearance = it.appearance.copy(theme = mode)) }
                }
            }
        }
        Footnote(
            when (a.theme) {
                ThemeMode.EXTRA_DARK -> "True black backgrounds: saves battery on OLED screens like the Nothing Phone 3."
                ThemeMode.LIGHT -> "Light backgrounds; accents switch to deeper shades so text stays readable."
                ThemeMode.DARK -> "Dark grey backgrounds, easy on the eyes."
            },
        )
        SectionTitle("Accent colour")
        val accents = Accent.entries
        Column(
            Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            accents.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { accent ->
                        val selected = a.accent == accent
                        val shade = podstashColors(a.theme, accent)
                        Column(
                            Modifier.weight(1f).clickable(interactionSource = null, indication = null) {
                                update { it.copy(appearance = it.appearance.copy(accent = accent)) }
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                Modifier
                                    .border(3.dp, if (selected) c.text else Color.Transparent, CircleShape)
                                    .padding(6.dp)
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(shade.accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) Icon(PsIcon.Check, size = 22.dp, tint = shade.textOnAccent)
                            }
                            PsText(
                                accent.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = PodstashTheme.type.caption.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
                                color = if (selected) c.text else c.textSecondary,
                            )
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        Footnote("Every accent is contrast-checked in all three themes.")
    }
}

/** `.themecard` + `.tprev`: a miniature of the library in that theme. */
@Composable
private fun ThemeCard(
    mode: ThemeMode,
    accent: Accent,
    label: String,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val c = PodstashTheme.colors
    val t = podstashColors(mode, accent)
    Column(
        modifier.clickable(interactionSource = null, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.border(3.dp, if (selected) c.accent else Color.Transparent, RoundedCornerShape(16.dp)).padding(5.dp)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(t.bg)
                    .border(1.dp, t.divider, RoundedCornerShape(14.dp))
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.fillMaxWidth(0.55f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(t.text))
                repeat(2) { r ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(3) { i ->
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(3.dp)).background(
                                    if (r == 0 &&
                                        i == 1
                                    ) {
                                        t.accent
                                    } else {
                                        t.surfaceRaised
                                    },
                                ),
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth(0.8f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(t.textTertiary))
                Box(Modifier.fillMaxWidth(0.5f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(t.textTertiary))
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.fillMaxWidth().height(18.dp).clip(RoundedCornerShape(5.dp)).background(t.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(t.inverse))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                    repeat(4) { i ->
                        Box(
                            Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(
                                if (i ==
                                    0
                                ) {
                                    t.accent
                                } else {
                                    t.textTertiary
                                },
                            ),
                        )
                    }
                }
            }
        }
        PsText(
            label,
            style = PodstashTheme.type.label.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium),
            color = if (selected) c.text else c.textSecondary,
        )
    }
}

@Composable
internal fun StoragePage(
    state: SettingsState,
    update: ((GlobalSettings) -> GlobalSettings) -> Unit,
    deleteAll: (onDone: () -> Unit) -> Unit,
    onBack: () -> Unit,
) {
    val s = state.settings
    val sheets = LocalSheetHost.current
    val toast = LocalToaster.current
    SettingsPageScaffold("Storage & data use", onBack) {
        SettingsGroup(title = "Usage") {
            ValueRow("Downloaded episodes", "${state.downloadedCount} episodes · ${Format.bytes(state.downloadedBytes)}")
            if (state.audiobookCount > 0) {
                ValueRow(
                    "Audiobooks",
                    "${state.audiobookCount} ${if (state.audiobookCount == 1) "book" else "books"} · ${Format.bytes(
                        state.audiobookBytes,
                    )}" +
                        " · remove a book on its settings page",
                )
            }
            SettingsRow(
                "Delete all downloads",
                description = "Episodes stay unplayed and download again on demand",
                titleColor = PodstashTheme.colors.danger,
                onClick = {
                    sheets.show("Delete all downloads?") { dismiss ->
                        PsText(
                            "Removes ${state.downloadedCount} files (${Format.bytes(state.downloadedBytes)}). Play state is kept.",
                            color = PodstashTheme.colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                        DangerButton("Delete downloads", {
                            deleteAll { toast("Downloads deleted") }
                            dismiss()
                        }, Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp))
                    }
                },
            )
        }
        SettingsGroup(title = "Streaming") {
            ToggleRow("Stream if not downloaded", s.streamIfNotDownloaded, { v ->
                update { it.copy(streamIfNotDownloaded = v) }
            }, description = "Play episodes that aren't downloaded yet by streaming them")
            if (s.streamIfNotDownloaded) {
                ToggleRow("Warn on mobile data", s.warnStreamingOnMobile, { v ->
                    update { it.copy(warnStreamingOnMobile = v) }
                }, description = "Ask before streaming over a metered connection")
            }
        }
    }
}

@Composable
internal fun AutoDownloadPage(
    state: SettingsState,
    update: ((GlobalSettings) -> GlobalSettings) -> Unit,
    onBack: () -> Unit,
) {
    val s = state.settings
    val on = state.podcasts.count { it.podcast.overrides.autoDownload ?: s.playback.autoDownload }
    SettingsPageScaffold("Auto download", onBack) {
        SettingsGroup {
            ToggleRow(
                "New episodes",
                s.playback.autoDownload,
                { v -> update { it.copy(playback = it.playback.copy(autoDownload = v)) } },
                description =
                    "Download new episodes as they're released · $on of ${state.podcasts.size} podcasts " +
                        "(switch per podcast on its settings page)",
            )
        }
        SettingsGroup(title = "Only download when") {
            ToggleRow("On unmetered Wi-Fi", s.autoDownloadOnlyUnmetered, { v ->
                update { it.copy(autoDownloadOnlyUnmetered = v) }
            }, description = "Otherwise downloads wait for Wi-Fi")
            ToggleRow(
                "Enough storage is free",
                s.autoDownloadOnlyEnoughStorage,
                { v -> update { it.copy(autoDownloadOnlyEnoughStorage = v) } },
                description = "Pause downloads when the phone runs low on space",
            )
        }
    }
}

@Composable
internal fun AutoQueuePage(
    state: SettingsState,
    update: ((GlobalSettings) -> GlobalSettings) -> Unit,
    cycle: (String) -> Unit,
    onBack: () -> Unit,
) {
    val s = state.settings
    val label = mapOf(AutoQueueMode.TOP to "To top", AutoQueueMode.BOTTOM to "To bottom", AutoQueueMode.OFF to "Off")
    SettingsPageScaffold("Auto add to Up Next", onBack) {
        SettingsGroup {
            StepperRow(
                "Queue limit",
                "${s.queueLimit} episodes",
                { update { it.copy(queueLimit = (s.queueLimit - 10).coerceIn(10, 500)) } },
                { update { it.copy(queueLimit = (s.queueLimit + 10).coerceIn(10, 500)) } },
                decrementEnabled = s.queueLimit > 10,
                incrementEnabled = s.queueLimit < 500,
            )
            SegmentRow(
                "If the limit is reached",
                listOf(QueueLimitAction.STOP to "Stop adding", QueueLimitAction.ONLY_TOP to "Only add to top"),
                s.queueLimitAction,
                { v -> update { it.copy(queueLimitAction = v) } },
            )
        }
        SectionTitle("Podcasts", trailing = "tap to change")
        SettingsGroup {
            state.podcasts.sortedBy { it.podcast.title.lowercase() }.forEach { item ->
                val p = item.podcast
                SettingsRow(
                    p.title,
                    description = label.getValue(p.autoQueueMode),
                    descriptionAccent = p.autoQueueMode != AutoQueueMode.OFF,
                    onClick = { cycle(p.id) },
                    leading = {
                        Artwork(
                            p.title,
                            p.artHue ?: 210f,
                            imageUrl = p.artworkUrl,
                            cornerRadius = Radius.artSm,
                            showTitle = false,
                            modifier = Modifier.width(44.dp),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun OpmlPage(
    onBack: () -> Unit,
    vm: OpmlViewModel = hiltViewModel(),
) {
    val toast = LocalToaster.current
    val sheets = LocalSheetHost.current
    val resolver = LocalContext.current.contentResolver
    val progress by vm.progress.collectAsStateWithLifecycle()
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importFile(resolver, it, toast) } }
    val saver =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-opml")) { uri ->
            uri?.let { vm.export(resolver, it, toast) }
        }
    OpmlPageContent(
        progress = progress,
        onSelectFile = { picker.launch(arrayOf("*/*")) },
        onFromUrl = {
            sheets.show("Import from URL") { dismiss ->
                UrlInput { url ->
                    vm.importUrl(url, toast)
                    dismiss()
                }
            }
        },
        onExport = { saver.launch("podstash.opml") },
        onBack = onBack,
    )
}

@Composable
internal fun OpmlPageContent(
    progress: String?,
    onSelectFile: () -> Unit,
    onFromUrl: () -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit,
) {
    SettingsPageScaffold("Import & export OPML", onBack) {
        SettingsGroup(title = "Import") {
            ValueRow("Select file", progress ?: "Import podcasts from an OPML file", onClick = onSelectFile)
            ValueRow("From URL", "Import from an OPML file on the web", onClick = onFromUrl)
        }
        PsText(
            "Add podstash:playedThrough=\"2026-11-30\" to an outline and everything up to that date is imported as played.",
            style = PodstashTheme.type.label,
            color = PodstashTheme.colors.textTertiary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        )
        SettingsGroup(title = "Export") {
            ValueRow("Save file", "Export all podcasts to an OPML file", onClick = onExport)
        }
    }
}

@Composable
private fun ColumnScope.UrlInput(onSubmit: (String) -> Unit) {
    val c = PodstashTheme.colors
    var url by remember { mutableStateOf("") }
    Box(
        Modifier.padding(
            horizontal = 16.dp,
        ).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceRaised).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (url.isEmpty()) PsText("https://…/podcasts.opml", color = c.textSecondary)
        BasicTextField(
            url,
            {
                url = it
            },
            singleLine = true,
            textStyle =
                PodstashTheme.type.body.copy(
                    color = c.text,
                ),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    OutlineButton("Import", { if (url.isNotBlank()) onSubmit(url) }, Modifier.padding(16.dp).align(Alignment.End))
}

@Composable
internal fun AboutPage(onBack: () -> Unit) {
    SettingsPageScaffold("About", onBack) {
        SettingsGroup {
            ValueRow("podstash", "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            ValueRow("Fonts", "Inter by Rasmus Andersson · SIL Open Font License 1.1")
            ValueRow("Icons", "Lucide · ISC License")
            ValueRow("Podcast search", "Apple iTunes Search API")
        }
        Footnote("A personal podcast player. No account, no tracking, no ads.")
    }
}

/** Podcast settings page (design round 2): new episodes, playback overrides, auto skipping, unfollow. */
@Composable
fun PodcastSettingsScreen(
    podcastId: String,
    onBack: () -> Unit,
    onUnfollowed: () -> Unit,
    onOpenEffects: () -> Unit,
    vm: PodcastSettingsViewModel =
        hiltViewModel<PodcastSettingsViewModel, PodcastSettingsViewModel.Factory>(key = podcastId) { it.create(podcastId) },
) {
    val p by vm.podcast.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    val podcast = p ?: return
    if (podcast.isAudiobook) {
        val resolver = LocalContext.current.contentResolver
        val toast = LocalToaster.current
        // the document picker (not the photo gallery): shows Downloads and every other folder
        val coverPicker =
            rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                uri?.let { vm.setCover(resolver, it, toast) }
            }
        AudiobookSettingsContent(
            podcast,
            s,
            vm::update,
            { done -> vm.unfollow(done) },
            onBack,
            onUnfollowed,
            onOpenEffects,
            onChangeCover = { coverPicker.launch(arrayOf("image/*")) },
        )
        return
    }
    PodcastSettingsContent(podcast, s, vm::update, vm::setCutoff, { done -> vm.unfollow(done) }, onBack, onUnfollowed, onOpenEffects)
}

/** Book settings (design/AUDIOBOOKS.md): edit title / author / narrator, playback overrides, Remove audiobook. */
@Composable
internal fun AudiobookSettingsContent(
    book: app.podstash.core.model.Podcast,
    s: GlobalSettings,
    update: ((app.podstash.core.model.Podcast) -> app.podstash.core.model.Podcast) -> Unit,
    remove: (onDone: () -> Unit) -> Unit,
    onBack: () -> Unit,
    onRemoved: () -> Unit,
    onOpenEffects: () -> Unit = {},
    onChangeCover: () -> Unit = {},
) {
    val sheets = LocalSheetHost.current
    val toast = LocalToaster.current
    val c = PodstashTheme.colors
    val defaults = s.audiobookPlayback
    val e = SettingsPrecedence.resolve(defaults, book)
    val o = book.overrides
    SettingsPageScaffold(book.title, onBack) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Artwork(
                book.title,
                book.artHue ?: 210f,
                imageUrl = book.artworkUrl,
                cornerRadius = Radius.artSm,
                showTitle = false,
                modifier = Modifier.width(56.dp).clickable(onClickLabel = "Change cover", onClick = onChangeCover),
            )
            Column {
                PsText(book.title, style = PodstashTheme.type.headline)
                PsText(book.author, style = PodstashTheme.type.label, color = c.textSecondary)
            }
        }
        SettingsGroup(title = "Book") {
            ValueRow("Cover", "Choose an image file (JPEG, PNG or WebP)", onClick = onChangeCover)

            @Composable
            fun edit(
                label: String,
                value: String,
                set: (app.podstash.core.model.Podcast, String) -> app.podstash.core.model.Podcast,
            ) = ValueRow(label, value.ifBlank { "Not set" }, onClick = {
                sheets.show(label) { dismiss ->
                    TextInput(value, required = label == "Title") { text ->
                        update { set(it, text) }
                        dismiss()
                    }
                }
            })
            edit("Title", book.title) { p, v -> p.copy(title = v) }
            edit("Author", book.author) { p, v -> p.copy(author = v) }
            edit("Narrator", book.narrator) { p, v -> p.copy(narrator = v) }
        }
        SettingsGroup(title = "Playback") {
            ValueRow(
                "Playback effects",
                "Speed ${Format.speedShort(
                    e.speed,
                )}, trim silence ${trimLabel(e.trimSilence)}, volume boost ${if (e.volumeBoost) "on" else "off"}" +
                    if (o.hasCustomEffects) "" else " (defaults)",
                onClick = onOpenEffects,
            )
            OverrideStepper("Skip back", o.skipBackSec, defaults.skipBackSec) { v ->
                update { it.copy(overrides = it.overrides.copy(skipBackSec = v)) }
            }
            OverrideStepper("Skip forward", o.skipForwardSec, defaults.skipForwardSec) { v ->
                update { it.copy(overrides = it.overrides.copy(skipForwardSec = v)) }
            }
        }
        DangerButton(
            "Remove audiobook",
            {
                sheets.show("Remove ${book.title}?") { dismiss ->
                    PsText(
                        "Deletes the book's files from podstash. Your listening stats are kept.",
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    DangerButton("Remove audiobook", {
                        dismiss()
                        remove {
                            toast("Removed ${book.title}")
                            onRemoved()
                        }
                    }, Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp))
                }
            },
            Modifier.align(Alignment.CenterHorizontally).padding(top = 24.dp, bottom = 8.dp),
        )
        Footnote("Played chapters stay on the phone until you remove the book. Your listening stats are kept.")
    }
}

internal fun trimLabel(t: TrimSilence) = if (t == TrimSilence.OFF) "off" else t.name.lowercase().let { if (it == "max") "mad max" else it }

@Composable
private fun TextInput(
    initial: String,
    required: Boolean,
    onSubmit: (String) -> Unit,
) {
    val c = PodstashTheme.colors
    var text by remember { mutableStateOf(initial) }
    Box(
        Modifier.padding(
            horizontal = 16.dp,
        ).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceRaised).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        BasicTextField(
            text,
            { text = it },
            singleLine = true,
            textStyle = PodstashTheme.type.body.copy(color = c.text),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.End) {
        OutlineButton("Save", { if (!required || text.isNotBlank()) onSubmit(text.trim()) })
    }
}

@Composable
internal fun PodcastSettingsContent(
    podcast: app.podstash.core.model.Podcast,
    s: GlobalSettings,
    update: ((app.podstash.core.model.Podcast) -> app.podstash.core.model.Podcast) -> Unit,
    setCutoff: (LocalDate?) -> Unit,
    unfollow: (onDone: () -> Unit) -> Unit,
    onBack: () -> Unit,
    onUnfollowed: () -> Unit,
    onOpenEffects: () -> Unit = {},
) {
    val sheets = LocalSheetHost.current
    val toast = LocalToaster.current
    val c = PodstashTheme.colors
    val e = SettingsPrecedence.resolve(s.playback, podcast)
    val o = podcast.overrides
    SettingsPageScaffold(podcast.title, onBack) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Artwork(
                podcast.title,
                podcast.artHue ?: 210f,
                imageUrl = podcast.artworkUrl,
                cornerRadius = Radius.artSm,
                showTitle = false,
                modifier = Modifier.width(56.dp),
            )
            Column {
                PsText(podcast.title, style = PodstashTheme.type.headline)
                PsText(podcast.author, style = PodstashTheme.type.label, color = c.textSecondary)
            }
        }
        SettingsGroup(title = "New episodes") {
            ToggleRow("Auto download", e.autoDownload, { v ->
                update { it.copy(overrides = it.overrides.copy(autoDownload = v)) }
            }, description = "Download new episodes automatically")
            SegmentRow(
                "Add to Up Next",
                listOf(AutoQueueMode.TOP to "Top", AutoQueueMode.BOTTOM to "Bottom", AutoQueueMode.OFF to "Off"),
                podcast.autoQueueMode,
                { v -> update { it.copy(autoQueueMode = v) } },
                description = "Where new episodes land in the queue",
            )
        }
        SettingsGroup(title = "Playback") {
            val trim =
                if (e.trimSilence ==
                    TrimSilence.OFF
                ) {
                    "off"
                } else {
                    e.trimSilence.name.lowercase().let { if (it == "max") "mad max" else it }
                }
            ValueRow(
                "Playback effects",
                "Speed ${Format.speedShort(
                    e.speed,
                )}, trim silence $trim, volume boost ${if (e.volumeBoost) "on" else "off"}${if (o.hasCustomEffects) "" else " (defaults)"}",
                onClick = onOpenEffects,
            )
            OverrideStepper("Skip back", o.skipBackSec, s.playback.skipBackSec) { v ->
                update { it.copy(overrides = it.overrides.copy(skipBackSec = v)) }
            }
            OverrideStepper("Skip forward", o.skipForwardSec, s.playback.skipForwardSec) { v ->
                update { it.copy(overrides = it.overrides.copy(skipForwardSec = v)) }
            }
        }
        SettingsGroup(title = "Auto skipping") {
            val intro = (podcast.introSkipMs / 1000).toInt()
            val outro = (podcast.outroSkipMs / 1000).toInt()
            StepperRow(
                "Skip intro",
                "${Format.seconds(intro)} · start new episodes here",
                {
                    update {
                        it.copy(
                            introSkipMs =
                                ((intro - 5).coerceIn(0, 600)) * 1000L,
                        )
                    }
                },
                { update { it.copy(introSkipMs = ((intro + 5).coerceIn(0, 600)) * 1000L) } },
                decrementEnabled =
                    intro > 0,
            )
            StepperRow(
                "Skip outro",
                "${Format.seconds(outro)} · counts as finished",
                {
                    update {
                        it.copy(
                            outroSkipMs =
                                ((outro - 5).coerceIn(0, 600)) * 1000L,
                        )
                    }
                },
                { update { it.copy(outroSkipMs = ((outro + 5).coerceIn(0, 600)) * 1000L) } },
                decrementEnabled =
                    outro > 0,
            )
        }
        SettingsGroup(title = "Import") {
            ValueRow(
                "Played through",
                when (val cut = podcast.playedThroughCutoff) {
                    is ImportCutoff.ByDate -> "Up to ${cut.date}"
                    is ImportCutoff.ByTitle -> "Up to “${cut.title}”"
                    null -> "Not set · episodes on or before a date count as played"
                },
                onClick = {
                    sheets.show("Played through") { dismiss ->
                        CutoffInput((podcast.playedThroughCutoff as? ImportCutoff.ByDate)?.date?.toString().orEmpty()) { date ->
                            setCutoff(date)
                            dismiss()
                        }
                    }
                },
            )
        }
        DangerButton(
            "Unfollow",
            {
                sheets.show("Unfollow ${podcast.title}?") { dismiss ->
                    PsText(
                        "Deletes this podcast's downloads and removes its episodes from Up Next. Your listening stats are kept.",
                        color = c.textSecondary,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    DangerButton("Unfollow", {
                        dismiss()
                        unfollow {
                            toast("Unfollowed ${podcast.title}")
                            onUnfollowed()
                        }
                    }, Modifier.align(Alignment.CenterHorizontally).padding(top = 16.dp))
                }
            },
            Modifier.align(Alignment.CenterHorizontally).padding(top = 24.dp, bottom = 8.dp),
        )
        Footnote("Unfollowing deletes this podcast's downloads and removes its episodes from Up Next. Your listening stats are kept.")
    }
}

/** Per-podcast skip seconds: "Default (15 s)" until changed (prototype `rStepper` with `def`). */
@Composable
private fun OverrideStepper(
    title: String,
    value: Int?,
    default: Int,
    set: (Int?) -> Unit,
) {
    val shown = if (value == null) "Default (${Format.seconds(default)})" else Format.seconds(value)
    val current = value ?: default
    StepperRow(
        title,
        shown,
        { set(SettingsPrecedence.clampSkip(current - 5)) },
        { set(SettingsPrecedence.clampSkip(current + 5)) },
        decrementEnabled = current > SettingsPrecedence.MIN_SKIP_SEC,
        incrementEnabled = current < SettingsPrecedence.MAX_SKIP_SEC,
    )
}

@Composable
private fun CutoffInput(
    initial: String,
    onSubmit: (LocalDate?) -> Unit,
) {
    val c = PodstashTheme.colors
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf(false) }
    PsText(
        "Episodes released on or before this date are marked played. Format: 2026-11-30",
        style = PodstashTheme.type.label,
        color = c.textSecondary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
    )
    Box(
        Modifier.padding(
            horizontal = 16.dp,
        ).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(c.surfaceRaised).padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        if (text.isEmpty()) PsText("yyyy-mm-dd", color = c.textSecondary)
        BasicTextField(
            text,
            {
                text = it
                error = false
            },
            singleLine = true,
            textStyle =
                PodstashTheme.type.body.copy(
                    color = c.text,
                ),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (error) {
        PsText(
            "Not a date",
            color = c.danger,
            style = PodstashTheme.type.label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
    }
    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)) {
        if (initial.isNotEmpty()) DangerButton("Clear", { onSubmit(null) })
        OutlineButton("Save", {
            try {
                onSubmit(LocalDate.parse(text.trim()))
            } catch (_: DateTimeParseException) {
                error = true
            }
        })
    }
}
