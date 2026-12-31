package com.magpie.mobile.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MagpieAccentEngineTest {

    @Test
    fun normalizeHexAcceptsWithOrWithoutHashAndRejectsInvalid() {
        assertEquals("#4f46e5", MagpieAccentEngine.normalizeHex("#4F46E5"))
        assertEquals("#0d9488", MagpieAccentEngine.normalizeHex("0D9488"))
        assertEquals("", MagpieAccentEngine.normalizeHex(""))
        assertEquals("", MagpieAccentEngine.normalizeHex("#12345"))
        assertEquals("", MagpieAccentEngine.normalizeHex("#zzzzzz"))
    }

    @Test
    fun defaultAccentReturnsExactBasePalettesWhenNoWallpaper() {
        val light = MagpieAccentEngine.buildColors(dark = false, accentHex = "", hasWallpaper = false)
        assertEquals(LightMagpieColors, light)
        assertFalse(light.hasCustomAccent)
        assertFalse(light.hasWallpaper)

        val dark = MagpieAccentEngine.buildColors(dark = true, accentHex = "", hasWallpaper = false)
        assertEquals(DarkMagpieColors, dark)
        assertFalse(dark.hasCustomAccent)
        assertFalse(dark.hasWallpaper)
    }

    @Test
    fun allPresetsMaintainWcagAaContrastInLightAndDark() {
        for (preset in MagpieAccentEngine.PRESETS) {
            if (preset.hex.isBlank()) continue
            val light = MagpieAccentEngine.buildColors(dark = false, accentHex = preset.hex, hasWallpaper = false)
            assertTrue("expected hasCustomAccent for ${preset.hex}", light.hasCustomAccent)
            val lAccent = MagpieAccentEngine.Rgb(light.accent.red * 255.0, light.accent.green * 255.0, light.accent.blue * 255.0)
            val lBg = MagpieAccentEngine.Rgb(light.bg.red * 255.0, light.bg.green * 255.0, light.bg.blue * 255.0)
            assertTrue(
                "light contrast < 4.5 for ${preset.hex}: ${MagpieAccentEngine.contrast(lAccent, lBg)}",
                MagpieAccentEngine.contrast(lAccent, lBg) >= 4.45,
            )

            val dark = MagpieAccentEngine.buildColors(dark = true, accentHex = preset.hex, hasWallpaper = false)
            val dAccent = MagpieAccentEngine.Rgb(dark.accent.red * 255.0, dark.accent.green * 255.0, dark.accent.blue * 255.0)
            val dCard = MagpieAccentEngine.Rgb(dark.card.red * 255.0, dark.card.green * 255.0, dark.card.blue * 255.0)
            assertTrue(
                "dark contrast < 4.5 for ${preset.hex}: ${MagpieAccentEngine.contrast(dAccent, dCard)}",
                MagpieAccentEngine.contrast(dAccent, dCard) >= 4.45,
            )
        }
    }

    @Test
    fun pureBlackAccentInDarkModeProducesTrueBlackCanvas() {
        val oled = MagpieAccentEngine.buildColors(dark = true, accentHex = "#000000", hasWallpaper = false)
        assertEquals(0f, oled.bg.red, 0.01f)
        assertEquals(0f, oled.bg.green, 0.01f)
        assertEquals(0f, oled.bg.blue, 0.01f)
        assertTrue("pure black dark accent should lift to bright ink", oled.accent.red > 0.7f)
    }

    @Test
    fun wallpaperMakesCanvasTransparentWhileKeepingCardsAndSheetsOpaque() {
        val wall = MagpieAccentEngine.buildColors(dark = false, accentHex = "#0d9488", hasWallpaper = true, wallpaperShow = 40)
        assertTrue(wall.hasWallpaper)
        assertEquals(Color.Transparent, wall.canvas)
        assertEquals("cards stay solid crisp paper over wallpaper", 1f, wall.card.alpha, 0.001f)
        assertEquals("sheet modal must remain opaque", 1f, wall.sheet.alpha, 0.001f)
        assertEquals("navBar stays solid crisp opaque", 1f, wall.navBar.alpha, 0.001f)
        assertEquals("custom accent should harmonize primary CTA", wall.accent, wall.primaryBtn)
        assertEquals("custom accent CTA ink should match accentFg", wall.accentFg, wall.onPrimaryBtn)

        val defaultLight = MagpieAccentEngine.buildColors(dark = false, accentHex = "", hasWallpaper = false)
        assertEquals("default theme keeps monochrome ink CTA", defaultLight.ink, defaultLight.primaryBtn)
    }

    @Test
    fun customGridContainsExpectedValidHexSwatches() {
        assertEquals(MagpieAccentEngine.CUSTOM_HUES.size * 5, MagpieAccentEngine.CUSTOM_GRID_HEXES.size)
        for (hex in MagpieAccentEngine.CUSTOM_GRID_HEXES) {
            assertNotNull("invalid hex $hex", MagpieAccentEngine.parseColorOrNull(hex))
        }
    }
}
