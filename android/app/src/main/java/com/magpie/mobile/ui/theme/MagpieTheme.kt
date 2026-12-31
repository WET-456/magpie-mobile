package com.magpie.mobile.ui.theme

import android.app.Activity
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.magpie.mobile.core.ThemeMode

@Immutable
data class MagpieColors(
    val isDark: Boolean,
    val bg: Color,
    val canvas: Color = bg,
    val sheet: Color,
    val card: Color,
    val card2: Color,
    val pill: Color,
    val pillHover: Color,
    val segTrack: Color,
    val segThumb: Color,
    val navBar: Color,
    val navIndicator: Color,
    val line: Color,
    val line2: Color,
    val fg: Color,
    val fg2: Color,
    val muted: Color,
    val faint: Color,
    val ink: Color,
    val onInk: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentFg: Color,
    val mark: Color = fg,
    val markFill: Color = navIndicator,
    val hasCustomAccent: Boolean = false,
    val hasWallpaper: Boolean = false,
    val quotaFill: Color,
    val quotaHatch: Color,
    val quotaTrack: Color,
    val green: Color,
    val greenSoft: Color,
    val red: Color,
    val redSoft: Color,
    val amber: Color,
    val amberSoft: Color,
    val chartBar: Color,
    val chartBarTop: Color,
) {
    /** Primary CTA surface: monochrome crisp ink by default, harmonizes with user accent when customized. */
    val primaryBtn: Color get() = if (hasCustomAccent) accent else ink
    val onPrimaryBtn: Color get() = if (hasCustomAccent) accentFg else onInk
}

// T3 Code Mobile + Orca Mobile light palette:
// Soft cool-neutral canvas (#F5F5F7), pure white rounded surfaces (#FFFFFF),
// borderless pill segmented tracks (#EDEDEF), calm lavender quota bars (#9884D8),
// and crisp monochrome ink (#18181B) paired with T3 Code royal blue (#1D4ED8).
val LightMagpieColors = MagpieColors(
    isDark = false,
    bg = Color(0xFFF5F5F7),
    sheet = Color(0xFFFFFFFF),
    card = Color(0xFFFFFFFF),
    card2 = Color(0xFFF7F7FA),
    pill = Color(0xFFEFEFF2),
    pillHover = Color(0xFFE5E5EA),
    segTrack = Color(0xFFEFEFF2),
    segThumb = Color(0xFFFFFFFF),
    navBar = Color(0xFFF2F2F5),
    navIndicator = Color(0xFFDADAE0),
    line = Color(0xFFE8E8ED),
    line2 = Color(0xFFF0F0F4),
    fg = Color(0xFF141417),
    fg2 = Color(0xFF3E3E46),
    muted = Color(0xFF6E6E77),
    faint = Color(0xFF94949E),
    ink = Color(0xFF141417),
    onInk = Color(0xFFFFFFFF),
    accent = Color(0xFF1D4ED8),
    accentSoft = Color(0xFFEBF1FE),
    accentFg = Color(0xFFFFFFFF),
    quotaFill = Color(0xFF9884D8),
    quotaHatch = Color(0xFFDCD6F0),
    quotaTrack = Color(0xFFF1EFF9),
    green = Color(0xFF168A4E),
    greenSoft = Color(0xFFE6F6ED),
    red = Color(0xFFCC3333),
    redSoft = Color(0xFFFCEBEB),
    amber = Color(0xFFB45309),
    amberSoft = Color(0xFFFCF1E1),
    chartBar = Color(0xFFC4B8EC),
    chartBarTop = Color(0xFF836CD0),
)

val DarkMagpieColors = MagpieColors(
    isDark = true,
    bg = Color(0xFF111114),
    sheet = Color(0xFF18181D),
    card = Color(0xFF1F1F25),
    card2 = Color(0xFF26262E),
    pill = Color(0xFF292932),
    pillHover = Color(0xFF33333E),
    segTrack = Color(0xFF24242B),
    segThumb = Color(0xFF363641),
    navBar = Color(0xFF16161B),
    navIndicator = Color(0xFF2F2F3A),
    line = Color(0xFF2E2E37),
    line2 = Color(0xFF26262E),
    fg = Color(0xFFF2F2F6),
    fg2 = Color(0xFFC2C2CC),
    muted = Color(0xFF90909C),
    faint = Color(0xFF6E6E7B),
    ink = Color(0xFFF2F2F6),
    onInk = Color(0xFF111114),
    accent = Color(0xFF6B93FF),
    accentSoft = Color(0xFF1E2B4D),
    accentFg = Color(0xFF0A1024),
    quotaFill = Color(0xFFA594E8),
    quotaHatch = Color(0xFF3E3859),
    quotaTrack = Color(0xFF262336),
    green = Color(0xFF5AD290),
    greenSoft = Color(0xFF193526),
    red = Color(0xFFF28B82),
    redSoft = Color(0xFF3F2225),
    amber = Color(0xFFF2B544),
    amberSoft = Color(0xFF3A2E1B),
    chartBar = Color(0xFF5D528C),
    chartBarTop = Color(0xFFA594E8),
)

val LocalMagpieColors = staticCompositionLocalOf { LightMagpieColors }

val MagpieMono = FontFamily.Monospace

private val MagpieTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 26.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.5).sp,
    ),
    headlineSmall = TextStyle(
        fontSize = 22.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.15).sp,
    ),
    titleSmall = TextStyle(
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelMedium = TextStyle(
        fontSize = 12.5.sp,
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

/**
 * Zero-ripple / zero-darken indication matching the crisp T3 Code bottom navigation bar:
 * eliminates muddy gray tap overlays across all clickable rows, cards, buttons, and chips.
 */
private object CrispNoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node() {}

    override fun hashCode(): Int = 0x4D475001

    override fun equals(other: Any?): Boolean = other === this
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MagpieMobileTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accentHex: String = "",
    hasWallpaper: Boolean = false,
    wallpaperShow: Int = MagpieAccentEngine.WALLPAPER_SHOW_DEFAULT,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colors = remember(dark, accentHex, hasWallpaper, wallpaperShow) {
        MagpieAccentEngine.buildColors(
            dark = dark,
            accentHex = accentHex,
            hasWallpaper = hasWallpaper,
            wallpaperShow = wallpaperShow,
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val win = (view.context as? Activity)?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            win.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            win.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                win.isStatusBarContrastEnforced = false
                win.isNavigationBarContrastEnforced = false
            }
            WindowCompat.getInsetsController(win, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    val m3Colors = if (dark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.accentFg,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.fg,
            secondary = colors.quotaFill,
            secondaryContainer = colors.navIndicator,
            onSecondaryContainer = colors.fg,
            background = colors.bg,
            onBackground = colors.fg,
            surface = colors.card,
            onSurface = colors.fg,
            surfaceContainer = colors.navBar,
            surfaceContainerLow = colors.sheet,
            surfaceContainerHigh = colors.card2,
            surfaceVariant = colors.pill,
            onSurfaceVariant = colors.muted,
            outline = colors.line,
            outlineVariant = colors.line2,
            error = colors.red,
            onError = colors.accentFg,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.accentFg,
            primaryContainer = colors.accentSoft,
            onPrimaryContainer = colors.fg,
            secondary = colors.quotaFill,
            secondaryContainer = colors.navIndicator,
            onSecondaryContainer = colors.fg,
            background = colors.bg,
            onBackground = colors.fg,
            surface = colors.card,
            onSurface = colors.fg,
            surfaceContainer = colors.navBar,
            surfaceContainerLow = colors.sheet,
            surfaceContainerHigh = colors.card2,
            surfaceVariant = colors.pill,
            onSurfaceVariant = colors.muted,
            outline = colors.line,
            outlineVariant = colors.line2,
            error = colors.red,
            onError = colors.accentFg,
        )
    }
    CompositionLocalProvider(
        LocalMagpieColors provides colors,
        LocalIndication provides CrispNoIndication,
        LocalRippleConfiguration provides null,
    ) {
        MaterialExpressiveTheme(
            colorScheme = m3Colors,
            motionScheme = MotionScheme.expressive(),
            typography = MagpieTypography,
            content = content,
        )
    }
}
