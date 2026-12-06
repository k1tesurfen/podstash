package app.podstash.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.FxName
import app.podstash.core.designsystem.component.FxRow
import app.podstash.core.designsystem.component.IconButton
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PlayPauseButton
import app.podstash.core.designsystem.component.ProvideContentColor
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.QueueBadge
import app.podstash.core.designsystem.component.Scrubber
import app.podstash.core.designsystem.component.SegmentedControl
import app.podstash.core.designsystem.component.SheetStyle
import app.podstash.core.designsystem.component.SkipButton
import app.podstash.core.designsystem.component.Stepper
import app.podstash.core.designsystem.component.TextTabs
import app.podstash.core.designsystem.component.Toggle
import app.podstash.core.designsystem.component.sheetDivider
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.designsystem.theme.tabular
import app.podstash.core.model.PlaybackRules
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.model.SleepTimer
import app.podstash.core.model.TrimSilence
import app.podstash.core.playback.NowPlaying
import app.podstash.ui.common.Format
import app.podstash.ui.common.LocalSheetHost

/** Everything the player UI can do; implemented by the app view model. */
interface PlayerActions {
    fun collapse()

    fun openQueue()

    fun togglePlay()

    fun skipBack()

    fun skipForward()

    fun seekTo(ms: Long)

    fun goToPodcast()

    fun markPlayed()

    fun removeDownload()

    fun sleep(minutes: Int)

    fun sleepEndOfEpisode()

    fun sleepOff()

    fun effectsScope(thisPodcast: Boolean)

    fun speed(delta: Float)

    fun trim(level: TrimSilence)

    fun boost(on: Boolean)
}

/** Full player (prototype `player()`): Playing and Details tabs, transport, effects / sleep / menu sheets. */
@Composable
fun PlayerScreen(
    nowState: State<NowPlaying>,
    queueCount: Int,
    adjustedRemaining: Boolean,
    savedBySilenceMs: State<Long>,
    actions: PlayerActions,
) {
    val now = nowState.value
    val item = now.item ?: return
    val c = PodstashTheme.colors
    val hue = LocalArtHue.current
    val sheets = LocalSheetHost.current
    var tab by rememberSaveable { mutableStateOf("playing") }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableLongStateOf(0L) }
    var dragY by remember { mutableStateOf(0f) }
    val position = if (scrubbing) scrubMs else now.positionMs
    val remaining = PlaybackRules.remainingMs(position, now.durationMs, now.effective.speed, now.effective.outroSkipMs, adjustedRemaining)

    Column(
        Modifier
            .fillMaxSize()
            .background(c.playerBackground(hue))
            .pointerInput(Unit) {
                // swipe down to collapse
                detectVerticalDragGestures(onDragEnd = {
                    if (dragY > 160) actions.collapse()
                    dragY = 0f
                }) { _, dy -> dragY += dy }
            }
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IconButton(PsIcon.ChevronDown, "Collapse player", actions::collapse)
            TextTabs(listOf("playing" to "Playing", "details" to "Details"), tab, { tab = it })
            Spacer(Modifier.weight(1f))
            QueueBadge(queueCount, actions::openQueue)
        }
        Column(Modifier.weight(1f).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            if (tab == "playing") {
                Spacer(Modifier.weight(1f))
                Artwork(
                    item.podcastTitle,
                    hue,
                    imageUrl = item.artworkUrl,
                    cornerRadius = Radius.card,
                    titleSize = 40.sp,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                )
                PsText(
                    item.episode.title,
                    style = PodstashTheme.type.title,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                PsText(
                    item.podcastTitle,
                    style = PodstashTheme.type.bodyStrong,
                    color = c.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 16.dp),
                )
                Scrubber(
                    positionMs = position,
                    durationMs = now.durationMs,
                    onScrub = {
                        scrubbing = true
                        scrubMs = it
                    },
                    onScrubFinished = {
                        scrubbing = false
                        actions.seekTo(it)
                    },
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    PsText(Format.clock(position), style = PodstashTheme.type.label.tabular(), color = c.textSecondary)
                    PsText("-${Format.clock(remaining)}", style = PodstashTheme.type.label.tabular(), color = c.textSecondary)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 20.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SkipButton(forward = false, seconds = now.effective.skipBackSec, onClick = actions::skipBack)
                    PlayPauseButton(playing = now.playing, onClick = actions::togglePlay)
                    SkipButton(forward = true, seconds = now.effective.skipForwardSec, onClick = actions::skipForward)
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.tintSurface(hue)).padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                ) {
                    ProvideContentColor(c.textSecondary) {
                        IconButton(PsIcon.Gauge, "Playback effects", {
                            sheets.show("Playback Effects", SheetStyle.Tinted) {
                                EffectsSheet(nowState.value, savedBySilenceMs.value, actions)
                            }
                        }, tint = c.toggle)
                        IconButton(
                            PsIcon.Sleep,
                            "Sleep timer",
                            {
                                sheets.show(sleepTitle(now.sleepTimer, now.isAudiobook), SheetStyle.Tinted) { dismiss ->
                                    SleepSheet(
                                        nowState.value.sleepTimer,
                                        actions,
                                        audiobook = nowState.value.isAudiobook,
                                        dismiss = dismiss,
                                    )
                                }
                            },
                            tint = if (now.sleepTimer !is SleepTimer.Off) c.toggle else c.textSecondary,
                        )
                        IconButton(PsIcon.More, "More", {
                            sheets.show(if (now.isAudiobook) "Chapter" else "Episode", SheetStyle.Tinted) { dismiss ->
                                PlayerMenu(actions, audiobook = now.isAudiobook, dismiss = dismiss)
                            }
                        })
                    }
                }
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
                    PsText(item.episode.title, style = PodstashTheme.type.headline, modifier = Modifier.padding(bottom = 8.dp))
                    val notes = HtmlCompat.fromHtml(item.episode.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
                    PsText(
                        notes.ifEmpty { "No show notes for this episode." },
                        color = c.textSecondary,
                        style =
                            PodstashTheme.type.body.copy(
                                lineHeight =
                                    (
                                        16 *
                                            1.55
                                    ).sp,
                            ),
                    )
                }
            }
        }
    }
}

private fun sleepTitle(
    t: SleepTimer,
    audiobook: Boolean,
) = when (t) {
    is SleepTimer.Running -> "Sleep timer · ${((t.endsAtMs - System.currentTimeMillis()) / 60_000 + 1).coerceAtLeast(1)} min left"
    SleepTimer.EndOfEpisode -> if (audiobook) "Sleep timer · end of chapter" else "Sleep timer · end of episode"
    else -> "Sleep timer"
}

@Composable
internal fun EffectsSheet(
    now: NowPlaying,
    savedBySilenceMs: Long,
    actions: PlayerActions,
) {
    val e = now.effective
    val thisPodcast = now.podcast?.overrides?.hasCustomEffects == true
    val divider = sheetDivider(SheetStyle.Tinted)
    SegmentedControl(
        if (now.isAudiobook) {
            listOf(false to "All audiobooks", true to "This book")
        } else {
            listOf(
                false to "All podcasts",
                true to "This podcast",
            )
        },
        thisPodcast,
        actions::effectsScope,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
    )
    FxRow(PsIcon.Gauge, divider) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FxName("Speed", Modifier.weight(1f))
            Stepper(
                onDecrement = { actions.speed(-0.1f) },
                onIncrement = { actions.speed(0.1f) },
                value = Format.speed(e.speed),
                decrementEnabled = e.speed > SettingsPrecedence.MIN_SPEED,
                incrementEnabled = e.speed < SettingsPrecedence.MAX_SPEED,
            )
        }
    }
    FxRow(PsIcon.Scissors, divider) {
        val on = e.trimSilence != TrimSilence.OFF
        Row(verticalAlignment = Alignment.CenterVertically) {
            FxName("Trim Silence", Modifier.weight(1f))
            Toggle(on, { actions.trim(if (it) TrimSilence.MILD else TrimSilence.OFF) })
        }
        if (on) {
            SegmentedControl(
                listOf(TrimSilence.MILD to "Mild", TrimSilence.MEDIUM to "Medium", TrimSilence.MAX to "Mad Max"),
                e.trimSilence,
                actions::trim,
                compact = true,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        PsText(
            "In total you have saved ${Format.spelledOut(savedBySilenceMs)} using this feature.",
            style = PodstashTheme.type.label,
            color = PodstashTheme.colors.textSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    FxRow(PsIcon.Volume, divider) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FxName("Volume Boost", Modifier.weight(1f))
            Toggle(e.volumeBoost, actions::boost)
        }
        PsText(
            "Voices sound louder",
            style = PodstashTheme.type.label,
            color = PodstashTheme.colors.textSecondary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
internal fun SleepSheet(
    timer: SleepTimer,
    actions: PlayerActions,
    audiobook: Boolean = false,
    dismiss: () -> Unit,
) {
    val divider = sheetDivider(SheetStyle.Tinted)
    SleepTimer.PRESETS_MIN.forEach { m ->
        MenuRow(PsIcon.Clock, "$m minutes", {
            actions.sleep(m)
            dismiss()
        }, divider = divider, compact = true)
    }
    // while a book plays, "end of episode" is the end of the chapter (design/AUDIOBOOKS.md)
    MenuRow(PsIcon.Sleep, if (audiobook) "End of chapter" else "End of episode", {
        actions.sleepEndOfEpisode()
        dismiss()
    }, divider = divider, compact = true)
    if (timer !is SleepTimer.Off && timer !is SleepTimer.Expired) {
        MenuRow(PsIcon.Close, "Turn off", {
            actions.sleepOff()
            dismiss()
        }, danger = true, divider = divider, compact = true)
    }
}

@Composable
internal fun PlayerMenu(
    actions: PlayerActions,
    audiobook: Boolean = false,
    dismiss: () -> Unit,
) {
    val divider = sheetDivider(SheetStyle.Tinted)
    MenuRow(PsIcon.ChevronRight, if (audiobook) "Go to book" else "Go to podcast", {
        dismiss()
        actions.goToPodcast()
    }, divider = divider, compact = true)
    MenuRow(PsIcon.CheckCircle, "Mark as played", {
        dismiss()
        actions.markPlayed()
    }, divider = divider, compact = true)
    // chapters stay on the phone until the book is removed
    if (!audiobook) {
        MenuRow(PsIcon.Close, "Remove download", {
            dismiss()
            actions.removeDownload()
        }, divider = divider, compact = true)
    }
}
