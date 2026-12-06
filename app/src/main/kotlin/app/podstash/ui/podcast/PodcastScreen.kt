package app.podstash.ui.podcast

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.Checkbox
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.IconButton
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PlayCircleButton
import app.podstash.core.designsystem.component.ProvideContentColor
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.RoundButton
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.bottomBorder
import app.podstash.core.designsystem.component.topBorder
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.model.Episode
import app.podstash.core.model.Podcast
import app.podstash.ui.common.Format
import app.podstash.ui.common.LocalChromePadding
import app.podstash.ui.common.LocalSheetHost
import app.podstash.ui.common.LocalToaster

/** Podcast page with hero, details, episode list and multi-select (prototype `podcast()`). */
@Composable
fun PodcastScreen(
    podcastId: String,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (String) -> Unit,
    vm: PodcastViewModel = hiltViewModel<PodcastViewModel, PodcastViewModel.Factory>(key = podcastId) { it.create(podcastId) },
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val toast = LocalToaster.current
    val sheets = LocalSheetHost.current
    if (state.podcast?.isAudiobook == true) {
        AudiobookContent(state, onBack, onOpenSettings, onPlay) { e ->
            sheets.show(e.title) { dismiss -> ChapterSheet(e, vm, onPlay, dismiss) }
        }
        return
    }
    PodcastContent(
        state = state,
        onBack = onBack,
        onOpenSettings = onOpenSettings,
        onPlay = onPlay,
        actions =
            object : PodcastActions {
                override fun query(q: String) = vm.setQuery(q)

                override fun toggleShowPlayed() = vm.toggleShowPlayed()

                override fun toggleDetails() = vm.toggleDetails()

                override fun longPress(id: String) = vm.startSelection(id)

                override fun toggleSelect(id: String) = vm.toggleSelection(id)

                override fun exitSelection() = vm.clearSelection()

                override fun selectionPlayed() {
                    vm.markSelectedPlayed { toast("$it marked played") }
                }

                override fun selectionQueue() {
                    vm.queueSelected { toast("$it added to Up Next") }
                }

                override fun selectionRemoveDownload() {
                    vm.removeSelectedDownloads { toast("$it downloads removed") }
                }

                override fun selectionMenu() =
                    sheets.show("Selection") { dismiss ->
                        MenuRow(PsIcon.CheckCircle, "Select all", {
                            vm.selectAll()
                            dismiss()
                        }, compact = true)
                        MenuRow(PsIcon.Refresh, "Mark as unplayed", {
                            vm.markSelectedUnplayed { toast("$it marked unplayed") }
                            dismiss()
                        }, compact = true)
                    }

                override fun subscribedTapped() = toast("Unfollow lives on the podcast settings page")

                override fun openEpisode(e: Episode) = sheets.show(e.title) { dismiss -> EpisodeSheet(e, vm, onPlay, dismiss) }
            },
    )
}

interface PodcastActions {
    fun query(q: String)

    fun toggleShowPlayed()

    fun toggleDetails()

    fun longPress(id: String)

    fun toggleSelect(id: String)

    fun exitSelection()

    fun selectionPlayed()

    fun selectionQueue()

    fun selectionRemoveDownload()

    fun selectionMenu()

    fun subscribedTapped()

    fun openEpisode(e: Episode)
}

@Composable
fun PodcastContent(
    state: PodcastState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (String) -> Unit,
    actions: PodcastActions,
) {
    val p = state.podcast ?: return
    val hue = p.artHue ?: 210f
    androidx.compose.runtime.CompositionLocalProvider(LocalArtHue provides hue) {
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
                item(key = "hero") { Hero(p, hue, state.detailsExpanded, onBack, onOpenSettings, actions) }
                item(key = "details") {
                    AnimatedVisibility(state.detailsExpanded) { Details(p, state.nextEpisodeHint) }
                }
                item(key = "episodes-head") { EpisodesHeader(state, actions) }
                items(state.visible, key = { it.id }) { e ->
                    EpisodeRow(
                        e = e,
                        selecting = state.selecting,
                        selected = e.id in state.selection,
                        playing = state.playing && e.id == state.playingId,
                        queued = e.id in state.queued,
                        onClick = { if (state.selecting) actions.toggleSelect(e.id) else actions.openEpisode(e) },
                        onLongClick = { if (!state.selecting) actions.longPress(e.id) },
                        onPlay = { onPlay(e.id) },
                    )
                }
            }
            AnimatedVisibility(state.selecting, modifier = Modifier.align(Alignment.TopCenter)) {
                SelectionBar(state.selection.size, actions)
            }
        }
    }
}

@Composable
private fun Hero(
    p: Podcast,
    hue: Float,
    expanded: Boolean,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    actions: PodcastActions,
) {
    val c = PodstashTheme.colors
    Box(Modifier.fillMaxWidth()) {
        HeroGlow(hue)
        Column(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundButton(PsIcon.Back, "Back", onBack)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoundButton(PsIcon.Check, "Subscribed", actions::subscribedTapped, subscribed = true, iconSize = 20.dp)
                    RoundButton(PsIcon.Settings, "Podcast settings", onOpenSettings, iconSize = 22.dp)
                }
            }
            Artwork(
                title = p.title,
                hue = hue,
                imageUrl = p.artworkUrl,
                titleSize = 22.sp,
                modifier =
                    Modifier
                        .padding(bottom = 16.dp)
                        .width(190.dp)
                        .dropShadow(
                            RoundedCornerShape(Radius.art),
                            Shadow(40.dp, Color.Black.copy(alpha = 0.4f), offset = DpOffset(0.dp, 10.dp)),
                        ),
            )
            Row {
                p.category?.let { PsText("$it · ", style = PodstashTheme.type.label, color = c.textSecondary) }
                PsText(p.author, style = PodstashTheme.type.label, color = c.accent, maxLines = 1)
            }
            Row(
                Modifier.padding(vertical = 8.dp).clickable(interactionSource = null, indication = null, onClick = actions::toggleDetails),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PsText(
                    p.title,
                    style = PodstashTheme.type.title.copy(fontSize = 26.sp, lineHeight = (26 * 1.2).sp),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Icon(if (expanded) PsIcon.ChevronUp else PsIcon.ChevronDown, size = 20.dp)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** `.hero::before`: two blurred radial blobs tinted from the artwork, behind the hero (podcast and book page). */
@Composable
internal fun HeroGlow(hue: Float) {
    val c = PodstashTheme.colors
    val (glowA, glowB) = c.heroGlow(hue)
    Box(
        Modifier
            .fillMaxWidth()
            // .hero::before is absolutely positioned (inset -40px top, 420px tall): it must not take layout space
            .layout { measurable, constraints ->
                val h = 420.dp.roundToPx()
                val placeable = measurable.measure(constraints.copy(minHeight = h, maxHeight = h))
                layout(placeable.width, 0) { placeable.place(0, -40.dp.roundToPx()) }
            }
            .blur(10.dp)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(glowA, Color.Transparent),
                        Offset(size.width * 0.3f, size.height * 0.3f),
                        size.width * 0.7f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(glowB, Color.Transparent),
                        Offset(size.width * 0.8f, size.height * 0.2f),
                        size.width * 0.6f,
                    ),
                )
            },
    )
}

@Composable
private fun Details(
    p: Podcast,
    nextHint: String?,
) {
    val c = PodstashTheme.colors
    Column {
        val text = HtmlCompat.fromHtml(p.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
        if (text.isNotEmpty()) PsText(text, style = PodstashTheme.type.body, maxLines = 6, modifier = Modifier.padding(horizontal = 16.dp))
        Column(
            Modifier.padding(
                16.dp,
            ).fillMaxWidth().border(1.dp, c.divider, RoundedCornerShape(Radius.card)).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (p.author.isNotBlank()) InfoRow(PsIcon.Mic, p.author, link = true)
            p.websiteUrl?.let { InfoRow(PsIcon.Link, it.removePrefix("https://").removePrefix("http://").removeSuffix("/"), link = true) }
            nextHint?.let { InfoRow(PsIcon.Clock, it, link = false) }
        }
    }
}

@Composable
private fun InfoRow(
    icon: PsIcon,
    text: String,
    link: Boolean,
) {
    val c = PodstashTheme.colors
    Row(
        Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, tint = c.textSecondary)
        PsText(text, color = if (link) c.accent else c.text, maxLines = 1)
    }
}

@Composable
private fun EpisodesHeader(
    state: PodcastState,
    actions: PodcastActions,
) {
    val c = PodstashTheme.colors
    var query by rememberSaveable { mutableStateOf(state.query) }
    Column {
        SectionTitle("Episodes", Modifier.padding(top = 8.dp))
        Row(Modifier.padding(start = 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(c.surface).padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(PsIcon.Search, size = 20.dp, tint = c.textSecondary)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) PsText("Search episodes", color = c.textSecondary, maxLines = 1)
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            query = it
                            actions.query(it)
                        },
                        singleLine = true,
                        textStyle = PodstashTheme.type.body.copy(color = c.text),
                        cursorBrush = SolidColor(c.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Row(
            Modifier.padding(top = 12.dp).fillMaxWidth().topBorder(c.divider).bottomBorder(c.divider).padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PsText(
                "${state.episodes.size} episodes · ${state.playedCount} played",
                style = PodstashTheme.type.label,
                color = c.textSecondary,
            )
            PsText(
                if (state.showPlayed) "Hide played" else "Show played",
                style = PodstashTheme.type.label.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.04.em),
                color = c.accent,
                modifier = Modifier.clickable(interactionSource = null, indication = null, onClick = actions::toggleShowPlayed),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EpisodeRow(
    e: Episode,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onPlay: () -> Unit,
    playing: Boolean = false,
    queued: Boolean = false,
) {
    val c = PodstashTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) c.selectedRow else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .bottomBorder(c.divider)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (selecting) Checkbox(selected)
        Column(Modifier.weight(1f)) {
            PsText(Format.date(e.publishedAt), style = PodstashTheme.type.overline, color = c.textSecondary)
            PsText(
                e.title,
                style = PodstashTheme.type.body,
                color = if (e.isPlayed) c.textTertiary else c.text,
                maxLines = 3,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (queued) Icon(PsIcon.UpNext, size = 18.dp, tint = c.accent)
                if (e.isDownloaded) Icon(PsIcon.Downloaded, size = 18.dp, tint = c.success)
                PsText(
                    when {
                        e.isPlayed -> "Played"
                        e.durationMs > 0 -> Format.minutes(e.durationMs - e.positionMs) + if (e.positionMs > 0) " left" else ""
                        else -> ""
                    },
                    style = PodstashTheme.type.label,
                    color = c.textSecondary,
                )
            }
        }
        if (!selecting) {
            PlayCircleButton(
                onPlay,
                playing = playing,
                progress = if (!e.isPlayed && e.positionMs > 0 && e.durationMs > 0) e.positionMs.toFloat() / e.durationMs else null,
            )
        }
    }
}

@Composable
private fun SelectionBar(
    count: Int,
    actions: PodcastActions,
) {
    val c = PodstashTheme.colors
    Row(
        Modifier.fillMaxWidth().background(c.selectionBar).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ProvideContentColor(c.textOnAccent) {
            IconButton(PsIcon.Back, "Exit selection", actions::exitSelection)
            PsText(count.toString(), style = PodstashTheme.type.title, modifier = Modifier.weight(1f).padding(start = 8.dp))
            IconButton(PsIcon.Close, "Remove download", actions::selectionRemoveDownload)
            IconButton(PsIcon.CheckCircle, "Mark as played", actions::selectionPlayed)
            IconButton(PsIcon.ListPlus, "Add to Up Next", actions::selectionQueue)
            IconButton(PsIcon.More, "More", actions::selectionMenu)
        }
    }
}

/** Tapping an episode row: notes and actions (not in the prototype; see design/FLOWS.md). */
@Composable
private fun EpisodeSheet(
    e: Episode,
    vm: PodcastViewModel,
    onPlay: (String) -> Unit,
    dismiss: () -> Unit,
) {
    val c = PodstashTheme.colors
    val notes = HtmlCompat.fromHtml(e.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
    PsText(
        listOfNotNull(Format.date(e.publishedAt), Format.minutes(e.durationMs).takeIf { e.durationMs > 0 }).joinToString(" · "),
        style = PodstashTheme.type.overline,
        color = c.textSecondary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
    if (notes.isNotEmpty()) {
        Box(Modifier.heightIn(max = 220.dp).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            PsText(notes, style = PodstashTheme.type.label, color = c.textSecondary)
        }
        Spacer(Modifier.height(12.dp))
    }
    MenuRow(PsIcon.Play, "Play", {
        onPlay(e.id)
        dismiss()
    }, compact = true)
    MenuRow(PsIcon.ListPlus, "Play next", {
        vm.addToQueue(e.id, top = true)
        dismiss()
    }, compact = true)
    MenuRow(PsIcon.UpNext, "Add to end of Up Next", {
        vm.addToQueue(e.id, top = false)
        dismiss()
    }, compact = true)
    if (e.isPlayed) {
        MenuRow(PsIcon.Refresh, "Mark as unplayed", {
            vm.markUnplayed(e.id)
            dismiss()
        }, compact = true)
    } else {
        MenuRow(PsIcon.CheckCircle, "Mark as played", {
            vm.markPlayed(e.id)
            dismiss()
        }, compact = true)
    }
    MenuRow(PsIcon.Archive, "Mark this and all older as played", {
        vm.markThisAndOlder(e.id)
        dismiss()
    }, compact = true)
    if (e.isDownloaded) {
        MenuRow(PsIcon.Close, "Remove download", {
            vm.removeDownload(e.id)
            dismiss()
        }, compact = true)
    } else {
        MenuRow(PsIcon.Download, "Download", {
            vm.download(e.id)
            dismiss()
        }, compact = true)
    }
}
