package com.mohsinmomin440.auraauth.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Access the active accent palette from anywhere. */
val LocalGlassPalette = staticCompositionLocalOf { ThemePalettes.AURORA }

/**
 * SF-Pro-style typography using the system sans stack (tight tracking on large titles,
 * semibold weights) — deliberately NOT Material-You type.
 */
val AuraTypography = Typography(
    displayLarge = TextStyle( // "Opra" large title
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        letterSpacing = 0.2.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        letterSpacing = 0.1.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        letterSpacing = 0.2.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        letterSpacing = 0.6.sp,
    ),
)

/**
 * The app theme: always dark, always custom (no Material You purple anywhere).
 * [themeId] comes from SettingsRepository and is what the Settings switcher changes.
 */
@Composable
fun AuraTheme(
    themeId: String,
    content: @Composable () -> Unit,
) {
    val palette = ThemePalettes.byId(themeId)
    val scheme = darkColorScheme(
        primary = palette.accent,
        onPrimary = androidx.compose.ui.graphics.Color.White,
        secondary = palette.secondary,
        onSecondary = androidx.compose.ui.graphics.Color.White,
        tertiary = palette.tertiary,
        background = androidx.compose.ui.graphics.Color(0xFF05060B),
        onBackground = androidx.compose.ui.graphics.Color.White,
        surface = androidx.compose.ui.graphics.Color(0xFF0B0D14),
        onSurface = androidx.compose.ui.graphics.Color.White,
        surfaceVariant = androidx.compose.ui.graphics.Color(0xFF14161F),
        onSurfaceVariant = androidx.compose.ui.graphics.Color(0xFFB9BDC9),
        error = androidx.compose.ui.graphics.Color(0xFFFF453A),
        onError = androidx.compose.ui.graphics.Color.White,
        outline = androidx.compose.ui.graphics.Color(0x40FFFFFF),
    )

    // Opra is dark-only regardless of the system setting — no light scheme exists.
    CompositionLocalProvider(LocalGlassPalette provides palette) {
        MaterialTheme(
            colorScheme = scheme,
            typography = AuraTypography,
            content = content,
        )
    }
}
