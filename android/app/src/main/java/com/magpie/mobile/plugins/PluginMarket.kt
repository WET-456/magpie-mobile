package com.magpie.mobile.plugins

import com.magpie.mobile.data.BuiltinPluginItem
import com.magpie.mobile.data.PluginCountStat
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginGithubRepo
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginNpmMeta
import com.magpie.mobile.data.PluginSearchHit
import com.magpie.mobile.data.PluginSubItem

/** What a plugin is, as desktop plugins.js's KINDS / kindOf name it. */
enum class PluginKind(val code: String, val labelZh: String) {
    PROVIDER("pv", "订阅"),
    MIDDLEWARE("mw", "中间件"),
    HOOK("mw", "请求钩子"),
    PRIVACY("pm", "隐私"),
    AGENT("ag", "Agent"),
    TOOLS("tl", "工具"),
    PAGE("pg", "页面"),
}

/** Fine-grained category tabs mirroring desktop `plugins.js` `ORDER` (`pv`, `mw`, `pm`, `tl`, `pg`, `ag`). */
enum class PluginCategoryFilter(val code: String, val labelZh: String, val kind: PluginKind?) {
    ALL("all", "全部", null),
    SUBSCRIPTION("pv", "订阅", PluginKind.PROVIDER),
    MIDDLEWARE("mw", "中间件", PluginKind.MIDDLEWARE),
    PRIVACY("pm", "隐私", PluginKind.PRIVACY),
    TOOLS("tl", "工具", PluginKind.TOOLS),
    PAGE("pg", "页面", PluginKind.PAGE),
    AGENT("ag", "Agent", PluginKind.AGENT),
}

/** Source filter mirroring desktop `plugins.js` `SOURCES`. */
enum class PluginSourceFilter(val labelZh: String) {
    ALL("全部来源"),
    COMMUNITY("社区"),
    THIRD_PARTY("第三方"),
    GITHUB("GitHub"),
}

/** Sort order mirroring desktop `plugins.js` `SORTS`. */
enum class PluginSortMode(val labelZh: String) {
    HOT("热门"),
    LIKED("获赞"),
    NAME("名称"),
}

/** Leaderboard shelves mirroring desktop `pluginweek.js` `picks()`. */
data class PluginWeekPicks(
    val day: PluginListingItem? = null,
    val used: List<PluginListingItem> = emptyList(),
    val downloaded: List<PluginListingItem> = emptyList(),
    val liked: List<PluginListingItem> = emptyList(),
    val trending: List<PluginListingItem> = emptyList(),
    val featured: List<PluginListingItem> = emptyList(),
)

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

    /**
     * Appends curated mobile-compatible account-management, quota/warmup page, and reverse-proxy
     * community plugins verified from `magpie-community/plugins/registry.json`, only when the
     * live registry list hasn't returned them yet (never duplicates live entries).
     */
    fun mergeCuratedMobileFallbacks(catalog: List<PluginListingItem>): List<PluginListingItem> {
        val existing = catalog.map { packageName(it.`package`).lowercase() }.toSet()
        val missing = curatedMobileFallbacks().filter {
            packageName(it.`package`).lowercase() !in existing
        }
        return if (missing.isEmpty()) catalog else catalog + missing
    }

    fun curatedMobileFallbacks(): List<PluginListingItem> = listOf(
        // Account management, quota tracking, window warmup, billing & fleet plugins
        curatedItem(
            pkg = "@magpie-community/opencode-sub2api-account-auth",
            name = "Sub2API Account",
            kind = "",
            zh = "接入并管理 Sub2API 多账号池与订阅额度，通过本机网关统一向手机端 Agent 提供服务。",
            en = "Connect and manage Sub2API account pools and subscription quotas via Magpie.",
            providers = listOf("sub2api-account"),
        ),
        curatedItem(
            pkg = "@magpie-community/page-window-warmup",
            name = "Window Warmup",
            kind = "page",
            zh = "订阅额度窗口定时预热与自动保活看板，提前触发计费重置周期，手机端内嵌页面直接操控。",
            en = "Schedule subscription quota window warmups to start billing windows early.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-model-quota",
            name = "Model Quota",
            kind = "page",
            zh = "多账号模型配额聚合看板，一屏对比各订阅账号的剩余额度、重置倒计时与消耗速率。",
            en = "Unified multi-account model quota and reset countdown board.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-usage-tree",
            name = "Account Usage",
            kind = "page",
            zh = "按供应商与多账号分层的用量树视图，清晰追踪每个账号的 Token 与费用占比。",
            en = "Hierarchical per-provider and per-account usage breakdown tree.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-account-map",
            name = "Billing & Account Map",
            kind = "page",
            zh = "账号映射与计费归属管理看板，整理多套订阅/中转站账号的用途与成本分摊。",
            en = "Account mapping and billing attribution view across providers.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-fleet",
            name = "Fleet 多账号池",
            kind = "page",
            zh = "多账号池集中巡检与状态总览，快速发现限流、过期或异常账号。",
            en = "Fleet overview for monitoring health and quota across many accounts.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-usage-board",
            name = "Usage Board",
            kind = "page",
            zh = "可视化 Token 与费用统计看板，按时间维度分析各模型和调用方消耗。",
            en = "Visual token and cost analytics dashboard.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-model-pricing",
            name = "Model Pricing",
            kind = "page",
            zh = "全网主流模型输入/输出/缓存费率对照表，便于配置中转站定价与选型。",
            en = "Reference model input/output/cache pricing table.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-free-tokens",
            name = "Free Tokens",
            kind = "page",
            zh = "免费额度、公益模型与限时活动汇总页，一键查看可用免费模型来源。",
            en = "Curated directory of free token tiers and community models.",
        ),
        curatedItem(
            pkg = "@magpie-community/page-ua-switcher",
            name = "UA Switcher",
            kind = "page",
            zh = "管理网关请求上游时的 User-Agent 标识切换配置。",
            en = "Manage upstream request User-Agent switching profiles.",
        ),
        // Popular mobile-compatible reverse-proxy subscription provider plugins
        curatedItem(
            pkg = "@magpie-community/opencode-trae-auth",
            name = "Trae",
            kind = "",
            zh = "通过网页 OAuth 接入 Trae 订阅账号，转为本机标准模型接口供手机端 Agent 使用。",
            en = "Sign in to Trae via browser OAuth and serve models locally.",
            providers = listOf("trae"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-minimax-auth",
            name = "MiniMax Code",
            kind = "",
            zh = "接入 MiniMax Coding Plan 订阅与 API Key，支持多账号轮换与用量查询。",
            en = "MiniMax Coding Plan subscription and API key provider.",
            providers = listOf("minimax-coding-plan"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-kimi-work-auth",
            name = "Kimi Work",
            kind = "",
            zh = "接入 Kimi 工作版订阅账号，支持网页登录与多账号切换。",
            en = "Kimi Work subscription provider plugin.",
            providers = listOf("kimi-work"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-doubao-work-auth",
            name = "Doubao Work",
            kind = "",
            zh = "接入豆包工作版账号，在本机网关暴露标准对话与推理模型。",
            en = "Doubao Work subscription provider plugin.",
            providers = listOf("doubao-work"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-qwen-token-plan-cookie-auth",
            name = "Qwen Token Plan",
            kind = "",
            zh = "通过 Cookie / 网页登录接入通义千问 Token Plan，支持多账号额度轮换。",
            en = "Qwen Token Plan cookie-based multi-account provider.",
            providers = listOf("qwen-token-plan"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-codearts-auth",
            name = "CodeArts",
            kind = "",
            zh = "接入华为 CodeArts Doer 订阅模型服务。",
            en = "Huawei CodeArts Doer subscription provider.",
            providers = listOf("codearts"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-comate-auth",
            name = "Comate",
            kind = "",
            zh = "接入百度文心快码 Comate 订阅账号。",
            en = "Baidu Comate coding subscription provider.",
            providers = listOf("comate"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-cline-auth",
            name = "Cline",
            kind = "",
            zh = "通过 OAuth 登录 Cline 账号，聚合 Cline 提供的多款编程模型。",
            en = "Sign in to Cline via browser OAuth.",
            providers = listOf("cline"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-stepcode-auth",
            name = "StepCode",
            kind = "",
            zh = "接入阶跃星辰 StepCode 编程订阅模型。",
            en = "StepFun StepCode subscription provider.",
            providers = listOf("stepcode"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-gemini-web-auth",
            name = "Gemini Web",
            kind = "",
            zh = "通过网页登录态接入 Gemini Web 免费与订阅模型。",
            en = "Use Gemini Web via browser session cookies.",
            providers = listOf("gemini-web"),
        ),
        curatedItem(
            pkg = "@magpie-community/opencode-cloudflare-workers-ai-auth",
            name = "Cloudflare Workers AI",
            kind = "",
            zh = "通过 Account ID 与 API Token 接入 Cloudflare Workers AI 免费与托管模型。",
            en = "Connect Cloudflare Workers AI models using API token.",
            providers = listOf("cloudflare-workers-ai"),
        ),
    )

    private fun curatedItem(
        pkg: String,
        name: String,
        kind: String,
        zh: String,
        en: String,
        providers: List<String> = emptyList(),
    ): PluginListingItem = PluginListingItem(
        `package` = pkg,
        name = name,
        kind = kind,
        community = true,
        providers = providers,
        summary = mapOf("zh" to zh, "en" to en),
    )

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

    /** Looks up a listing's community usage/likes count from `/api/plugins/counts`. */
    fun countFor(listing: PluginListingItem, counts: Map<String, PluginCountStat>): PluginCountStat? {
        if (counts.isEmpty()) return null
        val pkg = packageName(listing.`package`)
        return counts[pkg]
            ?: counts[listing.`package`]
            ?: listing.github?.`package`?.takeIf { it.isNotBlank() }?.let { counts[packageName(it)] ?: counts[it] }
    }

    /** Fine-grained category matching mirroring desktop `plugins.js` `SHELVES` / `ORDER`. */
    fun matchesCategory(listing: PluginListingItem, category: PluginCategoryFilter): Boolean {
        if (category == PluginCategoryFilter.ALL) return true
        val k = kindOf(listing)
        return when (category) {
            PluginCategoryFilter.ALL -> true
            PluginCategoryFilter.SUBSCRIPTION -> k == PluginKind.PROVIDER
            PluginCategoryFilter.MIDDLEWARE -> k == PluginKind.MIDDLEWARE || k == PluginKind.HOOK
            PluginCategoryFilter.PRIVACY -> k == PluginKind.PRIVACY
            PluginCategoryFilter.TOOLS -> k == PluginKind.TOOLS
            PluginCategoryFilter.PAGE -> k == PluginKind.PAGE
            PluginCategoryFilter.AGENT -> k == PluginKind.AGENT
        }
    }

    /** Source filtering mirroring desktop `plugins.js` `SOURCES`. */
    fun matchesSource(listing: PluginListingItem, source: PluginSourceFilter): Boolean = when (source) {
        PluginSourceFilter.ALL -> true
        PluginSourceFilter.COMMUNITY -> listing.community && listing.github == null
        PluginSourceFilter.THIRD_PARTY -> !listing.community && listing.github == null
        PluginSourceFilter.GITHUB -> listing.github != null
    }

    /** Sort ordering mirroring desktop `plugins.js` `SORTS` (`hot`, `liked`, `name`). */
    fun sortListings(
        listings: List<PluginListingItem>,
        counts: Map<String, PluginCountStat>,
        mode: PluginSortMode,
    ): List<PluginListingItem> = when (mode) {
        PluginSortMode.HOT -> listings.sortedWith(
            compareByDescending<PluginListingItem> { countFor(it, counts)?.users ?: 0 }
                .thenByDescending { it.npm?.weekly ?: 0L }
                .thenByDescending { countFor(it, counts)?.likes ?: 0 }
                .thenByDescending { it.github?.stars ?: 0 }
                .thenByDescending { it.replaces.isNotBlank() }
                .thenByDescending { it.community }
                .thenByDescending { iconOf(it).isNotBlank() }
                .thenBy { it.name.ifBlank { it.`package` }.lowercase() }
        )
        PluginSortMode.LIKED -> listings.sortedWith(
            compareByDescending<PluginListingItem> { countFor(it, counts)?.likes ?: 0 }
                .thenByDescending { countFor(it, counts)?.users ?: 0 }
                .thenByDescending { it.npm?.weekly ?: 0L }
                .thenByDescending { it.github?.stars ?: 0 }
                .thenBy { it.name.ifBlank { it.`package` }.lowercase() }
        )
        PluginSortMode.NAME -> listings.sortedBy { it.name.ifBlank { it.`package` }.lowercase() }
    }

    /**
     * Computes desktop Magpie's `pluginweek.js` leaderboard shelves:
     * - [PluginWeekPicks.day]: Today's Pick (rotating daily over top-14 uninstalled community plugins).
     * - [PluginWeekPicks.used]: Top 5 Most Used (by Magpie community `users` count).
     * - [PluginWeekPicks.downloaded]: Top 5 Weekly Downloads (npm `weekly`, useful alongside or when counts unavailable).
     * - [PluginWeekPicks.liked]: Top 5 Most Liked (by `likes`, tie-broken by `users`).
     * - [PluginWeekPicks.trending]: Top 5 Trending (`fresh >= 3 && fresh * 5 >= users`, shown when >= 3 items).
     * - [PluginWeekPicks.featured]: Curated fallback when both counts and npm downloads are unavailable.
     */
    fun computeWeekPicks(
        listings: List<PluginListingItem>,
        counts: Map<String, PluginCountStat>,
        installed: List<PluginEntryItem>,
        todayEpochDay: Long = System.currentTimeMillis() / 86_400_000L,
    ): PluginWeekPicks {
        if (listings.isEmpty()) return PluginWeekPicks()

        val installedPkgs = buildSet {
            installed.forEach { e ->
                add(packageName(e.spec).lowercase())
                if (e.`package`.isNotBlank()) add(packageName(e.`package`).lowercase())
                val gh = ghRepo(e.spec)
                if (gh.isNotBlank()) add("gh:$gh")
            }
        }
        fun isInstalled(l: PluginListingItem): Boolean {
            if (packageName(l.`package`).lowercase() in installedPkgs) return true
            val gh = ghRepo(l.`package`)
            if (gh.isNotBlank() && "gh:$gh" in installedPkgs) return true
            val ghPkg = l.github?.`package`?.takeIf { it.isNotBlank() }
            return ghPkg != null && packageName(ghPkg).lowercase() in installedPkgs
        }

        val hasUsers = listings.any { (countFor(it, counts)?.users ?: 0) > 0 }
        val communityPool = listings.filter { it.community && !isInstalled(it) }
            .ifEmpty { listings.filter { it.community } }
            .ifEmpty { listings.filter { !isInstalled(it) } }
            .ifEmpty { listings }
        val sortedPool = communityPool.sortedWith(
            compareByDescending<PluginListingItem> { if (hasUsers) countFor(it, counts)?.users ?: 0 else 0 }
                .thenByDescending { it.npm?.weekly ?: 0L }
                .thenByDescending { countFor(it, counts)?.likes ?: 0 }
                .thenByDescending { it.replaces.isNotBlank() }
                .thenBy { it.`package`.lowercase() }
        ).take(14)

        val dayPick = if (sortedPool.isNotEmpty()) {
            val idx = ((todayEpochDay % sortedPool.size) + sortedPool.size).toInt() % sortedPool.size
            sortedPool[idx]
        } else null

        val used = listings
            .filter { (countFor(it, counts)?.users ?: 0) > 0 }
            .sortedWith(
                compareByDescending<PluginListingItem> { countFor(it, counts)?.users ?: 0 }
                    .thenByDescending { countFor(it, counts)?.likes ?: 0 }
                    .thenByDescending { it.npm?.weekly ?: 0L }
                    .thenBy { it.`package`.lowercase() }
            )
            .take(5)

        val downloaded = listings
            .filter { (it.npm?.weekly ?: 0L) > 0L }
            .sortedWith(
                compareByDescending<PluginListingItem> { it.npm?.weekly ?: 0L }
                    .thenByDescending { countFor(it, counts)?.users ?: 0 }
                    .thenBy { it.`package`.lowercase() }
            )
            .take(5)

        val liked = listings
            .filter { (countFor(it, counts)?.likes ?: 0) > 0 }
            .sortedWith(
                compareByDescending<PluginListingItem> { countFor(it, counts)?.likes ?: 0 }
                    .thenByDescending { countFor(it, counts)?.users ?: 0 }
                    .thenByDescending { it.npm?.weekly ?: 0L }
                    .thenBy { it.`package`.lowercase() }
            )
            .take(5)

        val takenKeys = buildSet {
            dayPick?.let { add(packageName(it.`package`).lowercase()) }
            used.forEach { add(packageName(it.`package`).lowercase()) }
            liked.forEach { add(packageName(it.`package`).lowercase()) }
        }
        val trendingRaw = listings
            .filter { l ->
                val key = packageName(l.`package`).lowercase()
                if (key in takenKeys) return@filter false
                val st = countFor(l, counts) ?: return@filter false
                st.fresh >= 3 && st.fresh * 5 >= st.users
            }
            .sortedWith(
                compareByDescending<PluginListingItem> { l ->
                    val st = countFor(l, counts)!!
                    st.fresh.toDouble() / (st.users - st.fresh + 5).coerceAtLeast(1).toDouble()
                }.thenByDescending { countFor(it, counts)?.fresh ?: 0 }
            )
            .take(5)
        val trending = if (trendingRaw.size >= 3) trendingRaw else emptyList()

        val featured = if (used.isEmpty() && downloaded.isEmpty()) {
            listings
                .sortedWith(
                    compareByDescending<PluginListingItem> { it.community }
                        .thenByDescending { PluginFilterPolicy.isAccountManagementPlugin(it.`package`, it.kind) }
                        .thenByDescending { it.replaces.isNotBlank() }
                        .thenByDescending { it.github?.stars ?: 0 }
                        .thenBy { it.name.ifBlank { it.`package` }.lowercase() }
                )
                .take(5)
        } else emptyList()

        return PluginWeekPicks(
            day = dayPick,
            used = used,
            downloaded = downloaded,
            liked = liked,
            trending = trending,
            featured = featured,
        )
    }
}
