package app.podstash.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.theme.LocalContentColor
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import app.podstash.core.designsystem.theme.Sizes

/** `.iconbtn`: 44 dp round touch target, pressed state = surface-pressed. Tint defaults to the inherited colour. */
@Composable
fun IconButton(
    icon: PsIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    iconSize: Dp = Sizes.icon,
    enabled: Boolean = true,
) {
    Box(
        modifier =
            modifier
                .size(Sizes.touch)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, size = iconSize, tint = if (enabled) tint else tint.copy(alpha = 0.4f))
    }
}

/** `.roundbtn`: 46 dp translucent circle over artwork glow (podcast page header). `subscribed` = green check. */
@Composable
fun RoundButton(
    icon: PsIcon,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subscribed: Boolean = false,
    iconSize: Dp = Sizes.icon,
) {
    val c = PodstashTheme.colors
    Box(
        modifier =
            modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (subscribed) c.success else c.roundButton)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, size = iconSize, tint = if (subscribed) c.onSuccess else c.text)
    }
}

/**
 * `.ep .playcircle`: 42 dp accent ring with a play glyph (episode rows). With [progress] (a started episode) the ring
 * becomes a progress ring: a faint full circle with the listened part in accent, starting at the top.
 */
@Composable
fun PlayCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    contentDescription: String = if (playing) "Pause" else "Play",
    progress: Float? = null,
) {
    val accent = PodstashTheme.colors.accent
    val track = PodstashTheme.colors.divider
    Box(
        modifier =
            modifier
                .size(42.dp)
                .clip(CircleShape)
                .then(
                    if (progress == null) {
                        Modifier.border(2.dp, accent, CircleShape)
                    } else {
                        Modifier.drawBehind {
                            val stroke = 2.5.dp.toPx()
                            val inset = stroke / 2
                            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                            val style = androidx.compose.ui.graphics.drawscope.Stroke(stroke)
                            drawArc(track, 0f, 360f, false, topLeft, arcSize, style = style)
                            drawArc(
                                accent,
                                -90f,
                                360f * progress.coerceIn(0.03f, 1f),
                                false,
                                topLeft,
                                arcSize,
                                style =
                                    androidx.compose.ui.graphics.drawscope.Stroke(
                                        stroke,
                                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                                    ),
                            )
                        }
                    },
                )
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (playing) PsIcon.Pause else PsIcon.Play, size = 18.dp, tint = accent)
    }
}

/** Inverse-filled play/pause circle: `.bigplay` (92 dp, full player) or `.mini .playbtn` (46 dp). */
@Composable
fun PlayPauseButton(
    playing: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    iconSize: Dp = 40.dp,
) {
    val c = PodstashTheme.colors
    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .background(c.inverse)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = if (playing) "Pause" else "Play" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (playing) PsIcon.Pause else PsIcon.Play, size = iconSize, tint = c.onInverse)
    }
}

/**
 * Full-player skip button: the architect's skip icon (72 dp) with the seconds large and centred in its circle.
 * The circle sits at 57 % of the icon's height (centre (500, 570) in the 1000-unit artwork), not at the middle.
 */
@Composable
fun SkipButton(
    forward: Boolean,
    seconds: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val size = 72.dp
    val fontSize = if (seconds >= 100) 15.sp else 18.sp
    Box(
        modifier =
            modifier
                .size(size)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = if (forward) "Skip forward $seconds seconds" else "Skip back $seconds seconds" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(if (forward) PsIcon.SkipForwardLarge else PsIcon.SkipBackLarge, size = size)
        PsText(
            text = seconds.toString(),
            style =
                PodstashTheme.type.label.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = fontSize,
                    lineHeight = fontSize,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                    fontFeatureSettings = "tnum",
                ),
            modifier = Modifier.offset(y = size * 0.07f),
        )
    }
}

/** `.outlinebtn`: 2 dp divider border, radius 10. */
@Composable
fun OutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier =
            modifier
                .clip(shape)
                .border(2.dp, PodstashTheme.colors.divider, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        PsText(text, style = PodstashTheme.type.headline.copy(fontWeight = FontWeight.Medium))
    }
}

/** `.danger`: destructive text action (Unfollow, Delete all downloads). Red is reserved for these. */
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        PsText(
            text,
            style = PodstashTheme.type.headline.copy(fontSize = 18.sp, lineHeight = 18.sp),
            color = PodstashTheme.colors.danger,
        )
    }
}

/** `.queuebadge`: inverse count pill + list icon (mini player, full player header). */
@Composable
fun QueueBadge(
    count: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    Row(
        modifier =
            modifier
                .clip(RoundedCornerShape(Radius.pill))
                .clickable(role = Role.Button, onClick = onClick)
                .padding(4.dp)
                .semantics { contentDescription = "Up Next, $count episodes" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(Radius.pill))
                .background(c.inverse)
                .padding(horizontal = 7.dp, vertical = 5.dp),
        ) {
            PsText(
                count.toString(),
                style = PodstashTheme.type.label.copy(fontWeight = FontWeight.Bold, lineHeight = 14.sp),
                color = c.onInverse,
            )
        }
        Icon(PsIcon.List, size = 18.dp, tint = c.textSecondary)
    }
}

/** Provides [color] as the inherited content colour for [content] (CSS colour inheritance). */
@Composable
fun ProvideContentColor(
    color: Color,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides color, content = content)
}
