package app.podstash.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.theme.PodstashTheme

/** `.section-title`: upper-case overline above a group, optional trailing hint ("tap to change"). */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    val c = PodstashTheme.colors
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        PsText(text, style = PodstashTheme.type.overline, color = c.textSecondary, uppercase = true)
        if (trailing != null) PsText(trailing, style = PodstashTheme.type.overline, color = c.textSecondary, uppercase = true)
    }
}

/** `.setgroup`: rows separated by dividers, with a divider on top. */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier.fillMaxWidth()) {
        if (title != null) SectionTitle(title)
        Column(Modifier.fillMaxWidth().topBorder(PodstashTheme.colors.divider), content = content)
    }
}

/**
 * `.setrow`: title (17 sp) + optional description, trailing control on the right, divider below.
 * [descriptionAccent] colours the description with the accent (auto-queue overview: "To top").
 */
@Composable
fun SettingsRow(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    descriptionAccent: Boolean = false,
    titleColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
    leading: (@Composable RowScope.() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = PodstashTheme.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .bottomBorder(c.divider)
                .padding(horizontal = 16.dp, vertical = if (leading != null) 12.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        leading?.invoke(this)
        Column(Modifier.weight(1f)) {
            PsText(title, style = rowTitleStyle(), color = titleColor, maxLines = 1)
            if (description != null) {
                PsText(
                    description,
                    style = PodstashTheme.type.label,
                    color = if (descriptionAccent) c.accent else c.textSecondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        trailing?.invoke(this)
    }
}

@Composable
private fun rowTitleStyle() = PodstashTheme.type.body.copy(fontSize = 17.sp, lineHeight = (17 * 1.4).sp)

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    SettingsRow(
        title = title,
        description = description,
        modifier = modifier,
        onClick = { onCheckedChange(!checked) },
        trailing = { Toggle(checked = checked, onCheckedChange = null) },
    )
}

/** Row showing a value; with [onClick] it gets a chevron and navigates. */
@Composable
fun ValueRow(
    title: String,
    value: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
) {
    SettingsRow(
        title = title,
        description = value,
        modifier = modifier,
        titleColor = titleColor,
        onClick = onClick,
        trailing =
            if (onClick != null) {
                { Icon(PsIcon.ChevronRight, size = 20.dp, tint = PodstashTheme.colors.textTertiary) }
            } else {
                null
            },
    )
}

@Composable
fun StepperRow(
    title: String,
    value: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
    decrementEnabled: Boolean = true,
    incrementEnabled: Boolean = true,
) {
    SettingsRow(
        title = title,
        description = value,
        modifier = modifier,
        trailing = { Stepper(onDecrement, onIncrement, decrementEnabled = decrementEnabled, incrementEnabled = incrementEnabled) },
    )
}

/** `.setrow.col`: title/description above a compact segmented control. */
@Composable
fun <T> SegmentRow(
    title: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    val c = PodstashTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .bottomBorder(c.divider)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column {
            PsText(title, style = rowTitleStyle(), maxLines = 1)
            if (description !=
                null
            ) {
                PsText(description, style = PodstashTheme.type.label, color = c.textSecondary, modifier = Modifier.padding(top = 2.dp))
            }
        }
        SegmentedControl(options, selected, onSelect, compact = true)
    }
}

/** `.menurow`: accent icon + 18 sp label, used for Profile/Settings lists and sheet menus. */
@Composable
fun MenuRow(
    icon: PsIcon,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    chevron: Boolean = false,
    count: String? = null,
    divider: Color = PodstashTheme.colors.divider,
    compact: Boolean = false,
) {
    val c = PodstashTheme.colors
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .bottomBorder(divider)
                .padding(horizontal = 16.dp, vertical = if (compact) 16.dp else 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, tint = c.accent)
        Spacer(Modifier.width(20.dp))
        PsText(
            text,
            style = PodstashTheme.type.body.copy(fontSize = 18.sp, lineHeight = (18 * 1.4).sp),
            color = if (danger) c.danger else Color.Unspecified,
            modifier = Modifier.weight(1f),
        )
        if (count != null) PsText(count, style = PodstashTheme.type.label, color = c.textSecondary)
        if (chevron) Icon(PsIcon.ChevronRight, size = 20.dp)
    }
}

/** `.fxrow`: icon + content row inside a sheet, separated by the sheet's divider colour on top. */
@Composable
fun FxRow(
    icon: PsIcon,
    divider: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .topBorder(divider)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, tint = PodstashTheme.colors.textSecondary, modifier = Modifier.padding(top = 2.dp))
        Column(Modifier.weight(1f), content = content)
    }
}

/** Name line inside an [FxRow] (`.fxrow .name`). */
@Composable
fun FxName(
    text: String,
    modifier: Modifier = Modifier,
) {
    PsText(text, style = PodstashTheme.type.headline.copy(fontWeight = FontWeight.Medium), modifier = modifier)
}

/** `.footnote`: centered tertiary hint below a group. */
@Composable
fun Footnote(
    text: String,
    modifier: Modifier = Modifier,
) {
    PsText(
        text,
        style = PodstashTheme.type.label,
        color = PodstashTheme.colors.textTertiary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
    )
}
