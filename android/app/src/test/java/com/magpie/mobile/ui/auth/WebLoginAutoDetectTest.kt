package com.magpie.mobile.ui.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebLoginAutoDetectTest {

    @Test
    fun mergeCookieStringsDeduplicatesAndKeepsLatestValue() {
        val merged = WebCredentialHelper.mergeCookieStrings(
            listOf(
                "a=1; session=old; _ga=GA1.2.3",
                "session=new_token_123456; uid=u99",
                null,
                "   ",
            ),
        )
        val map = WebCredentialHelper.parseCookieMap(merged)
        assertEquals("1", map["a"])
        assertEquals("new_token_123456", map["session"])
        assertEquals("u99", map["uid"])
        assertEquals("GA1.2.3", map["_ga"])
    }

    @Test
    fun isCookiePlausibleEnforcesRequiredKeysCaseInsensitively() {
        val baseline = "_ga=GA1.1; csrf=abc"
        assertFalse(
            WebCredentialHelper.isCookiePlausible(
                candidate = "_ga=GA1.1; csrf=abc; other=12345678901234567890",
                baselineCookie = baseline,
                requiredKeys = listOf("login_aliyunid_ticket"),
            ),
        )
        assertTrue(
            WebCredentialHelper.isCookiePlausible(
                candidate = "_ga=GA1.1; LOGIN_ALIYUNID_TICKET=ticket_xyz",
                baselineCookie = baseline,
                requiredKeys = listOf("login_aliyunid_ticket"),
            ),
        )
    }

    @Test
    fun isCookiePlausibleRejectsNoiseOnlyChangesAndAcceptsNewAuthCookie() {
        val baseline = "_ga=GA1.1.old; csrf_token=init12345678901234567890"
        // Only analytics / csrf / anonymous visitor SDK cookies changed -> still not logged in
        assertFalse(
            WebCredentialHelper.isCookiePlausible(
                candidate = "_ga=GA1.1.new; csrf_token=updated9876543210; _fbp=fb.1.2.3; sajssdk_2015_cross_new_user=1; ab_bucket=control_0123456789",
                baselineCookie = baseline,
            ),
        )
        // Too short even if auth-named
        assertFalse(
            WebCredentialHelper.isCookiePlausible(
                candidate = "sid=123",
                baselineCookie = "",
            ),
        )
        // Real auth cookie appears
        assertTrue(
            WebCredentialHelper.isCookiePlausible(
                candidate = "$baseline; auth_session=eyJhbGciOiJIUzI1NiJ9.payload",
                baselineCookie = baseline,
            ),
        )
    }

    @Test
    fun decodeJsEncodedCallbackUnquotesAndDecodesUriComponent() {
        assertEquals("", decodeJsEncodedCallback(null))
        assertEquals("", decodeJsEncodedCallback("null"))
        assertEquals("", decodeJsEncodedCallback("\"\""))
        assertEquals("tok=a; b=c", decodeJsEncodedCallback("\"tok%3Da%3B%20b%3Dc\""))
    }

    @Test
    fun pluginWebLoginCatalogResolvesKnownCookiePluginsAndFallbackKeysUrl() {
        val qwen = PluginWebLoginCatalog.find(pid = "qwen-token-plan-cookie")
        assertNotNull(qwen)
        assertEquals("https://bailian.console.aliyun.com/", qwen?.loginUrl)
        assertTrue(qwen?.requiredCookieKeys?.contains("login_aliyunid_ticket") == true)

        val fallback = PluginWebLoginCatalog.find(pid = "custom-sub", keysUrl = "https://example.com/keys")
        assertNotNull(fallback)
        assertEquals("https://example.com/keys", fallback?.loginUrl)

        assertTrue(PluginWebLoginCatalog.looksLikeWebCredentialPrompt("cookie", "Paste browser cookie"))
        assertTrue(PluginWebLoginCatalog.looksLikeWebCredentialPrompt("", "在 DevTools Network 请求标头里找到 Cookie"))
        assertFalse(PluginWebLoginCatalog.looksLikeWebCredentialPrompt("region", "Select region"))
    }

    @Test
    fun baiduDuMateProfileAndAutoCaptureRulesMatchAllPluginVariants() {
        val byPid = PluginWebLoginCatalog.find(pid = "dumate")
        assertNotNull(byPid)
        assertTrue(byPid!!.anyRequiredCookieKeys.contains("bce-sessionid"))
        assertTrue(byPid.anyRequiredCookieKeys.contains("bce-long-term-sessionid"))
        assertTrue(byPid.preferredCookieKeys.contains("bce-user-info"))
        assertTrue(byPid.cookieDomains.contains("https://console.bce.baidu.com/"))
        assertTrue(byPid.cookieDomains.contains("https://www.dumate.cn/"))

        val byUrl = PluginWebLoginCatalog.find(
            pid = "custom-fork",
            signInUrl = "https://login.bce.baidu.com/?from=oa_dumate&redirect=https%3A%2F%2Fwww.dumate.cn%2F",
        )
        assertNotNull(byUrl)
        assertEquals(
            "https://login.bce.baidu.com/?from=oa_dumate&redirect=https%3A%2F%2Fwww.dumate.cn%2F",
            byUrl?.loginUrl,
        )

        // Should detect OAuth method:"code" with Cookie instructions as credential capture, NOT pure OAuth
        assertTrue(
            PluginWebLoginCatalog.shouldUseCredentialCapture(
                pasteCode = true,
                instructions = "在 Request Headers 里找到 Cookie 一行，把整段粘贴到下方",
                methodLabel = "百度账号浏览器登录",
                profile = byPid,
            ),
        )
        assertFalse(
            PluginWebLoginCatalog.shouldUseCredentialCapture(
                pasteCode = false,
                instructions = "Sign in in browser",
                profile = byPid,
            ),
        )
        assertFalse(
            PluginWebLoginCatalog.shouldUseCredentialCapture(
                pasteCode = true,
                instructions = "Paste the 8-digit authorization code shown on the page",
                profile = null,
            ),
        )

        // Holding off on login.bce.baidu.com until bce-user-info arrives OR redirect to homepage finishes
        val loginUrl = "https://login.bce.baidu.com/?from=oa_dumate"
        val homeUrl = "https://console.bce.baidu.com/"
        val staleBaseline = "BAIDUID=old; bce-sessionid=stale_tok_123"
        assertFalse(
            WebCredentialHelper.isCookiePlausible(
                candidate = staleBaseline,
                baselineCookie = staleBaseline,
                anyRequiredKeys = byPid.anyRequiredCookieKeys,
                preferredKeys = byPid.preferredCookieKeys,
                currentUrl = loginUrl,
            ),
        )
        // New bce-sessionid written on login host without bce-user-info yet -> wait for redirect
        assertFalse(
            WebCredentialHelper.isCookiePlausible(
                candidate = "BAIDUID=old; bce-sessionid=fresh_tok_456",
                baselineCookie = staleBaseline,
                anyRequiredKeys = byPid.anyRequiredCookieKeys,
                preferredKeys = byPid.preferredCookieKeys,
                currentUrl = loginUrl,
            ),
        )
        // Once redirected to console.bce.baidu.com homepage -> plausible even with either session cookie
        assertTrue(
            WebCredentialHelper.isCookiePlausible(
                candidate = "BAIDUID=old; bce-long-term-sessionid=fresh_long_789; bce-user-info=\"u:1;role=p\"",
                baselineCookie = staleBaseline,
                anyRequiredKeys = byPid.anyRequiredCookieKeys,
                preferredKeys = byPid.preferredCookieKeys,
                currentUrl = homeUrl,
            ),
        )
        // Quote-aware parsing preserves semicolons inside quoted cookie values
        val parsed = WebCredentialHelper.parseCookieMap("bce-sessionid=abc; bce-user-info=\"u:1;role=p\"; BDUSS=xyz==")
        assertEquals("abc", parsed["bce-sessionid"])
        assertEquals("\"u:1;role=p\"", parsed["bce-user-info"])
        assertEquals("xyz==", parsed["BDUSS"])
    }

    @Test
    fun resolveBrowserTrackCleanlySplitsPluginDrivenVsAppDriven() {
        // Track A: plugin launches its own CDP browser (`opened=true`, method:"auto")
        assertEquals(
            SignInBrowserTrack.PLUGIN_DRIVEN,
            PluginWebLoginCatalog.resolveBrowserTrack(
                opened = true,
                pasteCode = false,
                pasteCallback = false,
                pasteKey = false,
                url = "https://login.bce.baidu.com/",
            ),
        )
        // Track A: plugin returns empty url in method:"auto" and spawns CDP in callback() without setting opened=true
        assertEquals(
            SignInBrowserTrack.PLUGIN_DRIVEN,
            PluginWebLoginCatalog.resolveBrowserTrack(
                opened = false,
                pasteCode = false,
                pasteCallback = false,
                pasteKey = false,
                url = "",
            ),
        )
        // Track A: active CDP session always takes ownership
        assertEquals(
            SignInBrowserTrack.PLUGIN_DRIVEN,
            PluginWebLoginCatalog.resolveBrowserTrack(
                opened = false,
                pasteCode = false,
                pasteCallback = true,
                pasteKey = false,
                url = "https://auth.example.com/oauth",
                hasActiveCdpSession = true,
            ),
        )
        // Track B: paste-cookie plugin that sets `opened=true` only to suppress desktop auto-open (e.g. dumate-plus manual)
        assertEquals(
            SignInBrowserTrack.APP_DRIVEN,
            PluginWebLoginCatalog.resolveBrowserTrack(
                opened = true,
                pasteCode = true,
                pasteCallback = false,
                pasteKey = false,
                url = "",
            ),
        )
        // Track B: standard OAuth method:"auto" with a login URL where plugin does not launch a browser
        assertEquals(
            SignInBrowserTrack.APP_DRIVEN,
            PluginWebLoginCatalog.resolveBrowserTrack(
                opened = false,
                pasteCode = false,
                pasteCallback = false,
                pasteKey = false,
                url = "https://auth.example.com/authorize",
            ),
        )
        // Track B: paste-callback OAuth login where plugin does not launch a browser
        assertEquals(
            SignInBrowserTrack.APP_DRIVEN,
            PluginWebLoginCatalog.resolveBrowserTrack(
                opened = false,
                pasteCode = false,
                pasteCallback = true,
                pasteKey = false,
                url = "https://auth.example.com/oauth",
            ),
        )
    }
}
