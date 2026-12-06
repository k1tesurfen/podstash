package app.podstash.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.PodstashTheme

/** `.ep .check`: multi-select checkbox (22 dp). */
@Composable
fun Checkbox(
    checked: Boolean,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier
            .size(22.dp)
            .clip(shape)
            .background(if (checked) c.accent else Color.Transparent)
            .border(2.dp, if (checked) c.accent else c.textSecondary, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(PsIcon.Check, size = 16.dp, tint = c.textOnAccent)
    }
}

/** `.toast`: short confirmation pill (inverted colours). Positioned by the caller. */
@Composable
fun Toast(
    message: String,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .dropShadow(shape, Shadow(radius = 24.dp, color = Color.Black.copy(alpha = 0.4f), offset = DpOffset(0.dp, 6.dp)))
            .clip(shape)
            .background(c.toastBg)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        PsText(message, style = PodstashTheme.type.label, color = c.toastText, maxLines = 2)
    }
}
