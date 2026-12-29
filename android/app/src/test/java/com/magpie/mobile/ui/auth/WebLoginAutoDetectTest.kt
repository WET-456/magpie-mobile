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
        assertFalse(PluginWebLoginCatalog.looksLikeWebCredentialPrompt("region", "Select region"))
    }
}
