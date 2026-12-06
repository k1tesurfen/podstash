package app.podstash.core.designsystem.component

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import app.podstash.core.designsystem.theme.LocalContentColor
import app.podstash.core.designsystem.theme.PodstashTheme

/** Text in podstash style. Defaults to the body style and the inherited content colour. */
@Composable
fun PsText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = PodstashTheme.type.body,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    uppercase: Boolean = false,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
) {
    val resolved =
        when {
            color.isSpecified -> color
            style.color.isSpecified -> style.color
            else -> LocalContentColor.current
        }
    BasicText(
        text = if (uppercase) text.uppercase() else text,
        modifier = modifier,
        style = style.copy(color = resolved, textAlign = textAlign ?: style.textAlign),
        maxLines = maxLines,
        overflow = overflow,
        onTextLayout = onTextLayout,
    )
}

private val Color.isSpecified get() = this != Color.Unspecified
