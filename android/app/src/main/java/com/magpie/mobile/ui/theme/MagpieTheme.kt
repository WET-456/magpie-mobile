package com.magpie.mobile.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.magpie.mobile.core.ThemeMode

@Immutable
data class MagpieColors(
    val isDark: Boolean,
    val bg: Color,
    val card: Color,
    val card2: Color,
    val pill: Color,
    val pillHover: Color,
    val segTrack: Color,
    val segThumb: Color,
    val line: Color,
    val line2: Color,
    val fg: Color,
    val fg2: Color,
    val muted: Color,
    val faint: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentFg: Color,
    val green: Color,
    val greenSoft: Color,
    val red: Color,
    val redSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val chartBar: Color,
    val chartBarTop: Color,
)

// Exact color tokens ported 1:1 from internal/gui/assets/app.css + subtle Orca/T3 Code polish.
val LightMagpieColors = MagpieColors(
    isDark = false,
    bg = Color(0xFFF4F4F6),
    card = Color(0xFFFFFFFF),
    card2 = Color(0xFFF9F9FB),
    pill = Color(0xFFF1F1F4),
    pillHover = Color(0xFFE9E9EE),
    segTrack = Color(0xFFE6E6EB),
    segThumb = Color(0xFFFFFFFF),
    line = Color(0xFFE3E3E8),
    line2 = Color(0xFFECECF0),
    fg = Color(0xFF1C1C21),
    fg2 = Color(0xFF4B4B53),
    muted = Color(0xFF68686F),
    faint = Color(0xFF6E6E76),
    accent = Color(0xFF4F46E5),
    accentSoft = Color(0xFFEEEDFD),
    accentFg = Color(0xFFFFFFFF),
    green = Color(0xFF189A58),
    greenSoft = Color(0xFFE4F6EC),
    red = Color(0xFFC13232),
    redSoft = Color(0xFFFBE9E9),
    amber = Color(0xFFB45309),
    amberSoft = Color(0xFFFBF0DF),
    chartBar = Color(0xFFB6B0F7),
    chartBarTop = Color(0xFF4F46E5),
)

val DarkMagpieColors = MagpieColors(
    isDark = true,
    bg = Color(0xFF1A1A1E),
    card = Color(0xFF232327),
    card2 = Color(0xFF1F1F23),
    pill = Color(0xFF2D2D33),
    pillHover = Color(0xFF36363D),
    segTrack = Color(0xFF25252A),
    segThumb = Color(0xFF3E3E47),
    line = Color(0xFF333339),
    line2 = Color(0xFF2C2C32),
    fg = Color(0xFFEDEDF1),
    fg2 = Color(0xFFB9B9C1),
    muted = Color(0xFF9C9CA6),
    faint = Color(0xFF90909A),
    accent = Color(0xFFA5B4FC),
    accentSoft = Color(0xFF2B2C47),
    accentFg = Color(0xFF14142A),
    green = Color(0xFF6FD99B),
    greenSoft = Color(0xFF1E3A2B),
    red = Color(0xFFF28B82),
    redSoft = Color(0xFF45272A),
    amber = Color(0xFFF2B544),
    amberSoft = Color(0xFF3F3220),
    chartBar = Color(0xFF565896),
    chartBarTop = Color(0xFFA5B4FC),
)

val LocalMagpieColors = staticCompositionLocalOf { DarkMagpieColors }

val MagpieMono = FontFamily.Monospace

private val MagpieTypography = Typography(
    headlineSmall = TextStyle(
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.1).sp,
    ),
    titleSmall = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyMedium = TextStyle(
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
    ),
)

object MagpieTheme {
    val colors: MagpieColors
        @Composable get() = LocalMagpieColors.current
}

@Composable
fun MagpieMobileTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = if (dark) DarkMagpieColors else LightMagpieColors
    val m3Colors = if (dark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.accentFg,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.fg,
            background = colors.bg,
            onBackground = colors.fg,
            surface = colors.card,
            onSurface = colors.fg,
            surfaceVariant = colors.pill,
            onSurfaceVariant = colors.muted,
            outline = colors.line,
            error = colors.red,
            onError = colors.accentFg,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.accentFg,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.fg,
            background = colors.bg,
            onBackground = colors.fg,
            surface = colors.card,
            onSurface = colors.fg,
            surfaceVariant = colors.pill,
            onSurfaceVariant = colors.muted,
            outline = colors.line,
            error = colors.red,
            onError = colors.accentFg,
        )
    }
    CompositionLocalProvider(LocalMagpieColors provides colors) {
        MaterialTheme(
            colorScheme = m3Colors,
            typography = MagpieTypography,
            content = content,
        )
    }
}
