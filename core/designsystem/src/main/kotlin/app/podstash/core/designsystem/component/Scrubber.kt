package app.podstash.core.designsystem.component

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.Motion
import app.podstash.core.designsystem.theme.PodstashTheme

/**
 * `.scrubber`: seek bar. While dragging only [onScrub] fires (live preview of the times);
 * [onScrubFinished] commits the position on release or tap. Releasing near the end lets the caller
 * apply the finish rule (ARCHITECTURE.md §4.4).
 */
@Composable
fun Scrubber(
    positionMs: Long,
    durationMs: Long,
    onScrubFinished: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onScrub: (Long) -> Unit = {},
    activeColor: Color = PodstashTheme.colors.inverse,
    inactiveColor: Color = PodstashTheme.colors.textTertiary.copy(alpha = 0.4f),
) {
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val duration = durationMs.coerceAtLeast(1L)
    val fraction = dragFraction ?: (positionMs.toFloat() / duration).coerceIn(0f, 1f)
    val thumb by animateDpAsState(if (dragFraction != null) 20.dp else 14.dp, tween(Motion.FAST), label = "thumb")
    val currentDuration by rememberUpdatedState(duration)
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnFinished by rememberUpdatedState(onScrubFinished)

    Canvas(
        modifier =
            modifier
                .fillMaxWidth()
                .height(24.dp)
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        currentOnFinished((target.coerceIn(0f, 1f) * currentDuration).toLong())
                        true
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        currentOnFinished(((offset.x / size.width).coerceIn(0f, 1f) * currentDuration).toLong())
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset -> dragFraction = (offset.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragFraction?.let { currentOnFinished((it * currentDuration).toLong()) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                        onHorizontalDrag = { change, _ ->
                            val f = (change.position.x / size.width).coerceIn(0f, 1f)
                            dragFraction = f
                            currentOnScrub((f * currentDuration).toLong())
                        },
                    )
                },
    ) {
        val trackH = 4.dp.toPx()
        val r = thumb.toPx() / 2
        val y = size.height / 2
        val x = r + (size.width - 2 * r) * fraction
        val radius = CornerRadius(trackH / 2)
        drawRoundRect(inactiveColor, Offset(0f, y - trackH / 2), Size(size.width, trackH), radius)
        drawRoundRect(activeColor, Offset(0f, y - trackH / 2), Size(x, trackH), radius)
        drawCircle(activeColor, r, Offset(x, y))
    }
}

/** `.mini .progress`: thin progress line along the bottom of the mini player. */
@Composable
fun ProgressLine(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(3.dp)) {
        drawRect(color, size = Size(size.width * fraction.coerceIn(0f, 1f), size.height))
    }
}
