package app.podstash.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.podstash.core.designsystem.theme.Motion
import app.podstash.core.designsystem.theme.NoIndication
import app.podstash.core.designsystem.theme.PodstashTheme

/** `.toggle`: 46×26 track, 20 dp knob that slides 20 dp; on = accent knob on an accent-tinted track. */
@Composable
fun Toggle(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val c = PodstashTheme.colors
    val track by animateColorAsState(if (checked) c.toggleTrackOn else c.toggleTrack, tween(Motion.FAST), label = "track")
    val knob by animateColorAsState(if (checked) c.toggle else c.toggleKnob, tween(Motion.FAST), label = "knob")
    val x by animateDpAsState(if (checked) 20.dp else 0.dp, tween(Motion.MEDIUM, easing = Motion.easeStandard), label = "x")
    val toggleModifier =
        if (onCheckedChange != null) {
            Modifier.toggleable(
                value = checked,
                role = Role.Switch,
                interactionSource = null,
                indication = NoIndication,
                onValueChange = onCheckedChange,
            )
        } else {
            Modifier
        }
    Box(
        modifier =
            modifier
                .then(toggleModifier)
                .size(width = 46.dp, height = 26.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(track)
                .padding(3.dp),
    ) {
        Box(
            Modifier
                .offset(x = x)
                .size(20.dp)
                .clip(CircleShape)
                .background(knob),
        )
    }
}
