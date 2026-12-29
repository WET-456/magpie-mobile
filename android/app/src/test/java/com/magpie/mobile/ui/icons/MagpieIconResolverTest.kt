package com.magpie.mobile.ui.icons

import org.junit.Assert.assertEquals
import org.junit.Test

class MagpieIconResolverTest {
    private val base = "http://127.0.0.1:3426"

    @Test
    fun blankIconHasNothingToLoad() {
        assertEquals(MagpieIconSource.Blank, MagpieIconResolver.resolve("", base))
        assertEquals(MagpieIconSource.Blank, MagpieIconResolver.resolve(null, base))
        assertEquals(MagpieIconSource.Blank, MagpieIconResolver.resolve("   ", base))
    }

    @Test
    fun monochromeBundledSvgIsTinted() {
        assertEquals(
            MagpieIconSource.Remote("$base/icons/openai.svg", tint = true),
            MagpieIconResolver.resolve("openai", base),
        )
        assertEquals(
            MagpieIconSource.Remote("$base/icons/githubcopilot.svg", tint = true),
            MagpieIconResolver.resolve("githubcopilot", "$base/"),
        )
    }

    @Test
    fun colorSuffixedSvgKeepsItsColours() {
        assertEquals(
            MagpieIconSource.Remote("$base/icons/gemini-color.svg", tint = false),
            MagpieIconResolver.resolve("gemini-color", base),
        )
    }

    @Test
    fun pngIconsLoadAsPngWithoutTint() {
        assertEquals(
            MagpieIconSource.Remote("$base/icons/crush.png", tint = false),
            MagpieIconResolver.resolve("crush", base),
        )
        assertEquals(
            MagpieIconSource.Remote("$base/icons/copilot-app.png", tint = false),
            MagpieIconResolver.resolve("copilot-app", base),
        )
    }

    @Test
    fun keptFileIconsGoThroughAuthenticatedApiIcons() {
        assertEquals(
            MagpieIconSource.Remote("$base/api/icons/ab12cd.png", tint = false),
            MagpieIconResolver.resolve("file:ab12cd.png", base),
        )
        // encodeURIComponent: space as %20 (never +), slashes and non-ASCII escaped
        assertEquals(
            MagpieIconSource.Remote("$base/api/icons/My%20Icon%2Fa%E5%9B%BE.svg", tint = false),
            MagpieIconResolver.resolve("file:My Icon/a图.svg", base),
        )
    }

    @Test
    fun urlsAndGenericFallBackToGenericGlyph() {
        assertEquals(MagpieIconSource.Generic, MagpieIconResolver.resolve("generic", base))
        assertEquals(MagpieIconSource.Generic, MagpieIconResolver.resolve("https://example.com/x.png", base))
        assertEquals(MagpieIconSource.Generic, MagpieIconResolver.resolve("some/path", base))
        assertEquals(MagpieIconSource.Generic, MagpieIconResolver.resolve("file:", base))
        // no web UI to load from
        assertEquals(MagpieIconSource.Generic, MagpieIconResolver.resolve("openai", ""))
    }

    @Test
    fun encodeURIComponentMatchesJavaScript() {
        assertEquals("A-z_0.9!~*'()", MagpieIconResolver.encodeURIComponent("A-z_0.9!~*'()"))
        assertEquals("a%20b%2Bc%26d%3D%3F%23", MagpieIconResolver.encodeURIComponent("a b+c&d=?#"))
    }

    @Test
    fun builtinSubscriptionIconsMatchGoNames() {
        assertEquals("codex-color", MagpieIconResolver.builtinSubscriptionIcon("codex"))
        assertEquals("openai", MagpieIconResolver.builtinSubscriptionIcon("chatgpt-api"))
        assertEquals("githubcopilot", MagpieIconResolver.builtinSubscriptionIcon("copilot"))
        assertEquals("geminicli-color", MagpieIconResolver.builtinSubscriptionIcon("gemini"))
        assertEquals("", MagpieIconResolver.builtinSubscriptionIcon("unknown"))
    }
}
