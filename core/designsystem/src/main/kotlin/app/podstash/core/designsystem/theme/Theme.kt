package app.podstash.core.designsystem.theme

import androidx.compose.foundation.Indication
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import app.podstash.core.model.Accent
import app.podstash.core.model.ThemeMode
import kotlinx.coroutines.launch

val LocalPodstashColors = staticCompositionLocalOf { podstashColors(ThemeMode.DARK, Accent.SKY) }
val LocalPodstashTypography = staticCompositionLocalOf { PodstashTypography() }

/** Colour used by [app.podstash.core.designsystem.component.PsText] and icons when none is given (like CSS `color` inheritance). */
val LocalContentColor = staticCompositionLocalOf { Color.Unspecified }

/** Artwork hue of whatever is playing / shown (CSS `--art-hue`). Tinted surfaces read it. */
val LocalArtHue = staticCompositionLocalOf { 200f }

/**
 * The podstash theme: our own tokens via CompositionLocals, no Material.
 * Switching [theme] or [accent] recomposes instantly (ARCHITECTURE.md §4.10).
 */
@Composable
fun PodstashTheme(
    theme: ThemeMode = ThemeMode.DARK,
    accent: Accent = Accent.SKY,
    content: @Composable () -> Unit,
) {
    val colors = remember(theme, accent) { podstashColors(theme, accent) }
    val typography = remember { PodstashTypography() }
    val indication = remember(colors) { PressIndication(colors.text.copy(alpha = if (colors.isLight) 0.06f else 0.08f)) }
    val selection =
        remember(colors) { TextSelectionColors(handleColor = colors.accent, backgroundColor = colors.accent.copy(alpha = 0.3f)) }
    CompositionLocalProvider(
        LocalPodstashColors provides colors,
        LocalPodstashTypography provides typography,
        LocalContentColor provides colors.text,
        LocalIndication provides indication,
        LocalTextSelectionColors provides selection,
        content = content,
    )
}

/** Short accessors: `PodstashTheme.colors.accent`, `PodstashTheme.type.body`. */
object PodstashTheme {
    val colors: PodstashColors
        @Composable @ReadOnlyComposable
        get() = LocalPodstashColors.current

    val type: PodstashTypography
        @Composable @ReadOnlyComposable
        get() = LocalPodstashTypography.current
}

/**
 * Press feedback without Material ripples: a flat overlay while pressed, like the prototype's
 * `:active { background: var(--color-surface-pressed) }`.
 */
class PressIndication(private val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressOverlayNode(interactionSource, color)

    override fun equals(other: Any?): Boolean = other is PressIndication && other.color == color

    override fun hashCode(): Int = color.hashCode()
}

/** Indication for elements that must not show any press overlay. */
val NoIndication: Indication? = null

private class PressOverlayNode(
    private val interactionSource: InteractionSource,
    private val color: Color,
) : Modifier.Node(),
    DrawModifierNode {
    private var pressed = false

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                val now =
                    when (interaction) {
                        is PressInteraction.Press -> true
                        is PressInteraction.Release, is PressInteraction.Cancel -> false
                        else -> pressed
                    }
                if (now != pressed) {
                    pressed = now
                    invalidateDraw()
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (pressed) drawRect(color)
    }
}
