package com.magpie.mobile.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

@Immutable
data class AccentPreset(
    val hex: String,
    val labelZh: String,
    val previewColor: Color,
)

/**
 * Port of desktop Magpie's `internal/gui/appearance.go` + `appearance.js` color engine:
 * - Same curated preset swatches + custom 13×4 HSL + grayscale palette.
 * - WCAG AA (>= 4.5:1) legible accent calculation in both light and dark modes.
 * - Subtle surface tinting (`lightTint = 0.05`, `darkTint = 0.08`) plus OKLab darkness curve
 *   so pure black `#000000` in dark mode produces true OLED black `#000000` surfaces.
 * - Clean opaque paper cards over custom background wallpaper (no frosted glassmorphism).
 */
object MagpieAccentEngine {
    val PRESETS: List<AccentPreset> = listOf(
        AccentPreset("", "默认", Color(0xFF1D4ED8)),
        AccentPreset("#4f46e5", "靛蓝", Color(0xFF4F46E5)),
        AccentPreset("#0d9488", "青碧", Color(0xFF0D9488)),
        AccentPreset("#16a34a", "森绿", Color(0xFF16A34A)),
        AccentPreset("#ea580c", "暖橙", Color(0xFFEA580C)),
        AccentPreset("#db2777", "樱粉", Color(0xFFDB2777)),
        AccentPreset("#52525b", "石墨", Color(0xFF52525B)),
        AccentPreset("#000000", "纯黑", Color(0xFF000000)),
    )

    // Matches desktop appearance.js HUES & TONES for the custom color picker grid.
    val CUSTOM_HUES = intArrayOf(0, 20, 38, 52, 90, 140, 170, 192, 212, 232, 262, 300, 330)
    val CUSTOM_TONES = arrayOf(intArrayOf(80, 74), intArrayOf(72, 58), intArrayOf(70, 44), intArrayOf(62, 32))

    val CUSTOM_GRID_HEXES: List<String> by lazy {
        buildList(CUSTOM_HUES.size * (CUSTOM_TONES.size + 1)) {
            for (tone in CUSTOM_TONES) {
                for (h in CUSTOM_HUES) {
                    add(hslToHex(h.toDouble(), tone[0].toDouble(), tone[1].toDouble()))
                }
            }
            val cols = CUSTOM_HUES.size
            for (i in 0 until cols) {
                add(hslToHex(0.0, 0.0, 96.0 - i * 88.0 / (cols - 1)))
            }
        }
    }

    const val WALLPAPER_SHOW_MIN = 10
    const val WALLPAPER_SHOW_MAX = 100
    const val WALLPAPER_SHOW_DEFAULT = 24

    internal data class Rgb(val r: Double, val g: Double, val b: Double) {
        fun mix(other: Rgb, p: Double): Rgb =
            Rgb(r + (other.r - r) * p, g + (other.g - g) * p, b + (other.b - b) * p)

        fun luminance(): Double {
            fun ch(v: Double): Double {
                val n = v / 255.0
                return if (n <= 0.03928) n / 12.92 else ((n + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * ch(r) + 0.7152 * ch(g) + 0.0722 * ch(b)
        }

        fun toColor(alpha: Float = 1f): Color = Color(
            red = (r.roundToInt().coerceIn(0, 255)) / 255f,
            green = (g.roundToInt().coerceIn(0, 255)) / 255f,
            blue = (b.roundToInt().coerceIn(0, 255)) / 255f,
            alpha = alpha,
        )
    }

    private val WHITE = Rgb(255.0, 255.0, 255.0)
    private val BLACK = Rgb(0.0, 0.0, 0.0)
    private val DARK_INK_ON_ACCENT = Rgb(0x14.toDouble(), 0x14.toDouble(), 0x1A.toDouble())
    private val LIGHT_BG = Rgb(0xF5.toDouble(), 0xF5.toDouble(), 0xF7.toDouble())
    private val DARK_BG = Rgb(0x11.toDouble(), 0x11.toDouble(), 0x14.toDouble())
    private val DARK_CARD = Rgb(0x1F.toDouble(), 0x1F.toDouble(), 0x25.toDouble())
    private val LIGHT_PICK = Rgb(0xE5.toDouble(), 0xE5.toDouble(), 0xEA.toDouble())
    private val DARK_PICK = Rgb(0x36.toDouble(), 0x36.toDouble(), 0x41.toDouble())
    private val DARK_FILL = Rgb(0x2F.toDouble(), 0x2F.toDouble(), 0x3A.toDouble())
    private const val ACCENT_MIN_CONTRAST = 4.5
    private const val LIGHT_TINT = 0.05
    private const val DARK_TINT = 0.08
    private const val DARK_LIGHT_THRESHOLD = 0.4

    fun normalizeHex(raw: String): String {
        val trimmed = raw.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val withHash = if (trimmed.startsWith("#")) trimmed else "#$trimmed"
        return if (HEX_REGEX.matches(withHash)) withHash else ""
    }

    fun parseColorOrNull(hex: String): Color? = parseHex(hex)?.toColor()

    internal fun parseHex(raw: String): Rgb? {
        val norm = normalizeHex(raw)
        if (norm.length != 7) return null
        val n = norm.substring(1).toLongOrNull(16) ?: return null
        return Rgb(
            r = ((n shr 16) and 0xFF).toDouble(),
            g = ((n shr 8) and 0xFF).toDouble(),
            b = (n and 0xFF).toDouble(),
        )
    }

    internal fun contrast(a: Rgb, b: Rgb): Double {
        val la = a.luminance()
        val lb = b.luminance()
        val hi = max(la, lb)
        val lo = min(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun tint(base: Rgb, c: Rgb, k: Double): Rgb {
        val g = (c.r + c.g + c.b) / 3.0
        return Rgb(
            r = min(255.0, max(0.0, base.r + (c.r - g) * k)),
            g = min(255.0, max(0.0, base.g + (c.g - g) * k)),
            b = min(255.0, max(0.0, base.b + (c.b - g) * k)),
        )
    }

    private fun depth(c: Rgb, dark: Boolean): Double {
        val g = (c.r + c.g + c.b) / 3.0
        return if (dark) {
            val ref = (DARK_BG.r + DARK_BG.g + DARK_BG.b) / 3.0
            max(0.0, ref - g) / ref
        } else {
            val ref = (LIGHT_BG.r + LIGHT_BG.g + LIGHT_BG.b) / 3.0
            max(0.0, g - ref) / (255.0 - ref)
        }
    }

    private fun oklabLightness(c: Rgb): Double {
        fun lin(v: Double): Double {
            val n = v / 255.0
            return if (n <= 0.04045) n / 12.92 else ((n + 0.055) / 1.055).pow(2.4)
        }
        val r = lin(c.r)
        val g = lin(c.g)
        val b = lin(c.b)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return 0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s
    }

    private fun darkness(c: Rgb): Double =
        max(0.0, DARK_LIGHT_THRESHOLD - oklabLightness(c)) / DARK_LIGHT_THRESHOLD

    private fun ground(base: Rgb, c: Rgb, dark: Boolean): Rgb {
        if (!dark) return tint(base, c, LIGHT_TINT)
        val d = darkness(c)
        val mean = (base.r + base.g + base.b) / 3.0
        val out = tint(base.mix(Rgb(mean, mean, mean), d), c, DARK_TINT + d * 0.25)
        val step = d * (DARK_BG.r + DARK_BG.g + DARK_BG.b) / 3.0
        return Rgb(
            r = max(0.0, out.r - step),
            g = max(0.0, out.g - step),
            b = max(0.0, out.b - step),
        )
    }

    private fun lifted(c: Rgb, dark: Boolean): Rgb =
        if (dark) c.mix(WHITE, 0.88 * depth(c, true))
        else c.mix(BLACK, 0.88 * depth(c, false))

    private fun inkOn(c: Rgb, toward: Rgb, vararg against: Rgb): Rgb {
        fun reads(o: Rgb): Boolean = against.all { bg -> contrast(o, bg) >= ACCENT_MIN_CONTRAST }
        var out = c
        var step = 0
        while (step <= 50 && !reads(out)) {
            step++
            out = c.mix(toward, step * 0.02)
        }
        return out
    }

    private fun Color.toRgb(): Rgb = Rgb(red * 255.0, green * 255.0, blue * 255.0)

    fun buildColors(
        dark: Boolean,
        accentHex: String,
        hasWallpaper: Boolean,
        wallpaperShow: Int = WALLPAPER_SHOW_DEFAULT,
    ): MagpieColors {
        val base = if (dark) DarkMagpieColors else LightMagpieColors
        val picked = parseHex(accentHex)

        val accented = if (picked == null) {
            base
        } else {
            val a = if (dark) {
                inkOn(lifted(picked, true), WHITE, DARK_CARD, ground(DARK_CARD, picked, true), ground(DARK_BG, picked, true))
            } else {
                inkOn(lifted(picked, false), BLACK, LIGHT_BG, ground(LIGHT_BG, picked, false))
            }
            val aFg = if (contrast(a, DARK_INK_ON_ACCENT) > contrast(a, WHITE)) DARK_INK_ON_ACCENT else WHITE
            val bgRgb = ground(base.bg.toRgb(), picked, dark)
            val sheetRgb = if (dark) ground(base.sheet.toRgb(), picked, true) else base.sheet.toRgb()
            val cardRgb = if (dark) ground(base.card.toRgb(), picked, true) else base.card.toRgb()
            val card2Rgb = ground(base.card2.toRgb(), picked, dark)
            val pillRgb = ground(base.pill.toRgb(), picked, dark)
            val pillHoverRgb = ground(base.pillHover.toRgb(), picked, dark)
            val segTrackRgb = ground(base.segTrack.toRgb(), picked, dark)
            val segThumbRgb = if (dark) ground(base.segThumb.toRgb(), picked, true) else base.segThumb.toRgb()
            val navBarRgb = ground(base.navBar.toRgb(), picked, dark)
            val lineRgb = ground(base.line.toRgb(), picked, dark)
            val line2Rgb = ground(base.line2.toRgb(), picked, dark)

            val softRgb = if (dark) bgRgb.mix(a, 0.16) else WHITE.mix(a, 0.10)
            val markFillRgb = if (dark) ground(DARK_FILL, picked, true).mix(a, 0.28) else WHITE.mix(a, 0.14)
            val markRgb = if (dark) {
                inkOn(lifted(picked, true), WHITE, DARK_PICK, ground(DARK_PICK, picked, true), markFillRgb)
            } else {
                inkOn(lifted(picked, false), BLACK, LIGHT_PICK, ground(LIGHT_PICK, picked, false), markFillRgb)
            }

            // Harmonize quota & chart bars gently with the chosen accent
            val quotaFillRgb = if (dark) a.mix(WHITE, 0.12) else a.mix(WHITE, 0.18)
            val quotaHatchRgb = if (dark) bgRgb.mix(a, 0.26) else WHITE.mix(a, 0.22)
            val quotaTrackRgb = if (dark) bgRgb.mix(a, 0.12) else WHITE.mix(a, 0.09)
            val chartBarRgb = if (dark) bgRgb.mix(a, 0.45) else WHITE.mix(a, 0.36)

            base.copy(
                bg = bgRgb.toColor(),
                canvas = bgRgb.toColor(),
                sheet = sheetRgb.toColor(),
                card = cardRgb.toColor(),
                card2 = card2Rgb.toColor(),
                pill = pillRgb.toColor(),
                pillHover = pillHoverRgb.toColor(),
                segTrack = segTrackRgb.toColor(),
                segThumb = segThumbRgb.toColor(),
                navBar = navBarRgb.toColor(),
                navIndicator = markFillRgb.toColor(),
                line = lineRgb.toColor(),
                line2 = line2Rgb.toColor(),
                accent = a.toColor(),
                accentSoft = softRgb.toColor(),
                accentFg = aFg.toColor(),
                mark = markRgb.toColor(),
                markFill = markFillRgb.toColor(),
                hasCustomAccent = true,
                quotaFill = quotaFillRgb.toColor(),
                quotaHatch = quotaHatchRgb.toColor(),
                quotaTrack = quotaTrackRgb.toColor(),
                chartBar = chartBarRgb.toColor(),
                chartBarTop = a.toColor(),
            )
        }

        if (!hasWallpaper) return accented

        // Keep cards, pills, and navigation bar crisp and solid over the veiled background canvas.
        return accented.copy(
            canvas = Color.Transparent,
            hasWallpaper = true,
        )
    }

    fun hslToHex(h: Double, satPct: Double, lightPct: Double): String {
        val s = satPct / 100.0
        val l = lightPct / 100.0
        fun f(n: Double): Int {
            val k = (n + h / 30.0) % 12.0
            val a = s * min(l, 1.0 - l)
            val v = l - a * max(-1.0, min(min(k - 3.0, 9.0 - k), 1.0))
            return (v * 255.0).roundToInt().coerceIn(0, 255)
        }
        return "#%02x%02x%02x".format(f(0.0), f(8.0), f(4.0))
    }

    private val HEX_REGEX = Regex("^#[0-9a-f]{6}$")
}
