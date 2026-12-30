package com.magpie.mobile.plugins

import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginNpmMeta
import com.magpie.mobile.data.QuotaWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PluginFilterPolicyTest {

    @Test
    fun showsMobileAccountAndPagePluginsWhileHidingDesktopAndAgentPlugins() {
        val listings = listOf(
            PluginListingItem(`package` = "@magpie-community/opencode-kiro-auth", name = "Kiro", kind = ""),
            PluginListingItem(`package` = "@magpie-community/opencode-qoder-auth", name = "Qoder", kind = ""),
            PluginListingItem(`package` = "@magpie-community/opencode-sub2api-account-auth", name = "Sub2API Account", kind = ""),
            PluginListingItem(`package` = "@magpie-community/middleware-thinking", name = "Thinking", kind = "middleware"),
            PluginListingItem(`package` = "@magpie-community/page-window-warmup", name = "Window Warmup", kind = "page"),
            PluginListingItem(`package` = "@magpie-community/page-model-quota", name = "Model Quota", kind = "page"),
            PluginListingItem(`package` = "@magpie-community/page-fleet", name = "Fleet", kind = "page"),
            PluginListingItem(`package` = "@magpie-community/agent-freefall", name = "Freefall", kind = "agent"),
            PluginListingItem(`package` = "@magpie-community/page-agent-office", name = "Agent Office", kind = "page"),
            PluginListingItem(`package` = "@magpie-community/opencode-agy-tui-auth", name = "Antigravity TUI", kind = ""),
            PluginListingItem(`package` = "@magpie-community/opencode-grok-auth", name = "Grok", kind = ""),
            PluginListingItem(`package` = "@magpie-community/opencode-agy-cli-auth", name = "Antigravity CLI", kind = ""),
        )

        val defaultVisible = PluginFilterPolicy.visibleListings(listings, includeDesktopOrAgent = false)
        assertEquals(7, defaultVisible.size)
        assertEquals(
            listOf("Kiro", "Qoder", "Sub2API Account", "Thinking", "Window Warmup", "Model Quota", "Fleet"),
            defaultVisible.map { it.name },
        )
        assertEquals(5, PluginFilterPolicy.hiddenDesktopCount(listings))
        assertEquals(MobilePluginTier.ACCOUNT_AND_PAGE, PluginFilterPolicy.classifyListing(listings[4]))
        assertTrue(PluginFilterPolicy.isAccountManagementPlugin("@magpie-community/opencode-sub2api-account-auth"))
        assertTrue(PluginFilterPolicy.isAccountManagementPlugin("@magpie-community/page-window-warmup", "page"))
        assertTrue(!PluginFilterPolicy.isAccountManagementPlugin("@magpie-community/page-agent-office", "page"))
        assertTrue(PluginFilterPolicy.isDesktopBuiltin("skydive"))
        assertTrue(!PluginFilterPolicy.isDesktopBuiltin("warmups"))

        val optInVisible = PluginFilterPolicy.visibleListings(listings, includeDesktopOrAgent = true)
        assertEquals(listings.size, optInVisible.size)

        // Curated fallbacks never duplicate already-listed packages
        val merged = PluginMarket.mergeCuratedMobileFallbacks(listings)
        assertEquals(1, merged.count { it.`package` == "@magpie-community/page-window-warmup" })
        assertTrue(merged.any { it.`package` == "@magpie-community/page-usage-tree" })
    }

    @Test
    fun filtersRealWorldDesktopPluginsWithoutFalsePositivesOnMobileOnes() {
        // True desktop-only plugins from live community catalog MUST be filtered
        val mustHide = listOf(
            PluginListingItem(`package` = "@magpie-community/opencode-antigravity-bridge", name = "Antigravity Bridge"),
            PluginListingItem(`package` = "@magpie-community/opencode-codebuddy-cli-auth", name = "CodeBuddy CLI"),
            PluginListingItem(`package` = "@magpie-community/opencode-dreamina-auth", name = "Dreamina"),
            PluginListingItem(`package` = "@magpie-community/magpie-muse-bridge", name = "Muse Bridge"),
            PluginListingItem(`package` = "claude-ag-zh", name = "Claude Desktop 汉化", kind = "page"),
            PluginListingItem(`package` = "magpie-workbuddy-turing-auth", name = "WorkBuddy Turing", summary = mapOf("en" to "Native macOS Turing Shield support")),
            PluginListingItem(`package` = "gemini-mcp-bridge", name = "Gemini Chrome", summary = mapOf("zh" to "操作本机 Chrome，不提取 Cookie")),
            PluginListingItem(`package` = "magpie-webai2api", name = "WebAI2API", summary = mapOf("zh" to "本地无头 sidecar 自动启动")),
            PluginListingItem(`package` = "magpie-hud", name = "鹊楼 HUD", summary = mapOf("zh" to "本机 AI coding agent 的桌面 HUD")),
            PluginListingItem(`package` = "busy-magpie", name = "Busy Magpie", kind = "middleware", summary = mapOf("zh" to "magpie 实时路由桌面挂件")),
            PluginListingItem(`package` = "ccx-claudecodex", name = "CCX", summary = mapOf("zh" to "用本机 zcode CLI 直接使用额度")),
            PluginListingItem(`package` = "custom-desktop-scraper", name = "XiaoYi", summary = mapOf("zh" to "复用本机桌面客户端登录态，无需 API key")),
            PluginListingItem(`package` = "custom-needs-cli", name = "NeedsCLI", npm = PluginNpmMeta(needs = "agy")),
        )
        mustHide.forEach { item ->
            assertEquals("Expected DESKTOP_OR_AGENT for ${item.`package`}", MobilePluginTier.DESKTOP_OR_AGENT, PluginFilterPolicy.classifyListing(item))
            assertNotNull("Expected reason for ${item.`package`}", PluginFilterPolicy.desktopReason(item))
        }

        // True mobile-usable plugins with tricky wording MUST stay visible!
        val mustKeep = listOf(
            PluginListingItem(`package` = "openkodo", name = "OpenKodo", summary = mapOf("en" to "Plan, usage windows and models")),
            PluginListingItem(`package` = "magpie-edgeone", name = "EdgeOne", summary = mapOf("en" to "EdgeOne Makers anonymous DeepSeek sandbox")),
            PluginListingItem(`package` = "magpie-doubao-translate", name = "豆包翻译", summary = mapOf("zh" to "通过 Cookie 直连豆包 AI，无需 Docker 或额外 API Key")),
            PluginListingItem(`package` = "magpie-dumate", name = "DuMate", summary = mapOf("zh" to "支持复用桌面端登录态或免装客户端的浏览器登录")),
            PluginListingItem(`package` = "magpie-deepaicode", name = "DeepAI Code", summary = mapOf("zh" to "直连上游，浏览器登录、桌面端凭据或 API Key 三路登录")),
            PluginListingItem(`package` = "agent-notify-hooks", name = "Agent Notify", kind = "hooks", summary = mapOf("zh" to "Agent 等待响应通知插件 — 11 个渠道")),
            PluginListingItem(`package` = "croli-bridge", name = "Croli", summary = mapOf("zh" to "反代喜鹊 Magpie 插件，不用下载客户端，就能代理 token")),
            PluginListingItem(`package` = "magpie-officeace", name = "OfficeAce & CodeArts", summary = mapOf("en" to "Huawei Cloud OAuth login and quota windows")),
            PluginListingItem(`package` = "magpie-fingerprint-lab", name = "模型指纹检测", kind = "page", summary = mapOf("zh" to "检测 magpie 供应商背后到底是哪个模型")),
        )
        mustKeep.forEach { item ->
            assertTrue(
                "Expected mobile-visible for ${item.`package`}, got reason=${PluginFilterPolicy.desktopReason(item)}",
                PluginFilterPolicy.classifyListing(item) != MobilePluginTier.DESKTOP_OR_AGENT,
            )
            assertNull("Expected null desktopReason for ${item.`package`}", PluginFilterPolicy.desktopReason(item))
        }
    }

    @Test
    fun quotaPaceMathMatchesT3CodeRemainingAndPaceSemantics() {
        val now = Instant.parse("2026-12-28T01:34:00Z")
        val sevenDays = 7L * 86400L

        // Weekly: 49% used (51% left), 21h 27m left in 7d -> slow pace
        val remSlow = 21L * 3600L + 27L * 60L
        val slowWin = QuotaWindow(
            name = "Weekly",
            used = 49.0,
            startsAt = now.minusSeconds(sevenDays - remSlow).toString(),
            resetsAt = now.plusSeconds(remSlow).toString(),
            resetSecs = remSlow,
            period = sevenDays,
        )
        val slowMeter = QuotaPaceMath.compute(slowWin, now.toEpochMilli())
        assertEquals(51.0, slowMeter.remainingPercent, 0.01)
        assertEquals("剩余 51%", slowMeter.rightLabel)
        assertEquals(QuotaPaceKind.SLOW, slowMeter.paceKind)
        assertEquals("用量消耗偏慢", slowMeter.paceLabelZh)
        assertEquals("↻ 21小时27分钟 后 +49%", slowMeter.resetCaptionZh)
        assertNotNull(slowMeter.remainingTimePercent)
        assertTrue(slowMeter.remainingTimePercent!! in 10.0..15.0)

        // Claude and GPT weekly: 23% used (77% left), 5d 22h left in 7d -> fast pace
        val remFast = 5L * 86400L + 22L * 3600L
        val fastWin = QuotaWindow(
            name = "Claude and GPT weekly",
            used = 23.0,
            startsAt = now.minusSeconds(sevenDays - remFast).toString(),
            resetsAt = now.plusSeconds(remFast).toString(),
            resetSecs = remFast,
            period = sevenDays,
        )
        val fastMeter = QuotaPaceMath.compute(fastWin, now.toEpochMilli())
        assertEquals(77.0, fastMeter.remainingPercent, 0.01)
        assertEquals(QuotaPaceKind.FAST, fastMeter.paceKind)
        assertEquals("用量消耗偏快", fastMeter.paceLabelZh)
        assertEquals("↻ 5天22小时 后 +23%", fastMeter.resetCaptionZh)

        // Session: 0% used (100% left), 40m left
        val sessWin = QuotaWindow(
            name = "Session",
            used = 0.0,
            resetSecs = 40L * 60L,
            period = 5L * 3600L,
        )
        val sessMeter = QuotaPaceMath.compute(sessWin, now.toEpochMilli())
        assertEquals(100.0, sessMeter.remainingPercent, 0.01)
        assertEquals("剩余 100%", sessMeter.rightLabel)
        assertEquals("40分钟 后重置", sessMeter.resetCaptionZh)
        assertEquals(QuotaPaceKind.SLOW, sessMeter.paceKind)
    }
}
