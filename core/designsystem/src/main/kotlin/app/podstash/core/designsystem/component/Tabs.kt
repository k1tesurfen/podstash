package app.podstash.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.PodstashTheme

/** `.player .tabs .tab`: headline-sized text tabs; the active one gets the text colour and a 2 dp underline. */
@Composable
fun <T> TextTabs(
    tabs: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        tabs.forEach { (key, label) ->
            val active = key == selected
            PsText(
                label,
                style = PodstashTheme.type.headline,
                color = if (active) c.text else c.textTertiary,
                modifier =
                    Modifier
                        .clickable(interactionSource = null, indication = null, role = Role.Tab) { onSelect(key) }
                        .bottomBorder(if (active) c.text else Color.Transparent, 2.dp)
                        .padding(horizontal = 6.dp, vertical = 10.dp),
            )
        }
    }
}
