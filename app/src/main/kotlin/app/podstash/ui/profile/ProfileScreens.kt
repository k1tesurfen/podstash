package app.podstash.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.podstash.core.data.repository.EpisodeRepository
import app.podstash.core.data.repository.PodcastRepository
import app.podstash.core.data.repository.StatsRepository
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.SubBar
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.model.ListeningDay
import app.podstash.core.model.StatsSummary
import app.podstash.core.model.heatLevel
import app.podstash.ui.common.EmptyState
import app.podstash.ui.common.Format
import app.podstash.ui.common.LocalChromePadding
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import javax.inject.Inject

data class StatsState(
    val summary: StatsSummary = StatsSummary.of(emptyList()),
    val days: Map<LocalDate, ListeningDay> = emptyMap(),
    val podcastCount: Int = 0,
    /** Lifetime totals imported from other apps (already included in [summary]). */
    val imported: List<app.podstash.core.model.ImportedStats> = emptyList(),
)

@HiltViewModel
class StatsViewModel
    @Inject
    constructor(
        stats: StatsRepository,
        podcasts: PodcastRepository,
    ) : ViewModel() {
        val state =
            combine(
                stats.observeDays(),
                stats.observeImported(),
                podcasts.observeLibrary().map { l -> l.count { !it.podcast.isAudiobook } },
            ) { days, imported, count ->
                StatsState(StatsSummary.of(days, imported), days.associateBy { it.date }, count, imported)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsState())
    }

/** Profile tab: summary numbers and the way into stats, downloads and settings. */
@Composable
fun ProfileScreen(
    onStats: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
    vm: StatsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    ProfileContent(state, onStats, onDownloads, onSettings)
}

@Composable
fun ProfileContent(
    state: StatsState,
    onStats: () -> Unit,
    onDownloads: () -> Unit,
    onSettings: () -> Unit,
) {
    val c = PodstashTheme.colors
    LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PsText("Profile", style = PodstashTheme.type.display)
            }
        }
        item {
            Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.SpaceAround) {
                Trio(state.podcastCount.toString(), "Podcasts")
                Trio((state.summary.listenedMs / 86_400_000).toString(), "Days listened")
                Trio((state.summary.totalSavedMs / 86_400_000).toString(), "Days saved")
            }
        }
        item { MenuRow(PsIcon.Chart, "Stats", onStats) }
        item { MenuRow(PsIcon.Download, "Downloads", onDownloads) }
        item { MenuRow(PsIcon.Settings, "Settings", onSettings) }
    }
}

@Composable
private fun Trio(
    value: String,
    label: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PsText(
            value,
            style = PodstashTheme.type.display.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 28.sp),
            modifier = Modifier.padding(bottom = 8.dp),
        )
        PsText(label, style = PodstashTheme.type.overline, color = PodstashTheme.colors.textSecondary, uppercase = true)
    }
}

/** Stats (prototype `stats()`, design round 1): total, activity heatmap, time saved by feature, total saved. */
@Composable
fun StatsScreen(
    onBack: () -> Unit,
    vm: StatsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    StatsContent(state, onBack, LocalDate.now())
}

@Composable
fun StatsContent(
    state: StatsState,
    onBack: () -> Unit,
    today: LocalDate,
) {
    val c = PodstashTheme.colors
    val s = state.summary
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.background(c.surface)) { SubBar("Stats", onBack) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
            item {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp)) {
                    PsText("You've listened for", style = PodstashTheme.type.body.copy(fontSize = 18.sp))
                    PsText(
                        Format.longDuration(s.listenedMs),
                        style = PodstashTheme.type.display.copy(fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp),
                        color = c.accent,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                    // design/AUDIOBOOKS.md: books count in every number; this line shows the split
                    if (s.audiobookListenedMs >= 60_000) {
                        PsText(
                            "of which ${Format.hoursTotal(s.audiobookListenedMs)} audiobooks",
                            style = PodstashTheme.type.body.copy(fontSize = 18.sp),
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    PsText(funFact(s.listenedMs), color = c.textSecondary)
                }
            }
            item { Heatmap(state.days, today) }
            item { SectionTitle("Time saved by") }
            item {
                Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatCard(PsIcon.Forward, Format.compactDuration(s.skippedMs), "Skipping", Modifier.weight(1f))
                        StatCard(
                            PsIcon.Gauge,
                            Format.compactDuration(s.savedBySpeedMs.coerceAtLeast(0)),
                            "Variable speed",
                            Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StatCard(PsIcon.Scissors, Format.compactDuration(s.savedBySilenceMs), "Trim silence", Modifier.weight(1f))
                        StatCard(
                            PsIcon.Shuffle,
                            Format.compactDuration(s.autoSkippedMs),
                            "Auto skipping (intros/outros)",
                            Modifier.weight(1f),
                        )
                    }
                }
            }
            item {
                Row(
                    Modifier.padding(
                        start = 16.dp,
                        end = 16.dp,
                        top = 12.dp,
                        bottom = 24.dp,
                    ).fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.surface).padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    PsText("Total saved", style = PodstashTheme.type.label, color = c.textSecondary)
                    PsText(
                        Format.longDuration(s.totalSavedMs),
                        style = PodstashTheme.type.title.copy(fontWeight = FontWeight.Bold),
                        color = c.accent,
                    )
                }
            }
            if (state.imported.isNotEmpty()) {
                item {
                    val text =
                        state.imported.joinToString(" ") { i ->
                            "Includes ${Format.longDuration(i.listenedMs)} listened in ${i.source} up to ${i.asOf}."
                        }
                    app.podstash.core.designsystem.component.Footnote("$text The activity heatmap starts with podstash.")
                }
            }
        }
    }
}

private fun funFact(listenedMs: Long): String {
    val hours = listenedMs / 3_600_000.0
    return when {
        hours < 1 -> "Press play: the numbers start counting from your first episode."
        else -> "During which time you shed ${"%,d".format(Locale.US, (hours * 25_000).toLong())} skin cells. Eww!"
    }
}

@Composable
private fun StatCard(
    icon: PsIcon,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    Column(modifier.clip(RoundedCornerShape(Radius.card)).background(c.surface).padding(16.dp)) {
        Icon(icon, size = 22.dp, tint = c.accent, modifier = Modifier.padding(bottom = 8.dp))
        PsText(value, style = PodstashTheme.type.title.copy(fontWeight = FontWeight.Bold))
        PsText(label, style = PodstashTheme.type.label, color = c.textSecondary)
    }
}

/** 20 weeks × 7 days, Monday on top; month labels above the first week of each month. */
@Composable
private fun Heatmap(
    days: Map<LocalDate, ListeningDay>,
    today: LocalDate,
) {
    val c = PodstashTheme.colors
    val weeks = 20
    val start = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks((weeks - 1).toLong())
    val max = days.values.filter { !it.date.isBefore(start) }.maxOfOrNull { it.listenedMs } ?: 0
    val cell = 12.dp
    val gap = 4.dp
    Column(Modifier.padding(16.dp)) {
        PsText(
            "Listening activity",
            style = PodstashTheme.type.overline,
            color = c.textSecondary,
            uppercase = true,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Spacer(Modifier.height(16.dp))
                listOf("", "Tue", "", "Thu", "", "Sat", "").forEach {
                    PsText(
                        it,
                        style = PodstashTheme.type.caption.copy(lineHeight = 12.sp),
                        color = c.textSecondary,
                        modifier = Modifier.height(cell),
                    )
                }
            }
            Column {
                Row(Modifier.height(16.dp).padding(bottom = 4.dp)) {
                    (0 until weeks).forEach { w ->
                        val weekStart = start.plusWeeks(w.toLong())
                        val label =
                            if (w == 0 ||
                                weekStart.month != weekStart.minusWeeks(1).month
                            ) {
                                weekStart.month.getDisplayName(TextStyle.SHORT, Locale.UK)
                            } else {
                                ""
                            }
                        Box(Modifier.width(cell + gap)) {
                            PsText(
                                label,
                                style = PodstashTheme.type.caption,
                                color = c.textSecondary,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                                modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    (0 until weeks).forEach { w ->
                        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                            (0 until 7).forEach { d ->
                                val date = start.plusWeeks(w.toLong()).plusDays(d.toLong())
                                val level = if (date.isAfter(today)) -1 else heatLevel(days[date]?.listenedMs ?: 0, max)
                                Box(
                                    Modifier.size(cell).clip(RoundedCornerShape(3.dp)).background(
                                        if (level <
                                            0
                                        ) {
                                            c.bg
                                        } else {
                                            c.heatLevels[level]
                                        },
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PsText("Less", style = PodstashTheme.type.caption, color = c.textSecondary)
            c.heatLevels.forEach { Box(Modifier.size(cell).clip(RoundedCornerShape(3.dp)).background(it)) }
            PsText("More", style = PodstashTheme.type.caption, color = c.textSecondary)
        }
    }
}

@HiltViewModel
class DownloadsViewModel
    @Inject
    constructor(
        episodes: EpisodeRepository,
        private val podcasts: PodcastRepository,
    ) : ViewModel() {
        val items =
            combine(episodes.observeDownloadedItems(), podcasts.observeLibrary()) { eps, _ -> eps }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

/** Profile → Downloads: every downloaded episode (not in the prototype; see design/FLOWS.md). */
@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
    vm: DownloadsViewModel = hiltViewModel(),
) {
    val items by vm.items.collectAsStateWithLifecycle()
    DownloadsContent(items, onBack, onPlay)
}

@Composable
internal fun DownloadsContent(
    items: List<app.podstash.core.model.EpisodeItem>?,
    onBack: () -> Unit,
    onPlay: (String) -> Unit,
) {
    val c = PodstashTheme.colors
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.background(c.surface)) { SubBar("Downloads", onBack) }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
            if (items?.isEmpty() == true) {
                item {
                    EmptyState(
                        PsIcon.Download,
                        "Nothing downloaded",
                        "New episodes download automatically (Settings → Auto download).",
                        modifier = Modifier.padding(top = 64.dp),
                    )
                }
            }
            items(items.orEmpty(), key = {
                it.episode.id
            }) { item -> app.podstash.ui.upnext.QueueRow(item, onClick = { onPlay(item.episode.id) }, handle = null) }
        }
    }
}
