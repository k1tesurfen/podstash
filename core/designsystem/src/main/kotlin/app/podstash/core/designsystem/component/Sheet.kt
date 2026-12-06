package app.podstash.core.designsystem.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.LocalArtHue
import app.podstash.core.designsystem.theme.Motion
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Background of a [Sheet]: tinted from the artwork inside the player, plain surface elsewhere (`.sheet` vs `.sheet.plain`). */
enum class SheetStyle { Tinted, Plain }

/**
 * `.scrim` + `.sheet`: bottom sheet with a handle, slides up 40 dp while fading in (220 ms, emphasized easing).
 * Dismiss by tapping the scrim, dragging the sheet down, or Back. Place it as the last child of a full-size Box.
 */
@Composable
fun BoxScope.Sheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    style: SheetStyle = SheetStyle.Plain,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = PodstashTheme.colors
    val density = LocalDensity.current
    BackHandler(enabled = visible, onBack = onDismiss)

    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.matchParentSize(),
        enter = fadeIn(tween(Motion.MEDIUM)),
        exit = fadeOut(tween(Motion.FAST)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(c.scrim)
                .clickable(interactionSource = null, indication = null, onClick = onDismiss),
        )
    }
    AnimatedVisibility(
        visible = visible,
        modifier = Modifier.align(Alignment.BottomCenter),
        enter =
            slideInVertically(tween(Motion.MEDIUM, easing = Motion.easeEmphasized)) { with(density) { 40.dp.roundToPx() } } +
                fadeIn(tween(Motion.MEDIUM, easing = Motion.easeEmphasized)),
        exit = slideOutVertically(tween(Motion.MEDIUM, easing = Motion.easeStandard)) { it } + fadeOut(tween(Motion.MEDIUM)),
    ) {
        val drag = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val dismissPx = with(density) { 120.dp.toPx() }
        SheetPanel(
            style = style,
            title = title,
            modifier =
                modifier
                    .offset { IntOffset(0, drag.value.roundToInt()) }
                    .clickable(interactionSource = null, indication = null, onClick = {})
                    .draggable(
                        orientation = Orientation.Vertical,
                        state = rememberDraggableState { delta -> scope.launch { drag.snapTo((drag.value + delta).coerceAtLeast(0f)) } },
                        onDragStopped = { velocity ->
                            if (drag.value > dismissPx || velocity > 1800f) {
                                onDismiss()
                                drag.snapTo(0f)
                            } else {
                                drag.animateTo(0f, tween(Motion.MEDIUM, easing = Motion.easeStandard))
                            }
                        },
                    ),
            content = content,
        )
    }
}

/** The sheet surface itself (rounded top, handle, optional title), without animation or dismiss handling. */
@Composable
fun SheetPanel(
    modifier: Modifier = Modifier,
    style: SheetStyle = SheetStyle.Plain,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = PodstashTheme.colors
    val background = if (style == SheetStyle.Tinted) c.playerBackground(LocalArtHue.current) else c.surface
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = Radius.sheet, topEnd = Radius.sheet))
                .background(background)
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 24.dp),
    ) {
        SheetHandle(Modifier.align(Alignment.CenterHorizontally))
        if (title != null) {
            PsText(
                title,
                style = PodstashTheme.type.title,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
        content()
    }
}

@Composable
fun SheetHandle(modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(bottom = 16.dp)
            .size(width = 64.dp, height = 5.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(PodstashTheme.colors.inverse.copy(alpha = 0.9f)),
    )
}

/** Divider colour inside a sheet of the given style. */
@Composable
fun sheetDivider(style: SheetStyle): Color =
    if (style == SheetStyle.Tinted) PodstashTheme.colors.tintLine(LocalArtHue.current) else PodstashTheme.colors.divider
