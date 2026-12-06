package app.podstash.core.designsystem.component

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** CSS `border-bottom: 1px solid color`. */
fun Modifier.bottomBorder(
    color: Color,
    width: Dp = 1.dp,
): Modifier =
    drawBehind {
        val w = width.toPx()
        drawLine(color, Offset(0f, size.height - w / 2), Offset(size.width, size.height - w / 2), w)
    }

/** CSS `border-top: 1px solid color`. */
fun Modifier.topBorder(
    color: Color,
    width: Dp = 1.dp,
): Modifier =
    drawBehind {
        val w = width.toPx()
        drawLine(color, Offset(0f, w / 2), Offset(size.width, w / 2), w)
    }
