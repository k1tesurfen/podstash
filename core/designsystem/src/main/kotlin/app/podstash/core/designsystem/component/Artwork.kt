package app.podstash.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.theme.Inter
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * `.art`: square cover art. Shows the image from [imageUrl] when available. Without an image (no URL, or it failed to
 * load) it is a gradient from the artwork hue with the title in heavy upper-case letters, exactly like the prototype.
 * While an image is still loading (e.g. from the disk cache after an app start) the tile stays a plain surface, so
 * the title card doesn't flash up before the cover.
 */
@Composable
fun Artwork(
    title: String,
    hue: Float,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    cornerRadius: Dp = Radius.art,
    titleSize: TextUnit = 15.sp,
    showTitle: Boolean = true,
) {
    var failed by remember(imageUrl) { mutableStateOf(false) }
    val fallback = imageUrl == null || failed
    val loadingColor = PodstashTheme.colors.surface
    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(cornerRadius))
            .drawBehind {
                if (!fallback) {
                    drawRect(loadingColor)
                    return@drawBehind
                }
                // linear-gradient(140deg, hsl(h 65% 48%), hsl(h+35 70% 22%))
                val rad = Math.toRadians(140.0)
                val dx = sin(rad).toFloat()
                val dy = -cos(rad).toFloat()
                val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
                val center = Offset(size.width / 2, size.height / 2)
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.hsl(hue.norm(), 0.65f, 0.48f), Color.hsl((hue + 35f).norm(), 0.70f, 0.22f)),
                        start = center - Offset(dx, dy) * half,
                        end = center + Offset(dx, dy) * half,
                    ),
                )
            },
        contentAlignment = Alignment.BottomStart,
    ) {
        if (showTitle && fallback) {
            PsText(
                text = title,
                uppercase = true,
                style =
                    PodstashTheme.type.body.copy(
                        fontFamily = Inter,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = titleSize,
                        lineHeight = titleSize * 1.02f,
                        letterSpacing = (-0.01).em,
                        shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 1f), 8f),
                        hyphens = Hyphens.Auto,
                        lineBreak = LineBreak.Paragraph,
                    ),
                color = Color.White,
                overflow = TextOverflow.Clip,
                modifier = Modifier.padding(maxWidth * 0.08f),
            )
        }
        if (imageUrl != null) {
            AsyncImage(
                model = imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private fun Float.norm() = ((this % 360f) + 360f) % 360f

/**
 * `.tile`: library grid cell = artwork + unplayed badge. Audiobook tiles instead show a thin [bookProgress] bar along
 * the bottom while listening and a check badge when [finished] (design/AUDIOBOOKS.md → Tile).
 */
@Composable
fun CoverTile(
    title: String,
    hue: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    unplayed: Int = 0,
    showBadge: Boolean = true,
    titleSize: TextUnit = 11.sp,
    bookProgress: Float? = null,
    finished: Boolean = false,
) {
    Box(modifier) {
        // the progress bar follows the rounded corners; podcast tiles keep their single clip
        Box(if (bookProgress != null) Modifier.clip(RoundedCornerShape(Radius.art)) else Modifier) {
            Artwork(
                title = title,
                hue = hue,
                imageUrl = imageUrl,
                titleSize = titleSize,
                modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
            )
            if (bookProgress != null && !finished) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.Black.copy(alpha = 0.45f)),
                ) {
                    ProgressLine(bookProgress.coerceAtLeast(0.02f), PodstashTheme.colors.accent, Modifier.height(4.dp))
                }
            }
        }
        when {
            finished -> CheckBadge(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp))
            showBadge && unplayed > 0 -> CountBadge(unplayed, Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-5).dp))
        }
    }
}

/** A finished audiobook: accent circle with a check, same ring and size as [CountBadge]. */
@Composable
fun CheckBadge(modifier: Modifier = Modifier) {
    val c = PodstashTheme.colors
    Box(
        modifier
            .background(c.bg, CircleShape)
            .padding(3.dp)
            .background(c.accent, CircleShape)
            .size(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(PsIcon.Check, size = 16.dp, tint = c.textOnAccent)
    }
}

/** `.badge`: accent pill with a 3 dp ring in the background colour. Counts above 99 show as 99. */
@Composable
fun CountBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    val pill = RoundedCornerShape(Radius.pill)
    Box(
        modifier
            .background(c.bg, pill)
            .padding(3.dp)
            .background(c.accent, pill)
            .heightIn(min = 24.dp)
            .widthIn(min = 24.dp)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        PsText(
            count.coerceAtMost(99).toString(),
            style = PodstashTheme.type.label.copy(fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 24.sp),
            color = c.textOnAccent,
            textAlign = TextAlign.Center,
        )
    }
}
