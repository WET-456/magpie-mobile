package com.magpie.mobile.plugins

import com.magpie.mobile.data.BuiltinPluginItem
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginGithubRepo
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginNpmMeta
import com.magpie.mobile.data.PluginSearchHit
import com.magpie.mobile.data.PluginSubItem

/** What a plugin is, as desktop plugins.js's KINDS / kindOf name it. */
enum class PluginKind(val code: String, val labelZh: String) {
    PROVIDER("pv", "供应商"),
    MIDDLEWARE("mw", "中间件"),
    HOOK("mw", "请求钩子"),
    PRIVACY("pm", "隐私"),
    AGENT("ag", "Agent"),
    TOOLS("tl", "工具"),
    PAGE("pg", "页面"),
}

/**
 * Pure helpers mirroring desktop Magpie's Plugins page (internal/gui/assets/plugins.js):
 * which packages to ask npm about, merging npm's answers into listings and installed entries,
 * the kind chip, the weekly download count and the version comparison.
 */
object PluginMarket {
    private val gitPattern = Regex(
        "^(?:(?:github|gitlab|bitbucket):|git\\+[a-z]+://|git://)\\S+$"
    )
    private val gitWebPattern = Regex(
        "^https?://(?:www\\.)?(?:github\\.com|gitlab\\.com|bitbucket\\.org)/\\S+$"
    )
    private val ownerRepoPattern = Regex("^[A-Za-z0-9][A-Za-z0-9_.-]*/[A-Za-z0-9_.-]+(?:#\\S+)?$")
    private val ghUrlRepoPattern = Regex(
        "^(?:github:|(?:git\\+)?(?:https?|ssh|git)://(?:[^@/\\s]+@)?(?:www\\.|ssh\\.)?github\\.com(?::\\d+(?=/))?[/:])([^/#\\s]+/[^/#\\s]+?)(?:\\.git)?(?:[/#].*)?$",
        RegexOption.IGNORE_CASE,
    )
    private val bareRepoPattern = Regex("^([^:/#]+/[^:/#]+)(?:#.*)?$")

    /** plugins.js `isPath`: a plugin added from a folder. */
    fun isPath(spec: String): Boolean =
        spec.startsWith("file://") || spec.startsWith(".") || spec.startsWith("/") ||
            spec.startsWith("\\") || Regex("^[A-Za-z]:[\\\\/]").containsMatchIn(spec)

    /** plugins.js `isGit`. */
    fun isGit(spec: String): Boolean =
        !isPath(spec) && (gitPattern.matches(spec) || gitWebPattern.matches(spec) || ownerRepoPattern.matches(spec))

    /** plugins.js `onNPM`: installed from npm, so npm can say its newest version. */
    fun onNpm(spec: String): Boolean = spec.isNotBlank() && !isPath(spec) && !isGit(spec)

    /** plugins.js `name(spec)`: the package name without a trailing `@version` or `npm:` prefix. */
    fun packageName(spec: String): String {
        val trimmed = spec.trim().removePrefix("npm:").trim()
        if (isPath(trimmed)) return trimmed
        val i = trimmed.lastIndexOf('@')
        return if (i > 0 && trimmed.indexOf('/', i) < 0) trimmed.substring(0, i) else trimmed
    }

    /** plugins.js `ghRepo(spec)`: normalized `owner/repo` in lower case when [spec] names a GitHub repository. */
    fun ghRepo(spec: String): String {
        val s = spec.trim()
        ghUrlRepoPattern.matchEntire(s)?.groupValues?.getOrNull(1)?.let { return it.lowercase() }
        if (isGit(s)) {
            bareRepoPattern.matchEntire(s)?.groupValues?.getOrNull(1)?.let { return it.lowercase() }
        }
        return ""
    }

    /** Whether two plugin specs refer to the same npm package or GitHub repository. */
    fun samePluginSpec(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val pkgA = packageName(a)
        val pkgB = packageName(b)
        if (pkgA.equals(pkgB, ignoreCase = true)) return true
        val ghA = ghRepo(a)
        val ghB = ghRepo(b)
        return ghA.isNotEmpty() && ghA == ghB
    }

    /**
     * Exact desktop `subsOf(pkg)` resolution from `/api/providers`'s `plugins` list:
     * 1. Match by owning plugin `spec` (`PluginSubItem.owningSpec` vs `entry.spec` / `entry.package`),
     *    because `entry.providers` in `/api/plugins` holds human display names (`"OpenCode Zen Free"`),
     *    NOT OpenCode provider IDs (`"opencode-zen-free"`).
     * 2. Fallback: match `listing.providers` (which in `registry.json` holds OpenCode `pid`s).
     * 3. Fallback: match `entry.providers` against `sub.name` or `sub.pid` (case-insensitive).
     */
    fun subsOf(
        entry: PluginEntryItem,
        listing: PluginListingItem?,
        subs: List<PluginSubItem>,
    ): List<PluginSubItem> {
        if (subs.isEmpty()) return emptyList()
        val bySpec = subs.filter { sub ->
            val subSpec = sub.owningSpec
            subSpec.isNotBlank() && (
                samePluginSpec(subSpec, entry.spec) ||
                    (entry.`package`.isNotBlank() && samePluginSpec(subSpec, entry.`package`)) ||
                    (listing != null && samePluginSpec(subSpec, listing.`package`))
                )
        }
        if (bySpec.isNotEmpty()) return bySpec

        if (listing != null && listing.providers.isNotEmpty()) {
            val byListingPid = subs.filter { sub ->
                listing.providers.any { pid -> pid.equals(sub.pid, ignoreCase = true) || pid.equals(sub.id, ignoreCase = true) }
            }
            if (byListingPid.isNotEmpty()) return byListingPid
        }

        if (entry.providers.isNotEmpty()) {
            val byNameOrPid = subs.filter { sub ->
                entry.providers.any { p ->
                    p.equals(sub.name, ignoreCase = true) ||
                        p.equals(sub.pid, ignoreCase = true) ||
                        p.equals(sub.id, ignoreCase = true)
                }
            }
            if (byNameOrPid.isNotEmpty()) return byNameOrPid
        }
        return emptyList()
    }

    /** Desktop `shownName(e)`: market listing name -> ownName -> humanized package name. */
    fun shownName(entry: PluginEntryItem, listing: PluginListingItem? = null): String =
        listing?.name?.takeIf { it.isNotBlank() } ?: entry.displayName

    /** The names plugins.js's askNPM sends: every listing's package and every npm-installed one. */
    fun npmNames(listings: List<PluginListingItem>, installed: List<PluginEntryItem>): List<String> =
        (listings.map { it.`package` } + installed.filter { onNpm(it.spec) }.map { packageName(it.spec) })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(100)

    /** plugins.js `merge()`, listings half: npm's answer goes on the listing. */
    fun mergeListings(listings: List<PluginListingItem>, npm: Map<String, PluginNpmMeta>): List<PluginListingItem> =
        if (npm.isEmpty()) listings
        else listings.map { l -> npm[l.`package`]?.let { l.copy(npm = it) } ?: l }

    /** plugins.js `merge()`, entries half: an npm plugin's latest is npm's version. */
    fun mergeEntries(entries: List<PluginEntryItem>, npm: Map<String, PluginNpmMeta>): List<PluginEntryItem> =
        if (npm.isEmpty()) entries
        else entries.map { e ->
            val v = if (onNpm(e.spec)) npm[packageName(e.spec)]?.version.orEmpty() else ""
            if (v.isNotBlank()) e.copy(latest = v) else e
        }

    /** plugins.js `kindOf(l)`. */
    fun kindOf(listing: PluginListingItem): PluginKind = when (listing.kind.trim().lowercase()) {
        "middleware" -> PluginKind.MIDDLEWARE
        "hooks" -> PluginKind.HOOK
        "agent" -> PluginKind.AGENT
        "tools" -> PluginKind.TOOLS
        "page", "panel" -> PluginKind.PAGE
        "privacy" -> PluginKind.PRIVACY
        else -> PluginKind.PROVIDER
    }

    /** The kinds an installed plugin's row shows (plugininstalled.js chips), most telling first. */
    fun kindsOf(entry: PluginEntryItem): List<PluginKind> = buildList {
        if (entry.providers.isNotEmpty()) add(PluginKind.PROVIDER)
        if (entry.isMiddleware || entry.middlewareOnly || entry.middleware != null) add(PluginKind.MIDDLEWARE)
        if (entry.isGateway || entry.gateway != null) add(PluginKind.HOOK)
        if (entry.isPrivacy) add(PluginKind.PRIVACY)
        if (entry.tools.isNotEmpty()) add(PluginKind.TOOLS)
        if (entry.isAgent) add(PluginKind.AGENT)
        if (entry.isPage) add(PluginKind.PAGE)
        if (isEmpty()) add(PluginKind.PROVIDER)
    }

    /** Converts a GitHub `magpie-plugin` repository (`Tagged`) into a unified market listing (`plugins.js ghListing`). */
    fun githubToListing(r: PluginGithubRepo): PluginListingItem {
        val kind = if (r.kind.isBlank() && r.toolKind) "tools" else r.kind
        val summary = buildMap {
            if (r.description.isNotBlank()) put("en", r.description)
            putAll(r.summary)
        }
        val repoShort = r.repo.substringAfter('/', r.repo)
        return PluginListingItem(
            `package` = r.spec.ifBlank { if (r.repo.isNotBlank()) "github:${r.repo}" else r.`package` },
            name = r.name.ifBlank { repoShort.ifBlank { r.`package` } },
            icon = r.icon,
            kind = kind,
            summary = summary,
            github = r,
            own = r.name.isNotBlank() || r.summary.isNotEmpty(),
            npm = PluginNpmMeta(
                version = r.version,
                description = r.description,
                publisher = r.owner,
                license = r.license.takeIf { it.isNotBlank() && it != "NOASSERTION" } ?: r.pkgLicense,
                homepage = r.homepage,
                repository = r.url,
                weekly = 0,
            ),
        )
    }

    /** Converts an npm search hit (`/api/plugins/search`) into a unified market listing. */
    fun hitToListing(hit: PluginSearchHit): PluginListingItem =
        PluginListingItem(
            `package` = hit.`package`,
            name = hit.`package`,
            icon = hit.icon,
            kind = hit.kind,
            kindUnknown = hit.kindUnknown,
            npm = PluginNpmMeta(
                version = hit.version,
                description = hit.description,
                publisher = hit.publisher,
                license = hit.license,
                homepage = hit.homepage,
                repository = hit.repository,
                weekly = hit.weekly,
                icon = hit.icon,
                needs = hit.needs,
            ),
        )

    /** Desktop `everything()`: merges suggested listings with GitHub `magpie-plugin` repos without duplicates. */
    fun mergeCatalog(
        listings: List<PluginListingItem>,
        githubRepos: List<PluginGithubRepo>,
    ): List<PluginListingItem> {
        if (githubRepos.isEmpty()) return listings
        val listedPkgs = listings.map { packageName(it.`package`).lowercase() }.toSet()
        val extra = githubRepos
            .filter { r ->
                val specPkg = packageName(r.spec).lowercase()
                val innerPkg = r.`package`.trim().lowercase()
                specPkg !in listedPkgs && (innerPkg.isEmpty() || innerPkg !in listedPkgs)
            }
            .map(::githubToListing)
        return listings + extra
    }

    /** Localized Chinese title & mobile description for Magpie's 15 built-in Go plugins (`GET /api/plugins/builtin`). */
    fun builtinMetaZh(item: BuiltinPluginItem): Pair<String, String> = when (item.id) {
        "budget" -> "调用密钥预算限额" to "限制每个调用密钥（Agent 专属密钥）可用的 Token 或预估费用上限。"
        "gateway" -> "网关与调用方管理" to "管理本机网关状态、调用方密钥、接入方式与近期请求。"
        "groups" -> "多账号容灾路由组" to "把多个模型或订阅账号合并为一个模型入口，故障时自动无缝改道。"
        "library" -> "MCP 与技能资源库" to "统一托管提示词、MCP 服务与技能，经 /mcp/magpie/hub 提供给手机端 Agent。"
        "middleware" -> "JS 网关中间件引擎" to "在网关内运行参数覆盖、模型映射、系统提示词、敏感词与自定义路由策略插件。"
        "otel" -> "OpenTelemetry 可观测性" to "将每次请求的调用链与指标实时推送至 Langfuse 等 OpenTelemetry Collector。"
        "redact" -> "隐私与密钥自动脱敏" to "自动将 API Key、邮箱、手机号等替换为占位符发往上游，并在返回时无感还原。"
        "rotation" -> "多账号轮换与高级策略" to "提供按顺序、用尽切换、轮询、最少使用、临期优先、免费优先、速度优先与最低价策略。"
        "routing" -> "实时路由决策追踪" to "记录网关每次请求的候选账号权重、实际尝试耗时与容灾切换轨迹。"
        "search" -> "模型联网搜索代查" to "让不支持联网的模型借用具备搜索能力的供应商或外部搜索 API 自动检索网页。"
        "sessions" -> "Agent 会话历史聚合" to "统计并检索经网关调用的各手机端 Agent 对话记录与上下文消耗。"
        "skydive" -> "Skydive 桌面屏幕操控" to "仅面向桌面 macOS 的屏幕视觉操控扩展（手机端默认无需开启）。"
        "tools" -> "插件 MCP 工具服务桥" to "将已安装工具插件提供的工具统一封装为 /mcp/magpie/tools 供所有 Agent 调用。"
        "usage" -> "用量与订阅额度账本" to "追踪订阅剩余额度配速、Token 与费用趋势及逐笔请求明细。"
        "warmups" -> "额度窗口预热与每日签到" to "定时激活订阅计费周期窗口，并自动领取厂商（如 ZCode 等）每日签到积分。"
        else -> item.name.ifBlank { item.id } to item.sub
    }

    /** A listing's picture: its own, else the one npm's package.json gives (plugins.js card()). */
    fun iconOf(listing: PluginListingItem): String = listing.icon.ifBlank { listing.npm?.icon.orEmpty() }

    /** plugins.js `count(n)`: 999 → "999", 1234 → "1.2k", 12345 → "12k", 1.2M, 12M. */
    fun formatCount(n: Long): String = when {
        n >= 1_000_000 -> trimmed(n / 1e6, n >= 10_000_000) + "M"
        n >= 1_000 -> trimmed(n / 1e3, n >= 10_000) + "k"
        n > 0 -> n.toString()
        else -> "0"
    }

    private fun trimmed(v: Double, whole: Boolean): String =
        if (whole) Math.round(v).toString() else String.format(java.util.Locale.ROOT, "%.1f", v)

    /** plugins.js `newer(a, b)`: whether semver [a] is newer than [b] (pre-releases sort below). */
    fun isNewer(a: String, b: String): Boolean {
        val x = parseSemver(a) ?: return false
        val y = parseSemver(b) ?: return false
        for (i in 0 until 3) if (x.first[i] != y.first[i]) return x.first[i] > y.first[i]
        val xp = x.second
        val yp = y.second
        if (xp == yp) return false
        if (xp.isEmpty() || yp.isEmpty()) return xp.isEmpty()
        val s = xp.split('.')
        val u = yp.split('.')
        for (i in 0 until minOf(s.size, u.size)) {
            val d = s[i].all { it.isDigit() } && s[i].isNotEmpty()
            val e = u[i].all { it.isDigit() } && u[i].isNotEmpty()
            if (d && e) {
                val si = s[i].toBigInteger()
                val ui = u[i].toBigInteger()
                if (si != ui) return si > ui
            } else if (d != e) {
                return e
            } else if (s[i] != u[i]) {
                return s[i] > u[i]
            }
        }
        return s.size > u.size
    }

    private val semver = Regex("^v?(\\d+)\\.(\\d+)\\.(\\d+)(?:-([0-9A-Za-z.-]+))?(?:\\+.*)?$")

    private fun parseSemver(v: String): Pair<List<Long>, String>? {
        val m = semver.matchEntire(v.trim()) ?: return null
        val n = (1..3).map { m.groupValues[it].toLongOrNull() ?: return null }
        return n to m.groupValues[4]
    }

    /** Whether an installed entry has an update out (its latest newer than its version). */
    fun hasUpdate(entry: PluginEntryItem): Boolean =
        entry.version.isNotBlank() && entry.latest.isNotBlank() && isNewer(entry.latest, entry.version)

    /** The card's byline (plugins.js byline): community plugins say so, others their publisher. */
    fun bylineOf(listing: PluginListingItem): String {
        val pkg = listing.`package`
        return if (listing.community) "magpie 社区 · $pkg"
        else listOf(listing.npm?.publisher.orEmpty(), pkg).filter { it.isNotBlank() }.joinToString(" · ")
    }
}
