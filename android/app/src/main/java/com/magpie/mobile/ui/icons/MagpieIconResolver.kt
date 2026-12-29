package com.magpie.mobile.ui.icons

/**
 * Where a Magpie `icon` field's picture comes from, decided exactly as desktop Magpie's
 * `icon(name)` in internal/gui/assets/app.js does it:
 *
 * - `file:<name>`: a picture magpie keeps (a plugin's package.json `magpie.icon`, a GitHub
 *   plugin's, or one the user gave a custom provider) → `<web>/api/icons/<encodeURIComponent>`,
 *   drawn in its own colours.
 * - anything else with `:` or `/` (a URL): magpie keeps pictures, never the page → generic.
 * - `generic` → the generic glyph.
 * - a bundled name ending in `-color`, or one of [PNG_ICONS] → `<web>/icons/<name>.svg|png`,
 *   drawn in its own colours.
 * - any other bundled name → `<web>/icons/<name>.svg`, a one-colour mark tinted with the
 *   foreground colour (desktop draws it as a CSS mask in `currentColor`).
 * - blank → nothing to load; the caller draws its fallback glyph.
 */
sealed interface MagpieIconSource {
    /** An image to load; [tint] says it is a one-colour mark to draw in the text colour. */
    data class Remote(val url: String, val tint: Boolean) : MagpieIconSource

    /** Desktop's `generic` glyph: a URL, the literal `generic`, or a picture that failed. */
    data object Generic : MagpieIconSource

    /** No icon given at all. */
    data object Blank : MagpieIconSource
}

object MagpieIconResolver {
    /** Bundled icons shipped as PNG, from app.js's `pngIcons`. */
    val PNG_ICONS: Set<String> = setOf(
        "aigocode", "crush", "zcode", "alma", "hanako", "cindy", "lody", "typesafe", "atomcode",
        "snow", "mlx-serve", "gpustack", "mothx", "zoo-code", "kimi-code-desktop", "catpaw",
        "openbot", "avibe", "kun", "nowledge-mem", "orca", "pi-desktop", "popagent", "hindsight",
        "copilot-app",
    )

    fun resolve(icon: String?, webBaseUrl: String): MagpieIconSource {
        val name = icon?.trim().orEmpty()
        if (name.isEmpty()) return MagpieIconSource.Blank
        if (name == "generic") return MagpieIconSource.Generic
        val base = webBaseUrl.trim().trimEnd('/')
        if (name.startsWith("file:")) {
            val file = name.removePrefix("file:")
            if (file.isEmpty() || base.isEmpty()) return MagpieIconSource.Generic
            return MagpieIconSource.Remote("$base/api/icons/${encodeURIComponent(file)}", tint = false)
        }
        if (name.contains(':') || name.contains('/')) return MagpieIconSource.Generic
        if (base.isEmpty()) return MagpieIconSource.Generic
        val png = name in PNG_ICONS
        return if (png || name.endsWith("-color")) {
            MagpieIconSource.Remote("$base/icons/$name.${if (png) "png" else "svg"}", tint = false)
        } else {
            MagpieIconSource.Remote("$base/icons/$name.svg", tint = true)
        }
    }

    /**
     * JavaScript's `encodeURIComponent`: UTF-8 percent-encoding of everything except
     * `A-Z a-z 0-9 - _ . ! ~ * ' ( )`. (URLEncoder writes spaces as `+`, which a path
     * segment would keep literally.)
     */
    fun encodeURIComponent(s: String): String {
        val keep = "-_.!~*'()"
        val sb = StringBuilder(s.length + 8)
        for (b in s.toByteArray(Charsets.UTF_8)) {
            val ch = (b.toInt() and 0xFF)
            val c = ch.toChar()
            if (ch < 0x80 && (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || keep.indexOf(c) >= 0)) {
                sb.append(c)
            } else {
                sb.append('%').append(HEX[ch shr 4]).append(HEX[ch and 0x0F])
            }
        }
        return sb.toString()
    }

    /**
     * Icons for the built-in subscriptions the mobile Add sheet lists, as Go names them
     * (internal/provider account.go, chatgpt_api.go, google.go).
     */
    fun builtinSubscriptionIcon(id: String): String = when (id) {
        "codex" -> "codex-color"
        "chatgpt-api" -> "openai"
        "copilot" -> "githubcopilot"
        "gemini" -> "geminicli-color"
        else -> ""
    }

    private val HEX = "0123456789ABCDEF".toCharArray()
}
