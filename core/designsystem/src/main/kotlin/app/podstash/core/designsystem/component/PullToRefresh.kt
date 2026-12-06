package app.podstash.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.Motion
import app.podstash.core.designsystem.theme.PodstashTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Pull-to-refresh without Material: pull the list down past 72 dp and let go. A small accent ring follows the pull
 * and spins while [refreshing].
 */
@Composable
fun PullToRefreshBox(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    indicatorTop: androidx.compose.ui.unit.Dp = 8.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val threshold = with(density) { 72.dp.toPx() }
    val max = with(density) { 120.dp.toPx() }
    val pull = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val currentOnRefresh by rememberUpdatedState(onRefresh)

    LaunchedEffect(refreshing) {
        pull.animateTo(if (refreshing) threshold * 0.8f else 0f, tween(Motion.MEDIUM, easing = Motion.easeStandard))
    }

    val connection =
        remember {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y < 0 && pull.value > 0 && source == NestedScrollSource.UserInput) {
                        val consumed = maxOf(available.y, -pull.value)
                        scope.launch { pull.snapTo(pull.value + consumed) }
                        return Offset(0f, consumed)
                    }
                    return Offset.Zero
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y > 0 && source == NestedScrollSource.UserInput) {
                        scope.launch { pull.snapTo((pull.value + available.y * 0.5f).coerceAtMost(max)) }
                        return Offset(0f, available.y)
                    }
                    return Offset.Zero
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (pull.value <= 0f) return Velocity.Zero
                    if (pull.value >= threshold) currentOnRefresh() else pull.animateTo(0f, tween(Motion.MEDIUM))
                    return Velocity.Zero
                }
            }
        }

    Box(modifier.nestedScroll(connection)) {
        Box(Modifier.offset { IntOffset(0, (pull.value * 0.6f).roundToInt()) }, content = content)
        if (pull.value > 1f || refreshing) {
            RefreshRing(
                progress = (pull.value / threshold).coerceIn(0f, 1f),
                spinning = refreshing,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = indicatorTop)
                        .graphicsLayer {
                            translationY = pull.value * 0.5f - 24.dp.toPx()
                            alpha = (pull.value / threshold).coerceIn(0f, 1f)
                        },
            )
        }
    }
}

@Composable
private fun RefreshRing(
    progress: Float,
    spinning: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    val rotation by rememberInfiniteTransition(label = "ring").animateFloat(
        0f,
        360f,
        infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation",
    )
    Box(modifier.size(36.dp).clip(CircleShape).background(c.surfaceRaised), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(20.dp).rotate(if (spinning) rotation else progress * 270f)) {
            drawArc(
                color = c.accent,
                startAngle = -90f,
                sweepAngle = if (spinning) 270f else 300f * progress,
                useCenter = false,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}
