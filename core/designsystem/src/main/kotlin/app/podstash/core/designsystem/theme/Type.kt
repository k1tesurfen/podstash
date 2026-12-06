package app.podstash.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.podstash.core.designsystem.R

/** Inter 4.1 (SIL OFL), bundled. */
val Inter =
    FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
        Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    )

/** tokens.css `--text-*`: weight size/line-height. */
@Immutable
data class PodstashTypography(
    val display: TextStyle = style(FontWeight.SemiBold, 30, 1.15f),
    val title: TextStyle = style(FontWeight.SemiBold, 22, 1.25f),
    val headline: TextStyle = style(FontWeight.SemiBold, 18, 1.3f),
    val body: TextStyle = style(FontWeight.Normal, 16, 1.4f),
    val bodyStrong: TextStyle = style(FontWeight.Medium, 16, 1.4f),
    val label: TextStyle = style(FontWeight.Medium, 14, 1.3f),
    val caption: TextStyle = style(FontWeight.Medium, 12, 1.3f),
    /** Always rendered upper-case by callers (CSS `text-transform: uppercase`). */
    val overline: TextStyle = style(FontWeight.SemiBold, 12, 1.2f, letterSpacing = 0.08.em),
)

internal fun style(weight: FontWeight, sizeSp: Int, lineHeight: Float, letterSpacing: TextUnit = TextUnit.Unspecified) =
    TextStyle(
        fontFamily = Inter,
        fontWeight = weight,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * lineHeight).sp,
        letterSpacing = letterSpacing,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

/** `font-variant-numeric: tabular-nums` for times and counters. */
fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")
