package app.podstash.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.component.IconButton
import app.podstash.core.designsystem.component.MenuRow
import app.podstash.core.designsystem.component.ProvideContentColor
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.theme.PodstashTheme

/** Multi-select: everything above (or below) [id] in [visible], including it, added to [current]. */
fun selectRange(
    visible: List<String>,
    current: Set<String>,
    id: String,
    above: Boolean,
): Set<String> {
    val i = visible.indexOf(id)
    if (i < 0) return current
    return current + if (above) visible.subList(0, i + 1) else visible.subList(i, visible.size)
}

/** Accent bar shown over a list while selecting: back, count, then the [actions]. */
@Composable
fun SelectionBar(
    count: Int,
    onExit: () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val c = PodstashTheme.colors
    Row(
        Modifier.fillMaxWidth().background(c.selectionBar).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ProvideContentColor(c.textOnAccent) {
            IconButton(PsIcon.Back, "Exit selection", onExit)
            PsText(count.toString(), style = PodstashTheme.type.title, modifier = Modifier.weight(1f).padding(start = 8.dp))
            actions()
        }
    }
}

/** Sheet content for a long-press while selecting (Pocket Casts): Select all above / all / below. */
@Composable
fun RangeSelectMenu(
    onAbove: () -> Unit,
    onAll: () -> Unit,
    onBelow: () -> Unit,
    dismiss: () -> Unit,
) {
    MenuRow(PsIcon.ChevronUp, "Select all above", {
        onAbove()
        dismiss()
    }, compact = true)
    MenuRow(PsIcon.CheckCircle, "Select all", {
        onAll()
        dismiss()
    }, compact = true)
    MenuRow(PsIcon.ChevronDown, "Select all below", {
        onBelow()
        dismiss()
    }, compact = true)
}
