package app.podstash.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.theme.Motion
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Radius

/**
 * `.seg`: pill-shaped segmented control; the active segment is an inverse pill.
 * [compact] is the variant used inside settings rows and sheets (15 sp, less padding).
 */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val c = PodstashTheme.colors
    val pill = RoundedCornerShape(Radius.pill)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(pill)
                .border(1.dp, c.controlBorder, pill),
    ) {
        options.forEach { (value, label) ->
            val active = value == selected
            val bg by animateColorAsState(if (active) c.inverse else Color.Transparent, tween(Motion.FAST), label = "seg-bg")
            val fg by animateColorAsState(if (active) c.onInverse else c.text, tween(Motion.FAST), label = "seg-fg")
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(pill)
                        .background(bg)
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(value) })
                        .padding(vertical = if (compact) 11.dp else 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                PsText(
                    text = label,
                    style =
                        PodstashTheme.type.body.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = if (compact) 15.sp else 16.sp,
                            lineHeight = if (compact) 15.sp else 16.sp,
                            letterSpacing = 0.03.em,
                        ),
                    color = fg,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}
