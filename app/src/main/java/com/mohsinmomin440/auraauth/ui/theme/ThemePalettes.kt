package com.mohsinmomin440.auraauth.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Theme palettes — the "theme color switcher".
 *
 * Opra is DARK-ONLY by design (matches the Apple-glass aesthetic and saves OLED
 * batteries). The switcher changes the ACCENT palette: accent, secondary and tertiary
 * tints used for icons, rings, buttons and the ambient background blobs.
 * The default palette is the deep-blue "Aurora".
 */
@Immutable
data class GlassPalette(
    val id: String,
    val name: String,
    val accent: Color,        // primary accent (rings, buttons, icon gradients)
    val accentSoft: Color,    // lighter tint (gradient end, highlights)
    val accentDeep: Color,    // darker tint (gradient start, pressed states)
    val secondary: Color,     // ambient blob / gradient companion
    val tertiary: Color,      // ambient blob / gradient companion
)

object ThemePalettes {

    val AURORA = GlassPalette(
        id = "aurora",
        name = "Aurora",
        accent = Color(0xFF0A84FF),      // iOS system blue
        accentSoft = Color(0xFF5AC8FA),
        accentDeep = Color(0xFF0040DD),
        secondary = Color(0xFF7C5CFF),   // violet
        tertiary = Color(0xFF2AC9E1),    // teal
    )

    val ULTRAVIOLET = GlassPalette(
        id = "ultraviolet",
        name = "Ultraviolet",
        accent = Color(0xFFBF5AF2),
        accentSoft = Color(0xFFE3A8FF),
        accentDeep = Color(0xFF7C3AED),
        secondary = Color(0xFF5E5CE6),
        tertiary = Color(0xFFFF6AC1),
    )

    val BLOSSOM = GlassPalette(
        id = "blossom",
        name = "Blossom",
        accent = Color(0xFFFF375F),
        accentSoft = Color(0xFFFF8FA3),
        accentDeep = Color(0xFFC41E4A),
        secondary = Color(0xFFFF6482),
        tertiary = Color(0xFFBF5AF2),
    )

    val LAGOON = GlassPalette(
        id = "lagoon",
        name = "Lagoon",
        accent = Color(0xFF64D2FF),
        accentSoft = Color(0xFFA8E8FF),
        accentDeep = Color(0xFF0E7CB0),
        secondary = Color(0xFF2AC9E1),
        tertiary = Color(0xFF30D158),
    )

    val VERDANT = GlassPalette(
        id = "verdant",
        name = "Verdant",
        accent = Color(0xFF30D158),
        accentSoft = Color(0xFF8FF0A5),
        accentDeep = Color(0xFF159A43),
        secondary = Color(0xFF2AC9E1),
        tertiary = Color(0xFFA3E635),
    )

    val EMBER = GlassPalette(
        id = "ember",
        name = "Ember",
        accent = Color(0xFFFF9F0A),
        accentSoft = Color(0xFFFFD08A),
        accentDeep = Color(0xFFD2720A),
        secondary = Color(0xFFFF6482),
        tertiary = Color(0xFFFFD60A),
    )

    val CYBERPUNK = GlassPalette(
        id = "cyberpunk",
        name = "Cyberpunk",
        accent = Color(0xFF00F2FE),
        accentSoft = Color(0xFF70F3FF),
        accentDeep = Color(0xFF0072B2),
        secondary = Color(0xFFFF007F),
        tertiary = Color(0xFF7928CA),
    )

    val GOLD = GlassPalette(
        id = "gold",
        name = "Midnight Gold",
        accent = Color(0xFFFFD700),
        accentSoft = Color(0xFFFFF078),
        accentDeep = Color(0xFFB38600),
        secondary = Color(0xFFFF9500),
        tertiary = Color(0xFFFF5E3A),
    )

    val CRIMSON = GlassPalette(
        id = "crimson",
        name = "Crimson",
        accent = Color(0xFFFF2A54),
        accentSoft = Color(0xFFFF7597),
        accentDeep = Color(0xFFB80028),
        secondary = Color(0xFF8A2BE2),
        tertiary = Color(0xFFFF0080),
    )

    val STEALTH = GlassPalette(
        id = "stealth",
        name = "Stealth",
        accent = Color(0xFFE2E8F0),
        accentSoft = Color(0xFFFFFFFF),
        accentDeep = Color(0xFF64748B),
        secondary = Color(0xFF94A3B8),
        tertiary = Color(0xFF475569),
    )

    val ALL = listOf(AURORA, ULTRAVIOLET, BLOSSOM, LAGOON, VERDANT, EMBER, CYBERPUNK, GOLD, CRIMSON, STEALTH)

    const val DEFAULT_ID = "aurora" // default = dark blue

    fun byId(id: String): GlassPalette = ALL.find { it.id == id } ?: AURORA
}

/** Normalizes any stored theme id to a known palette id. */
object AuraThemes {
    fun normalize(id: String): String =
        ThemePalettes.ALL.find { it.id == id }?.id ?: ThemePalettes.DEFAULT_ID
}
