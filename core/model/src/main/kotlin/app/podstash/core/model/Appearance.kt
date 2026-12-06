package app.podstash.core.model

/** Settings → Appearance (ARCHITECTURE.md §4.10). Explicit choice, no "follow system". */
enum class ThemeMode { DARK, EXTRA_DARK, LIGHT }

/** Curated accents, each with a contrast-checked dark and light shade. No coral/red: reserved for destructive actions. */
enum class Accent { SKY, TEAL, GREEN, AMBER, ORANGE, PINK, VIOLET }

data class Appearance(
    val theme: ThemeMode = ThemeMode.DARK,
    val accent: Accent = Accent.SKY,
)
