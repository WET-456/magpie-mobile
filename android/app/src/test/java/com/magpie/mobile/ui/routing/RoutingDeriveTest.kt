package com.magpie.mobile.ui.routing

import com.magpie.mobile.data.RouteHistoryResponse
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RouteTally
import com.magpie.mobile.data.RouteUsage
import com.magpie.mobile.data.RouteWeighed
import com.magpie.mobile.data.ServedProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class RoutingDeriveTest {

    @Test
    fun cacheRateMatchesDesktopFormula() {
        val route = RouteItem(
            usage = listOf(RouteUsage(input = 1446, cacheRead = 811_000, cacheWrite = 0)),
        )
        assertEquals("99.82%", cacheRate(route))
    }

    @Test
    fun tokPerSecComputesDecodeSpeed() {
        val route = RouteItem(
            done = true,
            out = 1080,
            reasoning = 0,
            flow = 20_000L,
            ms = 22_000L,
            ttft = 2_000L,
        )
        assertEquals(54, tokPerSec(route))
    }

    @Test
    fun byteTokenAndTimeFormattersMatchDesktop() {
        assertEquals("24 B", fmtBytes(24L))
        assertEquals("4.0 KiB", fmtBytes(4096L))
        assertEquals("813.6k", fmtTok(813_600))
        assertEquals("1.05M", fmtK(1_050_000))
        assertNotNull(parseGoTime("2026-12-31T00:10:21.123456789+08:00"))
    }

    @Test
    fun seatLine2FollowsPriorityOrder() {
        val bal = RouteWeighed(kind = "provider", balance = 7.94, unit = "usd")
        assertEquals("余额 $7.94", seatLine2(bal, 1))

        val pct = RouteWeighed(kind = "account", known = true, used = 0.37)
        assertEquals("剩余 63%", seatLine2(pct, 1))

        val keyUnknown = RouteWeighed(kind = "key")
        assertEquals("剩余额度未知", seatLine2(keyUnknown, 1))

        val provOne = RouteWeighed(kind = "provider")
        assertEquals("一个密钥", seatLine2(provOne, 1))
        assertEquals("3 个密钥", seatLine2(provOne, 3))
    }

    @Test
    fun buildAccountsFiltersDeletedProvidersAndSupportsWasRename() {
        val tRenamed = RouteTally(id = "s1", provider = "old-w", name = "Old", kind = "provider", model = "m1", tried = 11, ok = 11, last = 1000L, accountId = "acc-1")
        val tRemovedAcct = RouteTally(id = "s2", provider = "weason", name = "weason", kind = "account", who = "gone@a.com", accountId = "acc-gone")
        val tDeletedProv = RouteTally(id = "s3", provider = "deleted", name = "deleted", kind = "key", who = "...AAAA")

        val serves = mapOf(
            "weason" to ServedProvider(name = "weason", was = listOf("old-w"), accounts = listOf("acc-1")),
        )
        val withServes = buildAccounts(
            history = RouteHistoryResponse(tallies = listOf(tRenamed, tRemovedAcct, tDeletedProv), serves = serves),
            traceRoutes = emptyList(),
            masker = AccountMasker.Empty,
        )
        assertEquals(1, withServes.size)
        assertEquals("weason", withServes[0].id)
        assertEquals(1, withServes[0].seats.size)
        assertEquals("s1", withServes[0].seats[0].id)

        val withoutServes = buildAccounts(
            history = RouteHistoryResponse(tallies = listOf(tRenamed, tDeletedProv), serves = null),
            traceRoutes = emptyList(),
            masker = AccountMasker.Empty,
        )
        assertEquals(2, withoutServes.size)
    }
}
