package app.podstash.core.designsystem.component

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.PodstashTheme
import app.podstash.core.designsystem.theme.tabular

/**
 * `.stepper`: two 32 dp outlined circles (− / +). With [value] it shows the boxed value between them
 * (speed control in the effects sheet); without, the value lives in the row text (settings).
 */
@Composable
fun Stepper(
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
    value: String? = null,
    decrementEnabled: Boolean = true,
    incrementEnabled: Boolean = true,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperCircle(PsIcon.Minus, "Decrease", decrementEnabled, onDecrement)
        if (value != null) {
            val shape = RoundedCornerShape(6.dp)
            Box(
                modifier =
                    Modifier
                        .defaultMinSize(minWidth = 74.dp)
                        .border(1.dp, PodstashTheme.colors.controlBorder, shape)
                        .padding(vertical = 6.dp, horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                PsText(value, style = PodstashTheme.type.body.tabular(), textAlign = TextAlign.Center)
            }
        }
        StepperCircle(PsIcon.Plus, "Increase", incrementEnabled, onIncrement)
    }
}

@Composable
private fun StepperCircle(
    icon: PsIcon,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = PodstashTheme.colors
    val alpha = if (enabled) 1f else 0.35f
    Box(
        modifier =
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .border(1.5.dp, c.stepperBorder.copy(alpha = c.stepperBorder.alpha * alpha), CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, size = 16.dp, tint = c.stepperIcon.copy(alpha = alpha))
    }
}
