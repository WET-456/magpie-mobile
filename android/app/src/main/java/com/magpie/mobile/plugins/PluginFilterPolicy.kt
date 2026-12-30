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
    /** Desktop-only CLI/TUI bridges, desktop Agent plugins, native OS/browser automation or desktop-only client scrapers. */
    DESKTOP_OR_AGENT,
}

object PluginFilterPolicy {

    /**
     * Packages whose short name starts with `agent-` are desktop coding-agent integrations
     * EXCEPT known gateway-level notification/router packages.
     */
    private val agentPrefixAllowlist = listOf(
        "agent-notify",
        "agentrouter",
        "agent-router",
    )

    /** Verified desktop-only CLI/TUI/ACP subprocess bridge packages (cannot execute on Android). */
    private val desktopCliPackages = listOf(
        "agy-cli",
        "agy-tui",
        "agy-acp",
        "antigravity-bridge",
        "antigravity-acp",
        "agy-rt-import",
        "agy-switcher",
        "page-agswitch",
        "grok-auth",
        "codebuddy-cli",
        "dreamina-auth",
        "muse-bridge",
        "mistral-vibe-auth",
        "claude-tui",
        "claude-science",
        "codefree-o-auth",
        "traecli-usage",
        "ccx-claudecodex",
        "claude-code-hook",
        "cursor-rules",
        "inferyard",
        "pirten-turn-guard",
        "compact-100",
    )

    /** Verified desktop browser-automation / headless Chromium sidecar packages. */
    private val desktopBrowserPackages = listOf(
        "gemini-mcp-bridge",
        "webai2api",
        "chatgptweb2api",
        "magpie-doubaowork-auth",
    )

    /** Verified desktop OS / GUI / HUD / localization / local-disk / desktop-client-only packages. */
    private val desktopOsOrClientPackages = listOf(
        "page-agent-office",
        "page-agent-console",
        "page-chat",
        "page-feishu-sidebar",
        "page-codex-guard",
        "api-keys-desktop",
        "claude-ag-zh",
        "claude-zh",
        "workbuddy-turing",
        "teleagent",
        "opencode-freecode-auth",
        "freecode-bridge",
        "todesk-ai",
        "wps-lingxi",
        "xiaoyiwork",
        "magpie-tianxi",
        "step-code",
        "codex-dreamskin",
        "codex-dubias",
        "codex-status",
        "magpie-hud",
        "busy-magpie",
        "quota-widget",
        "computer-use",
        "magpie-deja",
        "olemer/magpie",
        "tools-layerfs",
        "magpie-tidy",
        "magpie-purge",
        "t3code-hub",
        "llama-chat",
        "system-prompt-file",
        "minimax-code",
        "@magpie-community/cam",
        "magpie-digital-pet",
    )

    /** Desktop-only runtime/CLI dependencies declared in `npm.needs`. */
    private val desktopNeedsBins = setOf(
        "agy", "claude", "codex", "cursor", "chrome", "chromium", "playwright", "puppeteer",
        "python", "python3", "docker", "podman", "ollama", "lmstudio", "xcode", "tmux",
        "wsl", "powershell", "applescript", "vibe-acp", "dreamina-canvas", "muse", "zcode",
    )

    /**
     * Unconditional desktop-only signals in plugin descriptions/summaries.
     * Deliberately avoids bare `windows` (collides with "quota windows") and bare `edge` (collides with "EdgeOne").
     */
    private val desktopCliDescRegex = Regex(
        pattern = "(" +
            "agy\\s*(?:cli|tui|acp)|vibe-acp|dreamina-canvas|muse\\s+exec|" +
            "claude\\s*code\\s*(?:交互式\\s*tui|原生压缩)|terminal\\s+agent\\s+cli|" +
            "codex\\s+(?:app-server|computer\\s*use)|" +
            "(?:用|通过)本机.{0,18}cli|local\\s+cli\\s+subprocess|cli\\s+subprocess|" +
            "llama\\.cpp|lm\\s*studio|\\bollama\\b|vllm\\s+server|" +
            "单二进制\\s*rust|需要\\s*python\\s*3|python\\s*3\\.\\d+\\+|" +
            "layerfs|git\\s+worktree|applescript|powershell|\\biterm\\b|alacritty|ghostty|\\btmux\\b" +
            ")",
        option = RegexOption.IGNORE_CASE,
    )

    private val desktopBrowserDescRegex = Regex(
        pattern = "(" +
            "playwright|puppeteer|selenium|操作本机\\s*chrome|本地无头\\s*sidecar|" +
            "headless\\s+(?:chrome|chromium|browser|sidecar)|" +
            "chrome\\s*(?:扩展|插件|extension)|browser\\s+extension|浏览器扩展|" +
            "microsoft\\s+edge\\s*(?:扩展|浏览器)|windows\\s*/\\s*macos\\s*独立浏览器" +
            ")",
        option = RegexOption.IGNORE_CASE,
    )

    private val desktopOsGuiDescRegex = Regex(
        pattern = "(" +
            "native\\s+macos|macos\\s+(?:only|app|keychain|menu\\s*bar|tray|dock|操作工具)|" +
            "windows\\s*(?:10|11|x64|only|商店版|独立可执行|wsl2?)|" +
            "仅限\\s*(?:macos|windows|桌面|电脑)|支持\\s*macos\\s*和\\s*windows|已在\\s*windows\\s*11\\s*验证|" +
            "汉化工具|中文汉化|自动汉化|claude\\s+desktop|codex\\s*(?:桌面端|desktop)|" +
            "桌面挂件|桌面电子宠物|桌面\\s*hud|桌面小组件|system\\s+tray|menu\\s+bar|" +
            "飞书桌面|feishu\\s+desktop\\s+sidebar|magpie\\s+desktop.{0,16}(?:侧栏|sidebar)|" +
            "indexes\\s+session\\s+logs\\s+on\\s+disk|session\\s+files\\s+of\\s+claude|跨工具本地会话记忆|" +
            "需安装\\s*step\\s*code|桌面自动化" +
            ")",
        option = RegexOption.IGNORE_CASE,
    )

    /** Negation prefix guard immediately before a regex hit (e.g. "无需 Docker", "不依赖桌面端"). */
    private val negationPrefixRegex = Regex(
        pattern = "(?:无需|不用|不依赖|免安装|免下载|免装|no\\s+|without\\s+)$",
        option = RegexOption.IGNORE_CASE,
    )

    /**
     * Conditional desktop-client credential scraping signals:
     * filtered ONLY when the plugin does NOT also offer a genuine mobile-usable auth path.
     */
    private val desktopClientLoginRegex = Regex(
        pattern = "(" +
            "复用(?:本机|本地)?(?:桌面端?|客户端|cli).{0,8}(?:登录|凭据|会话|token)|" +
            "读取(?:本机|本地)(?:桌面端?|客户端|浏览器|cli).{0,8}(?:登录|凭据|会话|cookie|token)|" +
            "(?:本机|本地)(?:桌面端?|客户端|浏览器).{0,8}(?:登录态|凭据|会话)(?:自动读取|导入)|" +
            "把本机.{0,16}桌面端.{0,10}接入|桌面端\\s*→\\s*magpie|桌面端\\s*agent-runtime|" +
            "using\\s+your\\s+local\\s+(?:cli|desktop|browser)\\s+(?:login|session|token|credential)|" +
            "reuse\\s+the\\s+.{0,24}(?:desktop|cli|browser)\\s+sign-in" +
            ")",
        option = RegexOption.IGNORE_CASE,
    )

    /**
     * Genuine mobile-usable authentication fallback signals.
     * Deliberately excludes negated phrases like "无需 API key" / "不需要 API Key".
     */
    private val mobileAuthFallbackRegex = Regex(
        pattern = "(" +
            "免装客户端|无需(?:下载|安装)?(?:本机|本地)?(?:桌面端?|客户端)|不用(?:下载|安装)?(?:桌面端?|客户端)|" +
            "纯\\s*js|" +
            "(?:浏览器|网页|短信|手机验证码|邮箱密码|oauth|设备码|令牌)\\s*(?:登录|认证)|" +
            "(?:支持|或|/)\\s*(?:浏览器|网页|短信|oauth|cookie\\s*导入|json)|" +
            "(?:支持|或|三路|使用|用|with\\s+(?:your|an?))\\s*api\\s*key" +
            ")",
        option = RegexOption.IGNORE_CASE,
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
        if (normKind == "agent" || isDesktopPackage(normPkg, "")) return false
        return accountManagementTokens.any { normPkg.contains(it) } ||
            normPkg.endsWith("page-usage") ||
            normPkg.contains("page-usage@")
    }

    /**
     * Returns a concise Chinese reason when [item] is desktop-only / incompatible with Android,
     * or `null` when it is mobile-usable.
     */
    fun desktopReason(item: PluginListingItem): String? {
        val kind = item.kind.trim().lowercase()
        val pkg = item.`package`.trim().lowercase()
        val repo = item.github?.repo.orEmpty().trim().lowercase()
        if (kind == "agent" || isDesktopAgentPackage(pkg)) return "桌面 Agent"
        desktopPackageReason(pkg, repo)?.let { return it }

        val needsRaw = item.npm?.needs.orEmpty()
        if (needsRaw.isNotBlank()) {
            val needTokens = needsRaw.lowercase().split(Regex("[,;\\s/]+")).filter { it.isNotBlank() }
            if (needTokens.any { it in desktopNeedsBins }) {
                return "需本机 CLI"
            }
        }

        val desc = buildString {
            append(item.name).append(' ')
            append(item.summary["zh"].orEmpty()).append(' ')
            append(item.summary["en"].orEmpty()).append(' ')
            append(item.npm?.description.orEmpty()).append(' ')
            append(item.github?.description.orEmpty())
        }
        return desktopDescriptionReason(desc)
    }

    /** Returns a concise Chinese reason when an installed [entry] is desktop-only, or `null`. */
    fun desktopReason(entry: PluginEntryItem): String? {
        val pkg = entry.`package`.ifBlank { entry.spec }.trim().lowercase()
        val spec = entry.spec.trim().lowercase()
        if (entry.isAgent || isDesktopAgentPackage(pkg)) return "桌面 Agent"
        desktopPackageReason(pkg, spec)?.let { return it }
        return desktopDescriptionReason(entry.ownName)
    }

    fun classifyListing(item: PluginListingItem): MobilePluginTier {
        if (desktopReason(item) != null) return MobilePluginTier.DESKTOP_OR_AGENT
        val kind = item.kind.trim().lowercase()
        val pkg = item.`package`.trim().lowercase()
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
        if (desktopReason(item) != null) return MobilePluginTier.DESKTOP_OR_AGENT
        val pkg = item.`package`.ifBlank { item.spec }.trim().lowercase()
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

    private fun isDesktopAgentPackage(pkg: String): Boolean {
        val shortName = pkg.substringAfterLast('/')
        if (!shortName.startsWith("agent-")) return false
        return agentPrefixAllowlist.none { shortName.startsWith(it) }
    }

    private fun isDesktopPackage(pkg: String, repo: String): Boolean =
        isDesktopAgentPackage(pkg) || desktopPackageReason(pkg, repo) != null

    private fun desktopPackageReason(pkg: String, repo: String): String? {
        if (desktopCliPackages.any { pkg.contains(it) || repo.contains(it) }) return "需本机 CLI"
        if (desktopBrowserPackages.any { pkg.contains(it) || repo.contains(it) }) return "需本机浏览器"
        if (desktopOsOrClientPackages.any { pkg.contains(it) || repo.contains(it) }) return "仅限桌面端"
        return null
    }

    private fun desktopDescriptionReason(desc: String): String? {
        if (desc.isBlank()) return null
        if (hasUnnegatedMatch(desktopCliDescRegex, desc)) return "需本机 CLI"
        if (hasUnnegatedMatch(desktopBrowserDescRegex, desc)) return "需本机浏览器"
        if (hasUnnegatedMatch(desktopOsGuiDescRegex, desc)) return "仅限桌面端"
        if (desktopClientLoginRegex.containsMatchIn(desc) && !mobileAuthFallbackRegex.containsMatchIn(desc)) {
            return "需桌面客户端"
        }
        return null
    }

    private fun hasUnnegatedMatch(regex: Regex, text: String): Boolean {
        for (m in regex.findAll(text)) {
            val start = (m.range.first - 14).coerceAtLeast(0)
            val prefix = text.substring(start, m.range.first)
            if (!negationPrefixRegex.containsMatchIn(prefix)) return true
        }
        return false
    }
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
