package com.magpie.mobile.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AndroidBrowserBridgeTest {

    @Test
    fun desktopBrowserBrandDefaultsToEdgeAndParsesCaseInsensitively() {
        assertEquals(DesktopBrowserBrand.EDGE, DesktopBrowserBrand.fromId(null))
        assertEquals(DesktopBrowserBrand.EDGE, DesktopBrowserBrand.fromId(""))
        assertEquals(DesktopBrowserBrand.EDGE, DesktopBrowserBrand.fromId("unknown"))
        assertEquals(DesktopBrowserBrand.CHROME, DesktopBrowserBrand.fromId("CHROME"))
        assertEquals(DesktopBrowserBrand.CHROMIUM, DesktopBrowserBrand.fromId("chromium"))
        assertEquals(DesktopBrowserBrand.BRAVE, DesktopBrowserBrand.fromId("Brave"))
        assertEquals("Edg", DesktopBrowserBrand.EDGE.cdpProduct)
        assertEquals("Microsoft Edge", DesktopBrowserBrand.EDGE.secChBrand)
        assertEquals(".config/microsoft-edge/msedge", DesktopBrowserBrand.EDGE.homeConfigRelPath)
    }

    @Test
    fun expandCookieProbeUrlsCoversBaiduDuMateAndHuaweiPortalsBroadToSpecific() {
        val baidu = AndroidBrowserBridge.expandCookieProbeUrls(
            initialUrl = "https://login.bce.baidu.com/?from=oa_dumate&redirect=https%3A%2F%2Fwww.dumate.cn%2F",
            currentUrl = "https://www.dumate.cn/",
        )
        val urls = baidu.map { it.first }
        assertTrue(urls.contains("https://baidu.com/"))
        assertTrue(urls.contains("https://bce.baidu.com/"))
        assertTrue(urls.contains("https://console.bce.baidu.com/"))
        assertTrue(urls.contains("https://www.dumate.cn/"))
        // Broadest domain comes before subdomain so parent cookies attach `.baidu.com`
        assertTrue(urls.indexOf("https://baidu.com/") < urls.indexOf("https://console.bce.baidu.com/"))

        val huawei = AndroidBrowserBridge.expandCookieProbeUrls(
            initialUrl = "https://auth.huaweicloud.com/authui/login.html",
            currentUrl = "https://console.huaweicloud.com/console/",
        ).map { it.first }
        assertTrue(huawei.contains("https://huaweicloud.com/"))
        assertTrue(huawei.contains("https://console.huaweicloud.com/"))
    }

    @Test
    fun buildStructuredCookiesPreservesParentDomainAndHostSpecificCsrfOverride() {
        val cookies = AndroidBrowserBridge.buildStructuredCookies(
            listOf(
                ".baidu.com" to "BAIDUID=111; BDUSS=bduss_tok",
                "bce.baidu.com" to "BAIDUID=111; BDUSS=bduss_tok; bce-sessionid=sess_abc",
                "console.bce.baidu.com" to "BAIDUID=111; BDUSS=bduss_tok; bce-sessionid=sess_abc; bce-user-info=\"uid:99\"",
            ),
        )
        val map = cookies.associateBy { it.name }
        assertEquals(".baidu.com", map["BDUSS"]?.domain)
        assertEquals("bce.baidu.com", map["bce-sessionid"]?.domain)
        assertEquals("console.bce.baidu.com", map["bce-user-info"]?.domain)
        assertEquals("\"uid:99\"", map["bce-user-info"]?.value)
    }

    @Test
    fun buildCdpEvalWrapperJsProperlyEscapesQuotesAndNewlines() {
        val expr = "({access: localStorage.getItem(\"auth_token\"),\n ok: true})"
        val js = AndroidBrowserBridge.buildCdpEvalWrapperJs(expr)
        assertTrue(js.contains("encodeURIComponent"))
        assertTrue(js.contains("eval"))
        assertTrue(js.contains("\\\"auth_token\\\""))
        assertTrue(js.contains("\\n"))
    }
}
