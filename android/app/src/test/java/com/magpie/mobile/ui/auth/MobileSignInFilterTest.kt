package com.magpie.mobile.ui.auth

import com.magpie.mobile.data.PluginPromptOption
import com.magpie.mobile.data.PluginSubMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileSignInFilterTest {

    @Test
    fun filtersDesktopClientAndLocalBrowserMethodsWhilePreservingOriginalIndices() {
        val methods = listOf(
            PluginSubMethod(type = "oauth", label = "ZCode app"),
            PluginSubMethod(type = "api", label = "GLM Coding Plan API key"),
            PluginSubMethod(type = "oauth", label = "Cursor desktop app"),
            PluginSubMethod(type = "oauth", label = "Cursor (browser)"),
            PluginSubMethod(type = "oauth", label = "Kiro CLI"),
            PluginSubMethod(type = "api", label = "Kiro API key (ksk_…)"),
            PluginSubMethod(type = "oauth", label = "WorkBuddy AI desktop"),
            PluginSubMethod(type = "oauth", label = "WorkBuddy AI (browser)"),
            PluginSubMethod(type = "oauth", label = "Use the Warp app"),
            PluginSubMethod(type = "api", label = "Warp refresh token"),
            PluginSubMethod(type = "oauth", label = "Agnes browser sign-in (opens Chrome/Edge)"),
            PluginSubMethod(type = "oauth", label = "Devin CLI"),
            PluginSubMethod(type = "oauth", label = "Devin (browser)"),
        )

        val kept = MobileSignInFilter.filterMethods(methods)
        assertEquals(
            listOf(
                1 to "GLM Coding Plan API key",
                3 to "Cursor (browser)",
                5 to "Kiro API key (ksk_…)",
                7 to "WorkBuddy AI (browser)",
                9 to "Warp refresh token",
                12 to "Devin (browser)",
            ),
            kept.map { it.originalIndex to it.method.label },
        )
    }

    @Test
    fun filtersChineseAndPromptOptionsReadingLocalClientOrBrowserState() {
        val options = listOf(
            PluginPromptOption(value = "desktop", label = "cursor-agent", hint = "Read existing login from local CLI"),
            PluginPromptOption(value = "chrome", label = "从 Chrome 读取登录态", hint = "复用桌面浏览器 Cookie"),
            PluginPromptOption(value = "keychain", label = "Import API key from macOS Keychain"),
            PluginPromptOption(value = "oauth", label = "Trae account (browser)", hint = "Opens web sign-in"),
            PluginPromptOption(value = "pat", label = "Sign in with Qoder PAT"),
            PluginPromptOption(value = "cookie", label = "手动粘贴 Cookie 登录", hint = "在网页登录后复制 Cookie"),
        )

        val kept = MobileSignInFilter.filterPromptOptions(options)
        assertEquals(listOf("oauth", "pat", "cookie"), kept.map { it.value })
    }

    @Test
    fun keepsValidWebOAuthAndManualCredentialOptions() {
        assertFalse(MobileSignInFilter.isDesktopLocalLoginOption("Zed (browser)"))
        assertFalse(MobileSignInFilter.isDesktopLocalLoginOption("OAuth 网页登录"))
        assertFalse(MobileSignInFilter.isDesktopLocalLoginOption("Device code sign-in"))
        assertTrue(MobileSignInFilter.isDesktopLocalLoginOption("读取本机客户端登录态"))
        assertTrue(MobileSignInFilter.isDesktopLocalLoginOption("复用已有登录态"))
    }
}
