package com.magpie.mobile.plugins

import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.QuotaWindow
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

enum class MobilePluginTier {
    /** Reverse-proxy subscription & multi-account provider plugins usable over /v1. */
    PROVIDER_PROXY,
    /** Account management, quota, warmup, billing & mobile-usable Magpie page/panel plugins. */
    ACCOUNT_AND_PAGE,
    /** Pure-Go / gateway middleware, privacy filters, request hooks and MCP tools. */
    MIDDLEWARE,
    /** Desktop-only CLI plugins, desktop Agent plugins, or desktop-only window pages. */
    DESKTOP_OR_AGENT,
}

object PluginFilterPolicy {
    private val desktopOnlyTokens = listOf(
        "grok-auth",
        "agy-cli",
        "inferyard",
        "claude-code-hook",
        "cursor-rules",
        "page-agent-office",
        "page-agent-console",
        "page-chat",
        "agent-",
    )

    private val accountManagementTokens = listOf(
        "sub2api",
        "window-warmup",
        "warmup",
        "model-quota",
        "usage-tree",
        "account-map",
        "usage-board",
        "model-pricing",
        "free-tokens",
        "page-fleet",
        "billing",
        "quota",
        "checkin",
        "account-auth",
    )

    fun isDesktopBuiltin(id: String): Boolean = id.trim().lowercase() == "skydive"

    fun isAccountManagementPlugin(pkg: String, kind: String = ""): Boolean {
        val normPkg = pkg.trim().lowercase()
        val normKind = kind.trim().lowercase()
        if (desktopOnlyTokens.any { normPkg.contains(it) } || normKind == "agent") return false
        return accountManagementTokens.any { normPkg.contains(it) } ||
            normPkg.endsWith("page-usage") ||
            normPkg.contains("page-usage@")
    }

    fun classifyListing(item: PluginListingItem): MobilePluginTier {
        val kind = item.kind.trim().lowercase()
        val pkg = item.`package`.trim().lowercase()
        if (kind == "agent" || desktopOnlyTokens.any { pkg.contains(it) }) {
            return MobilePluginTier.DESKTOP_OR_AGENT
        }
        if (kind == "page" || kind == "panel") {
            return MobilePluginTier.ACCOUNT_AND_PAGE
        }
        // middleware, request hooks, privacy filters and MCP tools all run inside magpie
        // itself, so they serve mobile agents too
        if (kind == "middleware" || kind == "hooks" || kind == "privacy" || kind == "tools" || pkg.contains("middleware-")) {
            return MobilePluginTier.MIDDLEWARE
        }
        return MobilePluginTier.PROVIDER_PROXY
    }

    fun classifyInstalled(item: PluginEntryItem): MobilePluginTier {
        val pkg = item.`package`.ifBlank { item.spec }.trim().lowercase()
        if (item.isAgent || desktopOnlyTokens.any { pkg.contains(it) }) {
            return MobilePluginTier.DESKTOP_OR_AGENT
        }
        if (item.isMiddleware || item.middlewareOnly || item.isGateway || item.isPrivacy || item.tools.isNotEmpty() || pkg.contains("middleware-")) {
            return MobilePluginTier.MIDDLEWARE
        }
        if (item.isPage && item.providers.isEmpty()) {
            return MobilePluginTier.ACCOUNT_AND_PAGE
        }
        return MobilePluginTier.PROVIDER_PROXY
    }

    fun visibleListings(
        listings: List<PluginListingItem>,
        includeDesktopOrAgent: Boolean,
    ): List<PluginListingItem> =
        if (includeDesktopOrAgent) listings
        else listings.filter { classifyListing(it) != MobilePluginTier.DESKTOP_OR_AGENT }

    fun hiddenDesktopCount(listings: List<PluginListingItem>): Int =
        listings.count { classifyListing(it) == MobilePluginTier.DESKTOP_OR_AGENT }
}

enum class QuotaPaceKind { SLOW, STEADY, FAST, UNKNOWN }

data class QuotaMeterModel(
    val remainingPercent: Double, // 0..100
    val usedPercent: Double,      // 0..100
    val remainingTimePercent: Double?, // 0..100 (position of vertical pace tick from left)
    val paceKind: QuotaPaceKind,
    val paceLabelZh: String,
    val resetCaptionZh: String,
    val rightLabel: String,
    val isTextOnly: Boolean,
)

object QuotaPaceMath {
    /**
     * Normalizes Go's QuotaWindow.Used (0..100, or fractional 0..1 if ever returned) to 0..100.
     * Computes T3 Code style remaining bar fill, remaining-time pace tick, and reset caption.
     */
    fun compute(window: QuotaWindow, nowMs: Long = System.currentTimeMillis()): QuotaMeterModel {
        val isTextOnly = window.text || (window.balanceText.isNotBlank() && window.limit <= 0.0 && window.used == 0.0)
        if (isTextOnly) {
            return QuotaMeterModel(
                remainingPercent = 100.0,
                usedPercent = 0.0,
                remainingTimePercent = null,
                paceKind = QuotaPaceKind.UNKNOWN,
                paceLabelZh = "",
                resetCaptionZh = formatResetCaption(window, 0.0, nowMs),
                rightLabel = window.balanceText.ifBlank { window.display.ifBlank { "—" } },
                isTextOnly = true,
            )
        }
        if (window.unlimited) {
            return QuotaMeterModel(
                remainingPercent = 100.0,
                usedPercent = 0.0,
                remainingTimePercent = null,
                paceKind = QuotaPaceKind.UNKNOWN,
                paceLabelZh = "",
                resetCaptionZh = formatResetCaption(window, 0.0, nowMs),
                rightLabel = "不限量",
                isTextOnly = false,
            )
        }

        val usedPct = normalizePercent(window.used)
        val remainingPct = (100.0 - usedPct).coerceIn(0.0, 100.0)
        val elapsedPct = computeElapsedPercent(window, nowMs)
        val remainingTimePct = elapsedPct?.let { (100.0 - it).coerceIn(0.0, 100.0) }

        val (paceKind, paceLabel) = if (remainingTimePct == null) {
            QuotaPaceKind.UNKNOWN to ""
        } else {
            val delta = remainingPct - remainingTimePct
            when {
                delta > 3.0 -> QuotaPaceKind.SLOW to "用量消耗偏慢"
                delta < -3.0 -> QuotaPaceKind.FAST to "用量消耗偏快"
                else -> QuotaPaceKind.STEADY to "消耗节奏平稳"
            }
        }

        val rightLabel = when {
            window.notReadSince.isNotBlank() -> "待刷新"
            window.balanceText.isNotBlank() -> window.balanceText
            window.display.isNotBlank() -> window.display
            else -> "剩余 ${remainingPct.roundToInt()}%"
        }

        return QuotaMeterModel(
            remainingPercent = remainingPct,
            usedPercent = usedPct,
            remainingTimePercent = remainingTimePct,
            paceKind = paceKind,
            paceLabelZh = paceLabel,
            resetCaptionZh = formatResetCaption(window, usedPct, nowMs),
            rightLabel = rightLabel,
            isTextOnly = false,
        )
    }

    private fun normalizePercent(raw: Double): Double {
        if (!raw.isFinite() || raw <= 0.0) return 0.0
        // Go's QuotaWindow.Used is 0..100 (e.g. 49.0 = 49% used).
        return raw.coerceIn(0.0, 100.0)
    }

    private fun computeElapsedPercent(window: QuotaWindow, nowMs: Long): Double? {
        val startMs = parseIsoMs(window.startsAt)
        val endMs = parseIsoMs(window.resetsAt)
        if (startMs != null && endMs != null && endMs > startMs && nowMs >= startMs && nowMs < endMs) {
            return (100.0 * (nowMs - startMs).toDouble() / (endMs - startMs).toDouble()).coerceIn(0.0, 100.0)
        }
        val remSecs = remainingSeconds(window, nowMs)
        if (window.period > 0 && remSecs > 0 && remSecs <= window.period) {
            val gone = (window.period - remSecs).toDouble()
            return (100.0 * gone / window.period.toDouble()).coerceIn(0.0, 100.0)
        }
        return null
    }

    private fun remainingSeconds(window: QuotaWindow, nowMs: Long): Long {
        val endMs = parseIsoMs(window.resetsAt)
        if (endMs != null && endMs > nowMs) {
            return (endMs - nowMs) / 1000L
        }
        return window.resetSecs.coerceAtLeast(0L)
    }

    private fun formatResetCaption(window: QuotaWindow, usedPct: Double, nowMs: Long): String {
        val secs = remainingSeconds(window, nowMs)
        if (secs <= 0L) return ""
        val dur = formatZhDuration(secs)
        val regain = usedPct.roundToInt()
        return if (regain > 0) "↻ $dur 后 +${regain}%" else "$dur 后重置"
    }

    fun formatZhDuration(secs: Long): String {
        val s = abs(secs)
        val days = s / 86400
        val hours = (s % 86400) / 3600
        val mins = (s % 3600) / 60
        return when {
            days > 0 && hours > 0 -> "${days}天${hours}小时"
            days > 0 -> "${days}天"
            hours > 0 && mins > 0 -> "${hours}小时${mins}分钟"
            hours > 0 -> "${hours}小时"
            mins > 0 -> "${mins}分钟"
            else -> "${s}秒"
        }
    }

    private fun parseIsoMs(raw: String): Long? {
        if (raw.isBlank()) return null
        return runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
    }
}
