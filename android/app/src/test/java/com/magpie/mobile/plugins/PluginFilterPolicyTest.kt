package com.magpie.mobile.plugins

import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.QuotaWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class PluginFilterPolicyTest {

    @Test
    fun hidesAgentPageAndDesktopCliPluginsByDefault() {
        val listings = listOf(
            PluginListingItem(`package` = "@magpie-community/opencode-kiro-auth", name = "Kiro", kind = ""),
            PluginListingItem(`package` = "@magpie-community/opencode-qoder-auth", name = "Qoder", kind = ""),
            PluginListingItem(`package` = "@magpie-community/middleware-thinking", name = "Thinking", kind = "middleware"),
            PluginListingItem(`package` = "@magpie-community/agent-freefall", name = "Freefall", kind = "agent"),
            PluginListingItem(`package` = "@magpie-community/page-dashboard", name = "Custom Page", kind = "page"),
            PluginListingItem(`package` = "@magpie-community/opencode-agy-tui-auth", name = "Antigravity TUI", kind = ""),
            PluginListingItem(`package` = "@magpie-community/opencode-grok-auth", name = "Grok", kind = ""),
        )

        val defaultVisible = PluginFilterPolicy.visibleListings(listings, includeDesktopOrAgent = false)
        assertEquals(4, defaultVisible.size)
        assertEquals(
            listOf("Kiro", "Qoder", "Thinking", "Antigravity TUI"),
            defaultVisible.map { it.name },
        )
        assertEquals(3, PluginFilterPolicy.hiddenDesktopCount(listings))
        assertTrue(PluginFilterPolicy.isDesktopBuiltin("skydive"))
        assertTrue(!PluginFilterPolicy.isDesktopBuiltin("warmups"))

        val optInVisible = PluginFilterPolicy.visibleListings(listings, includeDesktopOrAgent = true)
        assertEquals(listings.size, optInVisible.size)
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
