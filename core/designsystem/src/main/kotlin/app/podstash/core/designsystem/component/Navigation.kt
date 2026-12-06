package app.podstash.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.Sizes

data class NavItem<K>(
    val key: K,
    val icon: PsIcon,
    val label: String,
)

/** `.nav`: bottom navigation, 68 dp + system navigation bar inset, divider on top. Active item in accent, bold. */
@Composable
fun <K> BottomNav(
    items: List<NavItem<K>>,
    selected: K,
    onSelect: (K) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(c.bg)
            .topBorder(c.divider)
            .navigationBarsPadding()
            .height(Sizes.navBar),
    ) {
        items.forEach { item ->
            val active = item.key == selected
            val color = if (active) c.accent else c.textSecondary
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(interactionSource = null, indication = null, role = Role.Tab) { onSelect(item.key) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                Icon(item.icon, tint = color)
                PsText(
                    item.label,
                    style = PodstashTheme.type.caption.copy(fontWeight = if (active) FontWeight.Bold else FontWeight.Medium),
                    color = color,
                    maxLines = 1,
                )
            }
        }
    }
}

/** `.topbar`: large display title with accent action icons (tab roots: Podcasts, Up Next, Discover). */
@Composable
fun TopBar(
    title: String,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        PsText(title, style = PodstashTheme.type.display, maxLines = 1, modifier = Modifier.weight(1f))
        ProvideContentColor(PodstashTheme.colors.accent) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), content = actions)
        }
    }
}

/** `.subbar`: surface-coloured bar with an accent back arrow and a title (settings pages, stats). */
@Composable
fun SubBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = PodstashTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(c.surface)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ProvideContentColor(c.accent) {
            IconButton(PsIcon.Back, "Back", onBack)
            PsText(
                title,
                style = PodstashTheme.type.title,
                color = c.text,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            actions()
        }
    }
}
