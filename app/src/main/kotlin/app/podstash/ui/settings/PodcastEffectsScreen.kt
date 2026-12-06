package app.podstash.ui.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podstash.core.designsystem.component.Footnote
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.SegmentRow
import app.podstash.core.designsystem.component.SettingsGroup
import app.podstash.core.designsystem.component.SettingsRow
import app.podstash.core.designsystem.component.Stepper
import app.podstash.core.designsystem.component.Toggle
import app.podstash.core.designsystem.component.ToggleRow
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.model.GlobalSettings
import app.podstash.core.model.Podcast
import app.podstash.core.model.SettingsPrecedence
import app.podstash.core.model.TrimSilence
import app.podstash.ui.common.Format

/**
 * Podcast settings → Playback effects: the podcast's own speed, trim silence and volume boost, without having to
 * play it first. Same rules as the player's "This podcast / All podcasts" switch.
 */
@Composable
fun PodcastEffectsScreen(
    podcastId: String,
    onBack: () -> Unit,
    vm: PodcastSettingsViewModel =
        hiltViewModel<PodcastSettingsViewModel, PodcastSettingsViewModel.Factory>(key = "effects-$podcastId") {
            it.create(podcastId)
        },
) {
    val p by vm.podcast.collectAsStateWithLifecycle()
    val s by vm.settings.collectAsStateWithLifecycle()
    val podcast = p ?: return
    PodcastEffectsContent(podcast, s, vm::setCustomEffects, vm::update, onBack)
}

@Composable
internal fun PodcastEffectsContent(
    podcast: Podcast,
    settings: GlobalSettings,
    setCustom: (Boolean) -> Unit,
    update: ((Podcast) -> Podcast) -> Unit,
    onBack: () -> Unit,
) {
    val c = PodstashTheme.colors
    val custom = podcast.overrides.hasCustomEffects
    val e = SettingsPrecedence.resolve(settings.defaultsFor(podcast), podcast)
    val book = podcast.isAudiobook

    fun edit(transform: (app.podstash.core.model.PlaybackOverrides) -> app.podstash.core.model.PlaybackOverrides) =
        update { it.copy(overrides = transform(it.overrides)) }

    SettingsPageScaffold("Playback effects", onBack) {
        SettingsGroup {
            ToggleRow(
                if (book) "Custom for this book" else "Custom for this podcast",
                custom,
                setCustom,
                description =
                    when {
                        custom -> "These effects apply only to ${podcast.title}"
                        book -> "Uses the effects for all audiobooks"
                        else -> "Uses the effects for all podcasts"
                    },
            )
        }
        if (custom) {
            SettingsGroup {
                SettingsRow(
                    "Speed",
                    leading = { Icon(PsIcon.Gauge, tint = c.textSecondary) },
                    trailing = {
                        Stepper(
                            onDecrement = { edit { o -> o.copy(speed = SettingsPrecedence.clampSpeed(e.speed - 0.1f)) } },
                            onIncrement = { edit { o -> o.copy(speed = SettingsPrecedence.clampSpeed(e.speed + 0.1f)) } },
                            value = Format.speed(e.speed),
                            decrementEnabled = e.speed > SettingsPrecedence.MIN_SPEED,
                            incrementEnabled = e.speed < SettingsPrecedence.MAX_SPEED,
                        )
                    },
                )
                val trimOn = e.trimSilence != TrimSilence.OFF
                SettingsRow(
                    "Trim silence",
                    onClick = { edit { o -> o.copy(trimSilence = if (trimOn) TrimSilence.OFF else TrimSilence.MILD) } },
                    leading = { Icon(PsIcon.Scissors, tint = c.textSecondary) },
                    trailing = { Toggle(trimOn, null) },
                )
                if (trimOn) {
                    SegmentRow(
                        "Trim level",
                        listOf(TrimSilence.MILD to "Mild", TrimSilence.MEDIUM to "Medium", TrimSilence.MAX to "Mad Max"),
                        e.trimSilence,
                        { level -> edit { o -> o.copy(trimSilence = level) } },
                        modifier = Modifier.padding(start = 40.dp),
                    )
                }
                SettingsRow(
                    "Volume boost",
                    description = "Voices sound louder",
                    onClick = { edit { o -> o.copy(volumeBoost = !e.volumeBoost) } },
                    leading = { Icon(PsIcon.Volume, tint = c.textSecondary) },
                    trailing = { Toggle(e.volumeBoost, null) },
                )
            }
        } else {
            val trim =
                if (e.trimSilence ==
                    TrimSilence.OFF
                ) {
                    "off"
                } else {
                    e.trimSilence.name.lowercase().let { if (it == "max") "mad max" else it }
                }
            Footnote(
                (if (book) "All audiobooks" else "All podcasts") + ": speed ${Format.speedShort(
                    e.speed,
                )}, trim silence $trim, volume boost ${if (e.volumeBoost) "on" else "off"}. " +
                    if (book) "Change these in Settings → Audiobooks." else "Change these from the player's effects sheet.",
                Modifier.padding(top = 16.dp),
            )
        }
    }
}
