package app.podstash.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.BottomNav
import app.podstash.core.designsystem.component.Checkbox
import app.podstash.core.designsystem.component.CoverTile
import app.podstash.core.designsystem.component.DangerButton
import app.podstash.core.designsystem.component.Footnote
import app.podstash.core.designsystem.component.FxName
import app.podstash.core.designsystem.component.FxRow
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.IconButton
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.MiniPlayer
import app.podstash.core.designsystem.component.NavItem
import app.podstash.core.designsystem.component.OutlineButton
import app.podstash.core.designsystem.component.PlayCircleButton
import app.podstash.core.designsystem.component.PlayPauseButton
import app.podstash.core.designsystem.component.ProvideContentColor
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.QueueBadge
import app.podstash.core.designsystem.component.RoundButton
import app.podstash.core.designsystem.component.Scrubber
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.SegmentRow
import app.podstash.core.designsystem.component.SegmentedControl
import app.podstash.core.designsystem.component.SettingsGroup
import app.podstash.core.designsystem.component.SettingsRow
import app.podstash.core.designsystem.component.SheetPanel
import app.podstash.core.designsystem.component.SheetStyle
import app.podstash.core.designsystem.component.SkipButton
import app.podstash.core.designsystem.component.Stepper
import app.podstash.core.designsystem.component.StepperRow
import app.podstash.core.designsystem.component.SubBar
import app.podstash.core.designsystem.component.TextTabs
import app.podstash.core.designsystem.component.Toast
import app.podstash.core.designsystem.component.Toggle
import app.podstash.core.designsystem.component.ToggleRow
import app.podstash.core.designsystem.component.TopBar
import app.podstash.core.designsystem.component.ValueRow
import app.podstash.core.designsystem.component.sheetDivider
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.podstashColors
import app.podstash.core.model.Accent
import app.podstash.core.model.ThemeMode
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Every design-system component in every theme (ARCHITECTURE.md §7). */
@RunWith(RobolectricTestRunner::class)
abstract class ComponentScreenshotTest(
    private val theme: ThemeMode,
) : ScreenshotTest() {
    @Test fun palette() = snapshot("palette", theme) { Palette() }

    @Test fun accents() = snapshot("accents", theme) { Accents(theme) }

    @Test fun typography() = snapshot("typography", theme) { Typography() }

    @Test fun icons() = snapshot("icons", theme) { Icons() }

    @Test fun buttons() = snapshot("buttons", theme) { Buttons() }

    @Test fun toggleSegmentStepper() = snapshot("controls", theme) { Controls() }

    @Test fun scrubberAndTabs() = snapshot("scrubber_tabs", theme) { ScrubberAndTabs() }

    @Test fun settingsRows() = snapshot("settings_rows", theme) { SettingsRows() }

    @Test fun coverTiles() = snapshot("cover_tiles", theme) { CoverTiles() }

    @Test fun miniPlayerAndNav() = snapshot("miniplayer_nav", theme) { MiniPlayerAndNav() }

    @Test fun bars() = snapshot("bars", theme) { Bars() }

    @Test fun sheetPlain() = snapshot("sheet_plain", theme) { SheetSpecimen(SheetStyle.Plain) }

    @Test fun sheetTinted() = snapshot("sheet_tinted", theme) { SheetSpecimen(SheetStyle.Tinted) }
}

/** One class per theme: each runs in its own JVM (see the Roborazzi convention plugin). */
class DarkComponentsTest : ComponentScreenshotTest(ThemeMode.DARK)

class ExtraDarkComponentsTest : ComponentScreenshotTest(ThemeMode.EXTRA_DARK)

class LightComponentsTest : ComponentScreenshotTest(ThemeMode.LIGHT)

@Composable
private fun Specimen(
    label: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        SectionTitle(label)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Palette() {
    val c = PodstashTheme.colors
    val swatches =
        listOf(
            "bg" to c.bg,
            "surface" to c.surface,
            "raised" to c.surfaceRaised,
            "pressed" to c.surfacePressed,
            "divider" to c.divider,
            "text" to c.text,
            "text 2" to c.textSecondary,
            "text 3" to c.textTertiary,
            "accent" to c.accent,
            "muted" to c.accentMuted,
            "selected" to c.selectedRow,
            "track on" to c.toggleTrackOn,
            "inverse" to c.inverse,
            "danger" to c.danger,
            "success" to c.success,
            "toast" to c.toastBg,
            "player" to c.playerBackground(214f),
            "tint" to c.tintSurface(214f),
            "line" to c.tintLine(214f),
            "heat 0" to c.heatEmpty,
        )
    Specimen("Colour tokens") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            swatches.forEach { (name, color) -> Swatch(name, color) }
        }
    }
    Specimen("Heatmap levels") {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            c.heatLevels.forEach { Box(Modifier.size(24.dp).clip(RoundedCornerShape(3.dp)).background(it)) }
        }
    }
}

@Composable
private fun Swatch(
    name: String,
    color: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp)) {
        Box(
            Modifier.size(
                52.dp,
            ).clip(
                RoundedCornerShape(10.dp),
            ).background(PodstashTheme.colors.divider).padding(1.dp).clip(RoundedCornerShape(9.dp)).background(color),
        )
        PsText(name, style = PodstashTheme.type.caption, color = PodstashTheme.colors.textSecondary, maxLines = 1)
    }
}

@Composable
private fun Accents(theme: ThemeMode) {
    Specimen("Accents in this theme") {
        Accent.entries.forEach { accent ->
            PodstashTheme(theme, accent) {
                val c = podstashColors(theme, accent)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(32.dp).clip(RoundedCornerShape(16.dp)).background(c.accent))
                    PsText(accent.name.lowercase(), style = PodstashTheme.type.label, modifier = Modifier.width(56.dp))
                    Toggle(true, {})
                    app.podstash.core.designsystem.component.CountBadge(7)
                    PlayCircleButton({})
                    PsText("Link", color = c.accent, style = PodstashTheme.type.bodyStrong)
                }
            }
        }
    }
}

@Composable
private fun Typography() {
    val t = PodstashTheme.type
    Specimen("Type scale (Inter)") {
        PsText("Display 30 Podcasts", style = t.display)
        PsText("Title 22 Settings", style = t.title)
        PsText("Headline 18 Playback Effects", style = t.headline)
        PsText("Body 16 The medical trial that changed everything", style = t.body)
        PsText("Body strong 16 Up Next", style = t.bodyStrong)
        PsText("Label 14 · 12 episodes · 2h 14m", style = t.label, color = PodstashTheme.colors.textSecondary)
        PsText("Caption 12 Podcasts", style = t.caption)
        PsText("Overline 12 · 6 Dec 2026", style = t.overline, uppercase = true, color = PodstashTheme.colors.textSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Icons() {
    Specimen("Icons (Lucide)") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PsIcon.entries.forEach { Icon(it, tint = PodstashTheme.colors.text) }
        }
    }
}

@Composable
private fun Buttons() {
    val c = PodstashTheme.colors
    Specimen("Icon buttons, round buttons") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            ProvideContentColor(c.accent) {
                IconButton(PsIcon.Search, "Search", {})
                IconButton(PsIcon.More, "More", {})
            }
            RoundButton(PsIcon.Back, "Back", {})
            RoundButton(PsIcon.Check, "Subscribed", {}, subscribed = true, iconSize = 20.dp)
            RoundButton(PsIcon.Settings, "Settings", {}, iconSize = 22.dp)
            PlayCircleButton({})
        }
    }
    Specimen("Transport") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically) {
            SkipButton(forward = false, seconds = 15, onClick = {})
            PlayPauseButton(playing = false, onClick = {})
            SkipButton(forward = true, seconds = 45, onClick = {})
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayPauseButton(playing = true, onClick = {}, size = 46.dp, iconSize = 24.dp)
            QueueBadge(12, {})
        }
    }
    Specimen("Text buttons") {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlineButton("Account", {})
            DangerButton("Unfollow", {})
        }
    }
}

@Composable
private fun Controls() {
    Specimen("Toggle") {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Toggle(false, {})
            Toggle(true, {})
        }
    }
    Specimen("Segmented control") {
        SegmentedControl(listOf("all" to "All podcasts", "this" to "This podcast"), "this", {})
        SegmentedControl(listOf("mild" to "Mild", "medium" to "Medium", "max" to "Mad Max"), "mild", {}, compact = true)
    }
    Specimen("Stepper") {
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Stepper({}, {}, value = "1,1x")
            Stepper({}, {}, decrementEnabled = false)
        }
    }
    Specimen("Checkbox") {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Checkbox(false)
            Checkbox(true)
        }
    }
}

@Composable
private fun ScrubberAndTabs() {
    Specimen("Scrubber + times") {
        Scrubber(positionMs = 1_075_000, durationMs = 3_413_000, onScrubFinished = {})
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PsText("17:55", style = PodstashTheme.type.label, color = PodstashTheme.colors.textSecondary)
            PsText("-35:24", style = PodstashTheme.type.label, color = PodstashTheme.colors.textSecondary)
        }
        Scrubber(positionMs = 0, durationMs = 100, onScrubFinished = {})
        Scrubber(positionMs = 100, durationMs = 100, onScrubFinished = {})
    }
    Specimen("Tabs") {
        TextTabs(listOf("playing" to "Playing", "details" to "Details"), "playing", {})
    }
    Specimen("Toast") {
        Toast("Marked played, file deleted · playing next")
    }
}

@Composable
private fun SettingsRows() {
    SettingsGroup(title = "Player") {
        ToggleRow("Rewind on resume", true, {}, description = "Go back a few seconds when you resume after a pause")
        ToggleRow("Keep screen awake", false, {}, description = "The screen won't lock while the player is open and playing")
        StepperRow("Skip forward", "45 s · podcasts can override", {}, {})
        ValueRow("Playback effects", "Speed 1.1×, trim silence mild, volume boost on", onClick = {})
        ValueRow("Downloaded episodes", "34 episodes · 2.1 GB")
    }
    SettingsGroup {
        SegmentRow("Add to Up Next", listOf("TOP" to "Top", "BOTTOM" to "Bottom", "OFF" to "Off"), "BOTTOM", {
        }, description = "Where new episodes land in the queue")
        SettingsRow(
            "More or Less",
            description = "To top",
            descriptionAccent = true,
            leading = { Artwork("More or Less", 214f, Modifier.width(44.dp), cornerRadius = 6.dp, showTitle = false) },
        )
    }
    MenuRow(PsIcon.Chart, "Stats", {})
    MenuRow(PsIcon.Settings, "General", {}, chevron = true)
    MenuRow(PsIcon.Close, "Turn off", {}, danger = true, compact = true)
    Spacer(Modifier.height(12.dp))
    Footnote("Unfollowing deletes this podcast's downloads and removes its episodes from Up Next. Your listening stats are kept.")
}

@Composable
private fun CoverTiles() {
    Specimen("Library tiles (small grid) + badges") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(
                Triple("Zeit Verbrechen", 14f, 2),
                Triple("Darknet Diaries", 2f, 0),
                Triple("The Ancients", 178f, 99),
                Triple("More or Less", 214f, 140),
            )
                .forEach { (t, h, n) -> CoverTile(t, h, {}, unplayed = n, modifier = Modifier.weight(1f)) }
        }
    }
    Specimen("Large grid") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(Triple("Hardcore History", 350f, 6), Triple("99% Invisible", 56f, 1), Triple("Die Nachrichten", 212f, 3))
                .forEach { (t, h, n) -> CoverTile(t, h, {}, unplayed = n, titleSize = 14.sp, modifier = Modifier.weight(1f)) }
        }
    }
    Specimen("Audiobooks: not started, listening, finished") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CoverTile("Book One", 30f, {}, modifier = Modifier.weight(1f))
            CoverTile("Book Two", 120f, {}, bookProgress = 0.35f, modifier = Modifier.weight(1f))
            CoverTile("Book Three", 260f, {}, bookProgress = 1f, finished = true, modifier = Modifier.weight(1f))
            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun MiniPlayerAndNav() {
    Spacer(Modifier.height(16.dp))
    MiniPlayer(
        title = "A Problem Squared",
        hue = 188f,
        playing = false,
        progress = 0.31f,
        queueCount = 11,
        onOpen = {},
        onSkipBack = {},
        onPlayPause = {},
        onSkipForward = {},
        onQueue = {},
    )
    BottomNav(
        items =
            listOf(
                NavItem("library", PsIcon.Grid, "Podcasts"),
                NavItem("discover", PsIcon.Search, "Discover"),
                NavItem("upnext", PsIcon.UpNext, "Up Next"),
                NavItem("profile", PsIcon.User, "Profile"),
            ),
        selected = "library",
        onSelect = {},
    )
}

@Composable
private fun Bars() {
    TopBar("Podcasts") {
        IconButton(PsIcon.Search, "Search", {})
        IconButton(PsIcon.More, "More", {})
    }
    SubBar("Settings", {})
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun SheetSpecimen(style: SheetStyle) {
    androidx.compose.runtime.CompositionLocalProvider(LocalArtHue provides 188f) {
        Box(Modifier.fillMaxWidth().height(560.dp)) {
            Column(Modifier.padding(16.dp)) { PsText("Content behind the sheet", style = PodstashTheme.type.title) }
            // static panel + scrim: the enter animation itself is verified on the device
            Box(Modifier.matchParentSize().background(PodstashTheme.colors.scrim))
            SheetPanel(style = style, title = "Playback Effects", modifier = Modifier.align(Alignment.BottomCenter)) {
                SegmentedControl(listOf("all" to "All podcasts", "this" to "This podcast"), "this", {
                }, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
                FxRow(PsIcon.Gauge, sheetDivider(style)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FxName("Speed", Modifier.weight(1f))
                        Stepper({}, {}, value = "1,1x")
                    }
                }
                FxRow(PsIcon.Scissors, sheetDivider(style)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FxName("Trim Silence", Modifier.weight(1f))
                        Toggle(true, {})
                    }
                    SegmentedControl(listOf("mild" to "Mild", "medium" to "Medium", "max" to "Mad Max"), "mild", {
                    }, compact = true, modifier = Modifier.padding(top = 12.dp))
                }
            }
        }
    }
}
