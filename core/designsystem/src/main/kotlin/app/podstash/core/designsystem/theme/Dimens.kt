package app.podstash.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.unit.dp

/** tokens.css spacing (4pt grid). 1 CSS px in the 412 px prototype phone = 1 dp. */
object Spacing {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 20.dp
    val s6 = 24.dp
    val s8 = 32.dp
}

/** tokens.css `--radius-*`. */
object Radius {
    val artSm = 6.dp
    val art = 10.dp
    val card = 14.dp
    val sheet = 24.dp
    val pill = 999.dp
}

/** tokens.css `--size-*`. */
object Sizes {
    val touch = 44.dp
    val icon = 24.dp
    val miniPlayer = 64.dp
    val navBar = 68.dp
}

/** tokens.css `--motion-*` and `--ease-*`. */
object Motion {
    const val FAST = 120
    const val MEDIUM = 220
    const val SLOW = 360
    val easeStandard: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val easeEmphasized: Easing = CubicBezierEasing(0.3f, 0f, 0f, 1f)
}
