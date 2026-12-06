package app.podstash.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.designsystem.theme.Sizes

/**
 * `.mini`: floating card above the bottom navigation. Artwork (opens the player), skip back / play / skip forward,
 * queue badge, and a progress line along the bottom. Tinted from the artwork hue.
 */
@Composable
fun MiniPlayer(
    title: String,
    hue: Float,
    playing: Boolean,
    progress: Float,
    queueCount: Int,
    onOpen: () -> Unit,
    onSkipBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipForward: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
) {
    val c = PodstashTheme.colors
    val shape = RoundedCornerShape(Radius.card)
    Box(
        modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .fillMaxWidth()
            .height(Sizes.miniPlayer)
            .dropShadow(shape, Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.45f), offset = DpOffset(0.dp, 6.dp)))
            .clip(shape)
            .background(c.tintSurface(hue))
            .clickable(interactionSource = null, indication = null, onClick = onOpen),
    ) {
        Row(
            Modifier.fillMaxWidth().height(Sizes.miniPlayer).padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Artwork(
                title = title,
                hue = hue,
                imageUrl = imageUrl,
                cornerRadius = Radius.artSm,
                titleSize = 6.sp,
                modifier =
                    Modifier
                        .width(48.dp)
                        .clickable(role = Role.Button, onClick = onOpen)
                        .semantics { contentDescription = "Open player" },
            )
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(PsIcon.SkipBackSmall, "Skip back", onSkipBack, iconSize = 26.dp)
                PlayPauseButton(playing = playing, onClick = onPlayPause, size = 46.dp, iconSize = 24.dp)
                IconButton(PsIcon.SkipForwardSmall, "Skip forward", onSkipForward, iconSize = 26.dp)
            }
            QueueBadge(queueCount, onQueue)
        }
        ProgressLine(progress, c.toggle, Modifier.align(Alignment.BottomStart))
    }
}
