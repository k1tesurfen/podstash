package app.podstash.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.component.Icon
import app.podstash.core.designsystem.component.OutlineButton
import app.podstash.core.designsystem.component.PsIcon
import app.podstash.core.designsystem.component.PsText
import app.podstash.core.designsystem.theme.PodstashTheme

/** `.empty`: centered icon + text (+ optional action), for empty lists. */
@Composable
fun EmptyState(
    icon: PsIcon,
    title: String,
    text: String,
    action: String? = null,
    onAction: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, size = 32.dp, tint = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
        PsText(title, style = PodstashTheme.type.headline, textAlign = TextAlign.Center)
        PsText(
            text,
            style = PodstashTheme.type.body,
            color = c.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp),
        )
        if (action != null) OutlineButton(action, onAction, Modifier.padding(top = 12.dp))
    }
}

/** Lets a full-width child ignore the horizontal padding of its parent (e.g. a top bar inside a padded grid). */
fun Modifier.bleed(horizontal: androidx.compose.ui.unit.Dp): Modifier =
    layout { measurable, constraints ->
        val px = horizontal.roundToPx()
        val placeable =
            measurable.measure(
                constraints.copy(
                    minWidth = constraints.maxWidth + 2 * px,
                    maxWidth =
                        constraints.maxWidth + 2 * px,
                ),
            )
        layout(constraints.maxWidth, placeable.height) { placeable.place(-px, 0) }
    }
