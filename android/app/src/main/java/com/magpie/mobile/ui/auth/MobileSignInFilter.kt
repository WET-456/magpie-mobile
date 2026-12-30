package com.magpie.mobile.ui.auth

import com.magpie.mobile.data.PluginPromptOption
import com.magpie.mobile.data.PluginSubMethod

data class IndexedSignInMethod(
    val originalIndex: Int,
    val method: PluginSubMethod,
)

/**
 * Filters out desktop-only sign-in methods and interactive prompt choices that attempt to read
 * existing credentials from local desktop IDEs, CLIs, OS Keychains, or desktop browser profiles
 * (Chrome/Edge/Chromium/Brave/Safari), which do not exist in Android's app sandbox.
 *
 * Preserves [IndexedSignInMethod.originalIndex] so Go's `/api/plugin-signin/prompt` and
 * `/api/plugin-signin` still receive the exact method index expected by the plugin.
 */
object MobileSignInFilter {
    private val safeCredentialKeywords = listOf(
        "api key",
        "apikey",
        "refresh token",
        "pat",
        "personal access token",
        "device code",
        "oauth",
        "cookie",
        "manual",
        "手动",
        "粘贴",
        "密钥",
        "接口密钥",
    )

    private val desktopLocalPatterns = listOf(
        // Local desktop apps / IDEs
        Regex("""\bdesktop(\s+app)?\b""", RegexOption.IGNORE_CASE),
        Regex("""\bzcode\s+app\b""", RegexOption.IGNORE_CASE),
        Regex("""\buse\s+the\s+warp\s+app\b""", RegexOption.IGNORE_CASE),
        Regex("""\bcursor-agent\b""", RegexOption.IGNORE_CASE),
        Regex("""\blocal\s+[a-z0-9_-]+\s+(app|ide|client|cli)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(kiro|devin|qoder|cursor|zed|warp|trae|workbuddy|factory|atomcode|grok|agy|antigravity)\s+(cli|desktop|app|ide)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bfrom\s+(the\s+)?(desktop|app|cli|ide|client|keychain|browser|chrome|edge|brave|safari|file)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bimport\s+(from|existing|local)\b""", RegexOption.IGNORE_CASE),
        // Desktop browser CDP / local browser cookie extraction
        Regex("""\bagnes\s+browser\s+sign-?in\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(chrome|chromium|edge|brave|safari|arc|firefox)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bkeychain\b""", RegexOption.IGNORE_CASE),
        Regex("""\bexisting\s+(login|session|account|browser)\b""", RegexOption.IGNORE_CASE),
        // Chinese desktop-client / local-browser reading phrasing
        Regex("""(读取|复用|沿用|导入).{0,8}(客户端|桌面|本地|本机|浏览器|钥匙串|CLI|IDE|App)""", RegexOption.IGNORE_CASE),
        Regex("""(桌面端|桌面客户端|本地客户端|本机客户端|本机浏览器|已有登录态|已有客户端)"""),
    )

    fun isDesktopLocalLoginOption(
        label: String,
        hint: String = "",
        placeholder: String = "",
    ): Boolean {
        val combined = listOf(label, hint, placeholder).joinToString(" ").trim()
        if (combined.isEmpty()) return false
        val lower = combined.lowercase()
        // Never hide explicit API key / PAT / refresh-token / manual paste options
        if (safeCredentialKeywords.any { lower.contains(it) }) {
            // Unless it explicitly says "from keychain / chrome / desktop app"
            val explicitLocal = lower.contains("keychain") ||
                lower.contains("chrome") ||
                lower.contains("chromium") ||
                lower.contains("desktop app") ||
                lower.contains("钥匙串") ||
                lower.contains("读取客户端") ||
                lower.contains("读取浏览器")
            if (!explicitLocal) return false
        }
        return desktopLocalPatterns.any { it.containsMatchIn(combined) }
    }

    fun filterMethods(methods: List<PluginSubMethod>): List<IndexedSignInMethod> =
        methods.mapIndexedNotNull { idx, method ->
            if (isDesktopLocalLoginOption(method.label, "", method.placeholder)) null
            else IndexedSignInMethod(idx, method)
        }

    fun filterPromptOptions(options: List<PluginPromptOption>): List<PluginPromptOption> =
        options.filterNot { opt ->
            isDesktopLocalLoginOption(opt.label, opt.hint, opt.value)
        }
}
