package app.podstash.ui.podcast

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.text.HtmlCompat
import app.podstash.core.designsystem.component.Artwork
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.PlayCircleButton
import app.podstash.core.designsystem.component.ProgressLine
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.component.RoundButton
import app.podstash.core.designsystem.component.SectionTitle
import app.podstash.core.designsystem.component.bottomBorder
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.model.BookProgress
import app.podstash.core.model.Episode
import app.podstash.core.model.Podcast
import app.podstash.ui.common.Format
import app.podstash.ui.common.LocalChromePadding

/**
 * Book page (design/AUDIOBOOKS.md): the podcast page's look (cover + glow, author, narrator, description) plus the
 * overall progress, a Continue button and the chapters in book order, played ones dimmed.
 */
@Composable
fun AudiobookContent(
    state: PodcastState,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (String) -> Unit,
    onListenAgain: () -> Unit = {},
    onOpenChapter: (Episode) -> Unit,
) {
    val p = state.podcast ?: return
    val hue = p.artHue ?: 210f
    var expanded by rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalArtHue provides hue) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = LocalChromePadding.current) {
            item(key = "hero") {
                Box(Modifier.fillMaxWidth()) {
                    HeroGlow(hue)
                    BookHero(p, hue, state.book, state.continueChapter, onBack, onOpenSettings, onPlay, onListenAgain)
                }
            }
            item(key = "description") { Description(p, expanded) { expanded = !expanded } }
            item(key = "chapters-head") {
                SectionTitle("Chapters", Modifier.padding(top = 8.dp), trailing = state.book?.let { "${it.chapterCount}" })
            }
            items(state.chapters, key = { it.id }) { e ->
                val current = e.id == state.playingId
                ChapterRow(e, current, playing = current && state.playing, onClick = { onOpenChapter(e) }, onPlay = { onPlay(e.id) })
            }
        }
    }
}

@Composable
private fun BookHero(
    p: Podcast,
    hue: Float,
    book: BookProgress?,
    next: Episode?,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlay: (String) -> Unit,
    onListenAgain: () -> Unit,
) {
    val c = PodstashTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            RoundButton(PsIcon.Back, "Back", onBack)
            RoundButton(PsIcon.Settings, "Book settings", onOpenSettings, iconSize = 22.dp)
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
        if (p.author.isNotBlank()) {
            PsText(p.author, style = PodstashTheme.type.label, color = c.accent, maxLines = 1, textAlign = TextAlign.Center)
        }
        PsText(
            p.title,
            style = PodstashTheme.type.title.copy(fontSize = 26.sp, lineHeight = (26 * 1.2).sp),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        val meta =
            listOfNotNull(
                p.narrator.takeIf { it.isNotBlank() }?.let { "Read by $it" },
                p.series?.let { s -> p.seriesNumber?.let { "$s ${Format.number(it)}" } ?: s },
                p.year?.toString(),
            )
        if (meta.isNotEmpty()) {
            PsText(meta.joinToString(" · "), style = PodstashTheme.type.label, color = c.textSecondary, textAlign = TextAlign.Center)
        }
        if (book != null) Progress(book, Modifier.padding(top = 20.dp))
        if (next != null) {
            val label = if (book?.started == true) "Continue" else "Play"
            ContinueButton("$label · ${next.title}", Modifier.padding(top = 16.dp)) { onPlay(next.id) }
        } else if (book?.finished == true) {
            // design/FLOWS.md §9: back to the start, every chapter unplayed again
            ContinueButton("Listen again", Modifier.padding(top = 16.dp), onClick = onListenAgain)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** "3 of 13 · 2 h 40 m left" with a thin bar; "13 chapters · 5 h 27 m" before starting; "Finished" at the end. */
@Composable
private fun Progress(
    b: BookProgress,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    Column(modifier.width(240.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (b.started && !b.finished) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp)).background(c.divider)) {
                ProgressLine(b.fraction, c.accent)
            }
        }
        PsText(
            when {
                b.finished -> "Finished · ${b.chapterCount} chapters"
                b.started -> "${b.playedCount} of ${b.chapterCount} · ${Format.hoursMinutes(b.remainingMs)} left"
                else -> "${b.chapterCount} chapters · ${Format.hoursMinutes(b.totalMs)}"
            },
            style = PodstashTheme.type.label,
            color = c.textSecondary,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** Accent pill: "▶ Continue · Kapitel 04". */
@Composable
private fun ContinueButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = PodstashTheme.colors
    Row(
        modifier
            .clip(RoundedCornerShape(Radius.pill))
            .background(c.accent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 22.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(PsIcon.Play, size = 20.dp, tint = c.textOnAccent)
        PsText(text, style = PodstashTheme.type.bodyStrong, color = c.textOnAccent, maxLines = 1)
    }
}

@Composable
private fun Description(
    p: Podcast,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val text = HtmlCompat.fromHtml(p.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
    if (text.isEmpty()) return
    PsText(
        text,
        style = PodstashTheme.type.body,
        color = PodstashTheme.colors.textSecondary,
        maxLines = if (expanded) Int.MAX_VALUE else 4,
        modifier =
            Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clickable(interactionSource = null, indication = null, onClick = onToggle),
    )
}

@Composable
private fun ChapterRow(
    e: Episode,
    current: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
) {
    val c = PodstashTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .bottomBorder(c.divider)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f).alpha(if (e.isPlayed && !current) 0.45f else 1f)) {
            PsText("Chapter ${e.chapterNumber}", style = PodstashTheme.type.overline, color = c.textSecondary, uppercase = true)
            PsText(
                e.title,
                style = PodstashTheme.type.body,
                color = if (current) c.accent else c.text,
                maxLines = 2,
                modifier = Modifier.padding(vertical = 2.dp),
            )
            PsText(
                when {
                    playing -> "Playing"
                    e.isPlayed -> "Played"
                    e.durationMs > 0 && e.positionMs > 0 -> Format.minutes(e.durationMs - e.positionMs) + " left"
                    e.durationMs > 0 -> Format.minutes(e.durationMs)
                    else -> ""
                },
                style = PodstashTheme.type.label,
                color = c.textSecondary,
            )
        }
        PlayCircleButton(
            onPlay,
            playing = playing,
            progress = if (!e.isPlayed && e.positionMs > 0 && e.durationMs > 0) e.positionMs.toFloat() / e.durationMs else null,
        )
    }
}

/** Tapping a chapter: Play, Mark as played / unplayed, Mark this and earlier chapters as played. No Up Next, no download. */
@Composable
internal fun ChapterSheet(
    e: Episode,
    vm: PodcastViewModel,
    onPlay: (String) -> Unit,
    dismiss: () -> Unit,
) {
    val c = PodstashTheme.colors
    val notes = HtmlCompat.fromHtml(e.description, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim()
    PsText(
        listOfNotNull("Chapter ${e.chapterNumber}", Format.minutes(e.durationMs).takeIf { e.durationMs > 0 }).joinToString(" · "),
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
    MenuRow(PsIcon.Archive, "Mark this and earlier chapters as played", {
        vm.markThisAndOlder(e.id)
        dismiss()
    }, compact = true)
}
