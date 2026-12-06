package app.podstash.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import app.podstash.core.model.Accent
import app.podstash.core.model.ThemeMode

/**
 * Every colour token from design/prototype/tokens.css, for one theme × accent combination.
 * Names mirror the CSS custom properties (`--color-surface-raised` → [surfaceRaised]).
 * Derived colours ([toggle], [accentMuted], [heatLevels], …) are computed from the accent, never hard-coded.
 */
@Immutable
data class PodstashColors(
    val theme: ThemeMode,
    val accentName: Accent,
    val bg: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfacePressed: Color,
    val divider: Color,
    val scrim: Color,
    val text: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val textOnAccent: Color,
    val accent: Color,
    val inverse: Color,
    val onInverse: Color,
    val controlBorder: Color,
    val stepperBorder: Color,
    val stepperIcon: Color,
    val toggleTrack: Color,
    val toggleKnob: Color,
    val heatEmpty: Color,
    val roundButton: Color,
    val toastBg: Color,
    val toastText: Color,
    val danger: Color,
    val success: Color,
    val onSuccess: Color,
    /** Artwork-tinted player surfaces: hsl(art-hue, sat, lightness). */
    val player: PlayerTint,
) {
    val isLight: Boolean get() = theme == ThemeMode.LIGHT

    // --- derived from the accent (tokens.css "derived from the accent" block)
    val toggle: Color get() = accent
    val selectionBar: Color get() = accent
    val accentMuted: Color get() = mixSrgb(accent, bg, 0.22f)
    val selectedRow: Color get() = mixSrgb(accent, bg, 0.16f)
    val toggleTrackOn: Color get() = mixSrgb(accent, bg, 0.45f)

    /** Heatmap levels 0–4 (app.css `.heat .lv0…lv4`). */
    val heatLevels: List<Color>
        get() =
            listOf(
                heatEmpty,
                mixSrgb(accent, heatEmpty, 0.30f),
                mixSrgb(accent, heatEmpty, 0.55f),
                mixSrgb(accent, heatEmpty, 0.78f),
                accent,
            )

    /** `.player` / tinted `.sheet` background. */
    fun playerBackground(hue: Float): Color = Color.hsl(hue.normHue(), player.bgSat, player.bgLightness)

    /** Mini player, player toolbar: hsl(hue, tint-sat, tint-surface-l). */
    fun tintSurface(hue: Float): Color = Color.hsl(hue.normHue(), player.tintSat, player.tintSurfaceLightness)

    /** Dividers inside tinted sheets: hsl(hue, 15%, tint-line-l). */
    fun tintLine(hue: Float): Color = Color.hsl(hue.normHue(), 0.15f, player.tintLineLightness)

    /** Podcast page hero glow (two radial blobs). */
    fun heroGlow(hue: Float): Pair<Color, Color> =
        Color.hsl(hue.normHue(), 0.70f, 0.45f, player.glowAlpha) to Color.hsl((hue + 40f).normHue(), 0.40f, 0.40f, 0.5f)
}

@Immutable
data class PlayerTint(
    val bgLightness: Float,
    val bgSat: Float,
    val tintSurfaceLightness: Float,
    val tintSat: Float,
    val tintLineLightness: Float,
    val glowAlpha: Float,
)

/** CSS `color-mix(in srgb, a p%, b)`: per-channel mix of the gamma-encoded sRGB values. */
fun mixSrgb(a: Color, b: Color, fractionOfA: Float): Color {
    val f = fractionOfA.coerceIn(0f, 1f)
    return Color(
        red = a.red * f + b.red * (1 - f),
        green = a.green * f + b.green * (1 - f),
        blue = a.blue * f + b.blue * (1 - f),
        alpha = a.alpha * f + b.alpha * (1 - f),
    )
}

private fun Float.normHue(): Float = ((this % 360f) + 360f) % 360f

/** Accent shades: bright for the dark themes, deep for Light. All WCAG AA checked (design/DECISIONS.md round 3). */
private fun Accent.shade(light: Boolean): Color =
    when (this) {
        Accent.SKY -> if (light) Color(0xFF0B6FA4) else Color(0xFF3CB6F0)
        Accent.TEAL -> if (light) Color(0xFF00796F) else Color(0xFF2FD1C4)
        Accent.GREEN -> if (light) Color(0xFF2B7316) else Color(0xFF78D64B)
        Accent.AMBER -> if (light) Color(0xFF8A5A00) else Color(0xFFF5B82E)
        Accent.ORANGE -> if (light) Color(0xFFB3460D) else Color(0xFFFF8A4C)
        Accent.PINK -> if (light) Color(0xFFB5286F) else Color(0xFFF472C0)
        Accent.VIOLET -> if (light) Color(0xFF6D43D9) else Color(0xFFA78BFA)
    }

/** Builds the token set for a theme × accent, exactly as `[data-theme]` + `[data-accent]` in tokens.css. */
fun podstashColors(
    theme: ThemeMode,
    accent: Accent,
): PodstashColors =
    when (theme) {
        ThemeMode.DARK -> darkColors(accent)
        ThemeMode.EXTRA_DARK -> extraDarkColors(accent)
        ThemeMode.LIGHT -> lightColors(accent)
    }

private fun darkColors(accent: Accent) =
    PodstashColors(
        theme = ThemeMode.DARK,
        accentName = accent,
        bg = Color(0xFF1B1C1F),
        surface = Color(0xFF26282C),
        surfaceRaised = Color(0xFF2F3136),
        surfacePressed = Color(0xFF383A40),
        divider = Color(0xFF34363B),
        scrim = Color.Black.copy(alpha = 0.55f),
        text = Color(0xFFF2F3F5),
        textSecondary = Color(0xFFA4A8AE),
        textTertiary = Color(0xFF6F747B),
        textOnAccent = Color(0xFF0B0C0D),
        accent = accent.shade(light = false),
        inverse = Color(0xFFFFFFFF),
        onInverse = Color(0xFF111214),
        controlBorder = Color(0xFF5C6670),
        stepperBorder = Color(0xFF7C8790),
        stepperIcon = Color(0xFFC4CBD1),
        toggleTrack = Color(0xFF3A4248),
        toggleKnob = Color(0xFFAAB3BA),
        heatEmpty = Color(0xFF33363B),
        roundButton = Color(0xFF1E2024).copy(alpha = 0.75f),
        toastBg = Color(0xFFEEF0F2),
        toastText = Color(0xFF111214),
        danger = Color(0xFFFF5D5D),
        success = Color(0xFF78D64B),
        onSuccess = Color(0xFF10220A),
        player = PlayerTint(0.07f, 0.45f, 0.18f, 0.25f, 0.22f, 0.75f),
    )

private fun extraDarkColors(accent: Accent) =
    PodstashColors(
        theme = ThemeMode.EXTRA_DARK,
        accentName = accent,
        bg = Color(0xFF000000),
        surface = Color(0xFF101113),
        surfaceRaised = Color(0xFF17181B),
        surfacePressed = Color(0xFF222428),
        divider = Color(0xFF1C1E21),
        scrim = Color.Black.copy(alpha = 0.7f),
        text = Color(0xFFF2F3F5),
        textSecondary = Color(0xFFA4A8AE),
        textTertiary = Color(0xFF6F747B),
        textOnAccent = Color(0xFF0B0C0D),
        accent = accent.shade(light = false),
        inverse = Color(0xFFFFFFFF),
        onInverse = Color(0xFF111214),
        controlBorder = Color(0xFF4A525A),
        stepperBorder = Color(0xFF6B757E),
        stepperIcon = Color(0xFFC4CBD1),
        toggleTrack = Color(0xFF2A3036),
        toggleKnob = Color(0xFFAAB3BA),
        heatEmpty = Color(0xFF1F2124),
        roundButton = Color(0xFF101113).copy(alpha = 0.8f),
        toastBg = Color(0xFFEEF0F2),
        toastText = Color(0xFF111214),
        danger = Color(0xFFFF5D5D),
        success = Color(0xFF78D64B),
        onSuccess = Color(0xFF10220A),
        player = PlayerTint(0.0f, 0.0f, 0.09f, 0.25f, 0.12f, 0.45f),
    )

private fun lightColors(accent: Accent) =
    PodstashColors(
        theme = ThemeMode.LIGHT,
        accentName = accent,
        bg = Color(0xFFF6F7F9),
        surface = Color(0xFFFFFFFF),
        surfaceRaised = Color(0xFFEEF0F3),
        surfacePressed = Color(0xFFE3E6EA),
        divider = Color(0xFFE1E4E8),
        scrim = Color.Black.copy(alpha = 0.35f),
        text = Color(0xFF15171A),
        textSecondary = Color(0xFF5B616A),
        textTertiary = Color(0xFF8A9099),
        textOnAccent = Color(0xFFFFFFFF),
        accent = accent.shade(light = true),
        inverse = Color(0xFF15171A),
        onInverse = Color(0xFFFFFFFF),
        controlBorder = Color(0xFFC3C8CF),
        stepperBorder = Color(0xFF9AA1AA),
        stepperIcon = Color(0xFF3D434A),
        toggleTrack = Color(0xFFD5D9DE),
        toggleKnob = Color(0xFFFFFFFF),
        heatEmpty = Color(0xFFE3E6EA),
        roundButton = Color(0xFFFFFFFF).copy(alpha = 0.8f),
        toastBg = Color(0xFF15171A),
        toastText = Color(0xFFFFFFFF),
        danger = Color(0xFFC62828),
        success = Color(0xFF78D64B),
        onSuccess = Color(0xFF10220A),
        player = PlayerTint(0.95f, 0.40f, 0.88f, 0.30f, 0.85f, 0.35f),
    )
