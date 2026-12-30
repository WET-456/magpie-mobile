package com.magpie.mobile.ui.hub

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.LibraryBooks
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.TrackChanges
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Upgrade
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.BuiltinPluginItem
import com.magpie.mobile.data.PluginCountStat
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginGithubRepo
import com.magpie.mobile.data.PluginHeldInfo
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginNpmMeta
import com.magpie.mobile.data.PluginPageItem
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.plugins.MobilePluginTier
import com.magpie.mobile.plugins.PluginCategoryFilter
import com.magpie.mobile.plugins.PluginFilterPolicy
import com.magpie.mobile.plugins.PluginKind
import com.magpie.mobile.plugins.PluginMarket
import com.magpie.mobile.plugins.PluginSortMode
import com.magpie.mobile.plugins.PluginSourceFilter
import com.magpie.mobile.ui.auth.SignInTarget
import com.magpie.mobile.ui.auth.UnifiedSignInSheet
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.ExpressiveLoadingIndicator
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieLogoTile
import com.magpie.mobile.ui.components.PillSearchField
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.components.pluginKindGlyph
import com.magpie.mobile.ui.theme.MagpieColors
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

private enum class PluginTab(val label: String) {
    DISCOVER("发现"),
    RANKING("排行榜"),
    INSTALLED("已安装"),
    BUILTIN("内置"),
}

private data class PluginDetail(
    val listing: PluginListingItem?,
    val entry: PluginEntryItem?,
)

private enum class PluginAction { INSTALL, UPDATE, SIGN_IN, OPEN_PAGE, INSTALLED, NEEDS_FULL }

/**
 * Magpie-faithful mobile Plugin Center porting desktop Magpie's full plugin ecosystem:
 * - Community Registry (`/api/plugins/listings`) + GitHub `magpie-plugin` repos (`/api/plugins/github`)
 *   + live npm search (`/api/plugins/search`) + manual package/repo install (`+`) + 15 Built-in Go plugins (`/api/plugins/builtin`).
 * - Top-right corner toggle button to show/hide desktop-only & Agent plugins at any time.
 * - Real `subsOf(entry)` resolution against `/api/providers` (with background `awaitNamed` warm-up)
 *   so newly installed plugins (like OpenCode Zen Free, Qoder, WorkBuddy, Kiro) sign in cleanly.
 * - Native Options JSON editor (`/api/plugins/options`), Provider Option switches (`/api/settings/plugin-option`),
 *   MCP Tools bridge (`/mcp/magpie/tools` + `/api/library/servers/plugin-on`), and live README viewer.
 */
@Composable
fun PluginsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: (() -> Unit)? = null,
    onOpenProvider: ((String) -> Unit)? = null,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cache = app.uiCache
    val showDesktopOptIn by app.prefs.showDesktopAgentPlugins.collectAsState()

    var tab by remember { mutableStateOf(PluginTab.DISCOVER) }
    var selectedCategory by remember { mutableStateOf(PluginCategoryFilter.ALL) }
    var selectedSource by remember { mutableStateOf(PluginSourceFilter.ALL) }
    var sortMode by remember { mutableStateOf(PluginSortMode.HOT) }
    var onlyUninstalled by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var installedRaw by remember { mutableStateOf(cache.installedPlugins) }
    var listingsRaw by remember { mutableStateOf(cache.pluginListings) }
    var githubRepos by remember { mutableStateOf(cache.githubRepos) }
    var builtinsRaw by remember { mutableStateOf(cache.builtinPlugins) }
    var pluginPages by remember { mutableStateOf(cache.pluginPages) }
    var npm by remember { mutableStateOf(cache.pluginNpm) }
    var counts by remember { mutableStateOf(cache.pluginCounts) }
    var likedPlugins by remember { mutableStateOf(cache.likedPlugins) }
    var likeBusyPkg by remember { mutableStateOf<String?>(null) }
    var npmSearchHits by remember { mutableStateOf<List<PluginListingItem>>(emptyList()) }
    var npmSearching by remember { mutableStateOf(false) }
    var pluginSubs by remember { mutableStateOf(cache.pluginSubs) }
    var bunReady by remember { mutableStateOf(if (cache.pluginsLoaded) cache.bunReady else BuildConfig.HAS_BUN && status.hasBun) }
    var bunVersion by remember { mutableStateOf(if (cache.pluginsLoaded && cache.bunVersion.isNotBlank()) cache.bunVersion else status.bunVersion) }
    var chinaMirror by remember { mutableStateOf(cache.chinaMirror) }
    var mirrorBusy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var hasLoaded by remember { mutableStateOf(cache.pluginsLoaded) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var signInTarget by remember { mutableStateOf<SignInTarget?>(null) }
    var detail by remember { mutableStateOf<PluginDetail?>(null) }
    var optionsTarget by remember { mutableStateOf<PluginEntryItem?>(null) }
    var removeTarget by remember { mutableStateOf<PluginEntryItem?>(null) }
    var heldWarning by remember { mutableStateOf<PluginHeldInfo?>(null) }
    var showManualInstall by remember { mutableStateOf(false) }
    var openingPage by remember { mutableStateOf<PluginPageItem?>(null) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L) {
            if (cache.pluginsLoaded) {
                installedRaw = cache.installedPlugins
                bunReady = cache.bunReady
                bunVersion = cache.bunVersion
                chinaMirror = cache.chinaMirror
                hasLoaded = true
            }
            if (cache.pluginListings.isNotEmpty()) listingsRaw = cache.pluginListings
            if (cache.githubRepos.isNotEmpty()) githubRepos = cache.githubRepos
            if (cache.builtinPlugins.isNotEmpty()) builtinsRaw = cache.builtinPlugins
            if (cache.pluginPages.isNotEmpty()) pluginPages = cache.pluginPages
            if (cache.pluginSubs.isNotEmpty()) pluginSubs = cache.pluginSubs
            if (cache.pluginCounts.isNotEmpty()) counts = cache.pluginCounts
            if (cache.likedPlugins.isNotEmpty()) likedPlugins = cache.likedPlugins
        }
    }

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        val silent = refreshTick == 0 && hasLoaded && app.preloader.isFresh()
        if (!silent) loading = true
        errorMsg = null
        var listingsStale = false
        try {
            coroutineScope {
                val plDef = async { safeSuspendCatching { app.api.getPlugins() } }
                val lsDef = async { safeSuspendCatching { app.api.getPluginListings() } }
                val prDef = async { safeSuspendCatching { app.api.getProviders() } }
                val biDef = async { safeSuspendCatching { app.api.getBuiltinPlugins() } }
                val pgDef = async { safeSuspendCatching { app.api.getPluginPages() } }
                plDef.await()
                    .onSuccess { resp ->
                        installedRaw = resp.plugins
                        bunReady = resp.bun
                        bunVersion = resp.bunVersion
                        chinaMirror = resp.mirror
                        cache.installedPlugins = resp.plugins
                        cache.bunReady = resp.bun
                        cache.bunVersion = resp.bunVersion
                        cache.chinaMirror = resp.mirror
                        if (resp.error.isNotBlank()) errorMsg = resp.error
                    }
                    .onFailure { errorMsg = it.message ?: "读取插件失败" }
                lsDef.await().onSuccess {
                    listingsRaw = it.listings
                    cache.pluginListings = it.listings
                    listingsStale = it.stale
                }
                prDef.await().onSuccess {
                    pluginSubs = it.plugins
                    app.catalogSync.applyProvidersSnapshot(it)
                }
                biDef.await().onSuccess {
                    builtinsRaw = it
                    cache.builtinPlugins = it
                }
                pgDef.await().onSuccess {
                    pluginPages = it
                    cache.pluginPages = it
                }
            }
            hasLoaded = true
            cache.pluginsLoaded = true
        } finally {
            loading = false
        }

        // Non-blocking background enrichments: stale market, leaderboard counts, npm stats/icons, and GitHub magpie-plugin repos
        safeSuspendCatching { app.api.getPluginCounts() }
            .onSuccess { res ->
                if (res.plugins.isNotEmpty()) {
                    counts = res.plugins
                    cache.pluginCounts = res.plugins
                }
                if (res.liked.isNotEmpty() || likedPlugins.isEmpty()) {
                    val likedSet = res.liked.toSet()
                    likedPlugins = likedSet
                    cache.likedPlugins = likedSet
                }
            }
        if (listingsStale) {
            safeSuspendCatching { app.api.getPluginListings(wait = true) }
                .onSuccess {
                    listingsRaw = it.listings
                    cache.pluginListings = it.listings
                }
        }
        val ghFirst = safeSuspendCatching { app.api.getPluginGithub() }.getOrNull()
        if (ghFirst != null && ghFirst.repos.isNotEmpty()) {
            githubRepos = ghFirst.repos
            cache.githubRepos = ghFirst.repos
        }
        if (ghFirst?.stale == true) {
            safeSuspendCatching { app.api.getPluginGithub(wait = true) }
                .onSuccess {
                    if (it.repos.isNotEmpty()) {
                        githubRepos = it.repos
                        cache.githubRepos = it.repos
                    }
                }
        }

        val names = PluginMarket.npmNames(listingsRaw, installedRaw)
        if (names.isNotEmpty()) {
            val first = safeSuspendCatching { app.api.getPluginNpm(names) }.getOrNull()
            if (first != null) {
                npm = npm + first.npm
                cache.pluginNpm = npm
            }
            if (first?.stale == true) {
                safeSuspendCatching { app.api.getPluginNpm(names, wait = true) }
                    .onSuccess {
                        npm = npm + it.npm
                        cache.pluginNpm = npm
                    }
            }
        }
        if (listingsRaw.any { it.icon.isBlank() }) {
            delay(1500)
            safeSuspendCatching { app.api.getPluginListings() }
                .onSuccess { refreshed ->
                    if (refreshed.listings.isNotEmpty()) {
                        listingsRaw = refreshed.listings
                        cache.pluginListings = refreshed.listings
                    }
                }
        }
    }

    // Desktop `awaitNamed`: when a newly installed plugin is still warming up in Bun (!e.named or
    // provider plugin's subs haven't arrived in /api/providers yet), poll quietly until ready.
    val needsNamedPoll = remember(installedRaw, pluginSubs) {
        installedRaw.any { e ->
            !e.off && e.error.isBlank() && (
                !e.named ||
                    (e.providers.isNotEmpty() && PluginMarket.subsOf(e, null, pluginSubs).isEmpty())
                )
        }
    }
    LaunchedEffect(gatewayReady, needsNamedPoll, installedRaw.size) {
        if (!gatewayReady || !needsNamedPoll) return@LaunchedEffect
        for (i in 0 until 12) {
            delay(1200)
            val pl = safeSuspendCatching { app.api.getPlugins() }.getOrNull()
            val pr = safeSuspendCatching { app.api.getProviders() }.getOrNull()
            val pg = safeSuspendCatching { app.api.getPluginPages() }.getOrNull()
            if (pl != null) {
                installedRaw = pl.plugins
                cache.installedPlugins = pl.plugins
            }
            if (pr != null) {
                pluginSubs = pr.plugins
                cache.pluginSubs = pr.plugins
            }
            if (pg != null) {
                pluginPages = pg
                cache.pluginPages = pg
            }
            val settled = pl?.plugins?.none { e ->
                !e.off && e.error.isBlank() && (
                    !e.named || (e.providers.isNotEmpty() && PluginMarket.subsOf(e, null, pr?.plugins.orEmpty()).isEmpty())
                    )
            } == true
            if (settled) break
        }
    }

    // Desktop live npm search (`/api/plugins/search?q=…`) when typing 2+ chars
    LaunchedEffect(gatewayReady, query, tab) {
        val q = query.trim()
        if (!gatewayReady || q.length < 2 || tab != PluginTab.DISCOVER) {
            npmSearchHits = emptyList()
            npmSearching = false
            return@LaunchedEffect
        }
        npmSearching = true
        try {
            delay(350)
            safeSuspendCatching { app.api.searchPluginsNpm(q) }
                .onSuccess { resp -> npmSearchHits = resp.hits.map(PluginMarket::hitToListing) }
                .onFailure { npmSearchHits = emptyList() }
        } finally {
            npmSearching = false
        }
    }

    val mergedListings = remember(listingsRaw, npm) { PluginMarket.mergeListings(listingsRaw, npm) }
    val allCatalog = remember(mergedListings, githubRepos) {
        PluginMarket.mergeCuratedMobileFallbacks(PluginMarket.mergeCatalog(mergedListings, githubRepos))
    }
    val installed = remember(installedRaw, npm) { PluginMarket.mergeEntries(installedRaw, npm) }

    val visibleCatalog = remember(allCatalog, showDesktopOptIn) {
        PluginFilterPolicy.visibleListings(allCatalog, showDesktopOptIn)
    }
    val hiddenCatalogCount = remember(allCatalog) { PluginFilterPolicy.hiddenDesktopCount(allCatalog) }
    val hiddenBuiltinCount = remember(builtinsRaw) { builtinsRaw.count { PluginFilterPolicy.isDesktopBuiltin(it.id) } }
    val totalHiddenCount = hiddenCatalogCount + hiddenBuiltinCount

    val visibleBuiltins = remember(builtinsRaw, showDesktopOptIn) {
        if (showDesktopOptIn) builtinsRaw
        else builtinsRaw.filterNot { PluginFilterPolicy.isDesktopBuiltin(it.id) }
    }

    fun matches(item: PluginListingItem): Boolean =
        query.isBlank() || listOf(
            item.name, item.`package`, item.summaryFor("zh"), item.providers.joinToString(" "),
            item.npm?.publisher.orEmpty(), item.github?.owner.orEmpty(), item.github?.repo.orEmpty(),
        ).any { it.contains(query.trim(), ignoreCase = true) }

    fun entryFor(listing: PluginListingItem): PluginEntryItem? =
        installed.firstOrNull { e ->
            PluginMarket.samePluginSpec(e.spec, listing.`package`) ||
                (e.`package`.isNotBlank() && PluginMarket.samePluginSpec(e.`package`, listing.`package`)) ||
                (listing.github?.`package`?.isNotBlank() == true && PluginMarket.samePluginSpec(e.spec, listing.github.`package`))
        }

    val categoryCounts = remember(visibleCatalog, query, selectedSource, onlyUninstalled, installed) {
        val base = visibleCatalog
            .filter(::matches)
            .filter { PluginMarket.matchesSource(it, selectedSource) }
            .filter { !onlyUninstalled || entryFor(it) == null }
        PluginCategoryFilter.entries.associateWith { cat ->
            base.count { PluginMarket.matchesCategory(it, cat) }
        }
    }

    val discoverListings = remember(
        visibleCatalog, query, selectedCategory, selectedSource, sortMode, onlyUninstalled, counts, installed,
    ) {
        val filtered = visibleCatalog
            .filter(::matches)
            .filter { PluginMarket.matchesCategory(it, selectedCategory) }
            .filter { PluginMarket.matchesSource(it, selectedSource) }
            .filter { !onlyUninstalled || entryFor(it) == null }
        PluginMarket.sortListings(filtered, counts, sortMode)
    }

    val weekPicks = remember(visibleCatalog, counts, installed) {
        PluginMarket.computeWeekPicks(
            listings = visibleCatalog,
            counts = counts,
            installed = installed,
        )
    }

    val filteredNpmHits = remember(npmSearchHits, allCatalog, showDesktopOptIn, selectedCategory, selectedSource) {
        if (npmSearchHits.isEmpty() || selectedSource == PluginSourceFilter.GITHUB) emptyList()
        else {
            val knownPkgs = allCatalog.map { PluginMarket.packageName(it.`package`).lowercase() }.toSet()
            PluginFilterPolicy.visibleListings(npmSearchHits, showDesktopOptIn)
                .filter { PluginMarket.packageName(it.`package`).lowercase() !in knownPkgs }
                .filter { PluginMarket.matchesCategory(it, selectedCategory) }
                .filter { selectedSource == PluginSourceFilter.ALL || PluginMarket.matchesSource(it, selectedSource) }
        }
    }

    fun isLiked(pkg: String): Boolean {
        val norm = PluginMarket.packageName(pkg)
        return norm in likedPlugins || pkg in likedPlugins
    }

    fun toggleLike(pkg: String) {
        val norm = PluginMarket.packageName(pkg)
        if (norm.isBlank() || likeBusyPkg != null) return
        val nextOn = !isLiked(norm)
        likeBusyPkg = norm
        scope.launch {
            safeSuspendCatching { app.api.likePlugin(norm, nextOn) }
                .onSuccess { res ->
                    val nextLiked = res.liked.toSet()
                    likedPlugins = nextLiked
                    cache.likedPlugins = nextLiked
                    val prev = counts[norm] ?: PluginCountStat()
                    val updated = counts.toMutableMap().apply {
                        put(norm, prev.copy(likes = res.likes))
                    }
                    counts = updated
                    cache.pluginCounts = updated
                    Toast.makeText(context, if (nextOn) "已点赞 ♥" else "已取消点赞", Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    Toast.makeText(context, it.message ?: "点赞失败（需先安装该插件）", Toast.LENGTH_SHORT).show()
                }
            likeBusyPkg = null
        }
    }

    fun listingFor(entry: PluginEntryItem): PluginListingItem? =
        allCatalog.firstOrNull { l ->
            PluginMarket.samePluginSpec(l.`package`, entry.spec) ||
                (entry.`package`.isNotBlank() && PluginMarket.samePluginSpec(l.`package`, entry.`package`)) ||
                (l.github?.`package`?.isNotBlank() == true && PluginMarket.samePluginSpec(l.github.`package`, entry.spec))
        }

    fun pageFor(entry: PluginEntryItem): PluginPageItem? =
        pluginPages.firstOrNull { pg ->
            PluginMarket.samePluginSpec(pg.spec, entry.spec) ||
                (entry.`package`.isNotBlank() && PluginMarket.samePluginSpec(pg.spec, entry.`package`)) ||
                (pg.name.isNotBlank() && PluginMarket.samePluginSpec(pg.name, entry.spec))
        }

    fun subsFor(entry: PluginEntryItem, listing: PluginListingItem? = listingFor(entry)): List<PluginSubItem> =
        PluginMarket.subsOf(entry, listing, pluginSubs)

    fun canSignIn(entry: PluginEntryItem, listing: PluginListingItem?, subs: List<PluginSubItem>): Boolean {
        if (entry.off) return false
        if (subs.isNotEmpty()) return true
        if (entry.providers.isNotEmpty() || listing?.providers?.isNotEmpty() == true) return true
        val tier = PluginFilterPolicy.classifyInstalled(entry)
        return tier == MobilePluginTier.PROVIDER_PROXY && !entry.inMagpieOnly && !entry.middlewareOnly && !entry.gatewayOnly
    }

    fun actionFor(listing: PluginListingItem): PluginAction {
        val e = entryFor(listing)
        val tier = PluginFilterPolicy.classifyListing(listing)
        val subs = e?.let { subsFor(it, listing) }.orEmpty()
        val pg = e?.takeIf { !it.off }?.let(::pageFor)
        return when {
            e != null && !e.off && subs.any { !it.signedIn } && !subs.any { it.signedIn } -> PluginAction.SIGN_IN
            e != null && PluginMarket.hasUpdate(e) -> PluginAction.UPDATE
            e != null && pg != null -> PluginAction.OPEN_PAGE
            e != null -> PluginAction.INSTALLED
            tier == MobilePluginTier.PROVIDER_PROXY && !bunReady -> PluginAction.NEEDS_FULL
            else -> PluginAction.INSTALL
        }
    }

    fun runOp(
        key: String,
        op: String,
        spec: String,
        off: Boolean? = null,
        seen: Int? = null,
        options: JsonObject? = null,
        clearOptions: Boolean = false,
        okMsg: String? = null,
    ) {
        val affectsCatalog = op == "add" || op == "remove" || op == "upgrade" || op == "off"
        scope.launch {
            busyKey = key
            safeSuspendCatching {
                app.catalogSync.runPluginMutation(affectsCatalog = affectsCatalog) {
                    app.api.pluginOp(op, spec, off = off, seen = seen, options = options, clearOptions = clearOptions)
                }
            }.onSuccess { resp ->
                if (resp.held != null) {
                    heldWarning = resp.held
                } else {
                    installedRaw = resp.plugins
                    if (okMsg != null) Toast.makeText(context, okMsg, Toast.LENGTH_SHORT).show()
                    if (affectsCatalog) {
                        pluginSubs = cache.pluginSubs
                        pluginPages = cache.pluginPages
                        refreshTick++
                    }
                }
            }.onFailure {
                Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show()
            }
            busyKey = null
        }
    }

    fun install(listing: PluginListingItem) =
        runOp(listing.`package`, "add", listing.`package`, okMsg = "已安装 ${listing.name.ifBlank { listing.`package` }}")

    fun upgrade(entry: PluginEntryItem) =
        runOp(entry.spec, "upgrade", entry.spec, okMsg = if (PluginMarket.hasUpdate(entry)) "已更新到 v${entry.latest}" else "已检查更新")

    fun signIn(entry: PluginEntryItem, listing: PluginListingItem? = listingFor(entry)) {
        val subs = subsFor(entry, listing)
        signInTarget = SignInTarget.PluginGroup(
            entry = entry,
            listing = listing,
            initialSubs = subs,
        )
    }

    fun onAction(listing: PluginListingItem) {
        when (actionFor(listing)) {
            PluginAction.INSTALL -> install(listing)
            PluginAction.UPDATE -> entryFor(listing)?.let(::upgrade)
            PluginAction.SIGN_IN -> entryFor(listing)?.let { signIn(it, listing) }
            PluginAction.OPEN_PAGE -> entryFor(listing)?.let(::pageFor)?.let { openingPage = it }
            PluginAction.INSTALLED, PluginAction.NEEDS_FULL -> detail = PluginDetail(listing, entryFor(listing))
        }
    }

    val mcpToolsUrl = remember(status.gatewayUrl) {
        "${status.gatewayUrl.trimEnd('/')}/mcp/magpie/tools"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        ScreenHeader(
            title = "插件",
            subtitle = if (bunReady) "Bun ${bunVersion.ifBlank { "1.5.0" }} 就绪" else "Lite 纯 Go",
            leading = onBack?.let { back ->
                {
                    IconButton(onClick = back, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
                    }
                }
            },
            actions = {
                // Top-right corner toggle button to reveal/hide desktop & Agent plugins!
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(if (showDesktopOptIn) c.accentSoft else c.pill)
                        .clickable {
                            val next = !showDesktopOptIn
                            app.prefs.setShowDesktopAgentPlugins(next)
                            Toast.makeText(
                                context,
                                if (next) "已开启显示桌面 / Agent 系插件" else "已隐藏仅桌面插件",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (showDesktopOptIn) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                        contentDescription = "显示桌面插件",
                        tint = if (showDesktopOptIn) c.accent else c.fg2,
                        modifier = Modifier.size(13.5.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (!showDesktopOptIn && totalHiddenCount > 0) "桌面 $totalHiddenCount" else "桌面",
                        color = if (showDesktopOptIn) c.accent else c.fg2,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.width(4.dp))

                // China mirror pill
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(if (chinaMirror) c.accentSoft else c.pill)
                        .clickable(enabled = gatewayReady && !mirrorBusy) {
                            val next = !chinaMirror
                            mirrorBusy = true
                            scope.launch {
                                safeSuspendCatching { app.api.setPluginMirror(next) }
                                    .onSuccess {
                                        chinaMirror = it
                                        cache.chinaMirror = it
                                        Toast.makeText(
                                            context,
                                            if (it) "已开启国内镜像加速" else "已切回默认源",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    .onFailure { Toast.makeText(context, "切换镜像失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                mirrorBusy = false
                            }
                        }
                        .padding(horizontal = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusDot(kind = if (chinaMirror) DotKind.OK else DotKind.IDLE, size = 5.5.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "镜像",
                        color = if (chinaMirror) c.accent else c.fg2,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = { showManualInstall = true },
                    enabled = gatewayReady,
                    modifier = Modifier.size(34.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "手动安装插件", tint = c.fg, modifier = Modifier.size(20.dp))
                }

                IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(34.dp)) {
                    if (loading) ExpressiveLoadingIndicator(color = c.accent, size = 19.dp)
                    else Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(19.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "seg") {
                SegmentedControl(
                    options = PluginTab.entries.map { t ->
                        t to if (t == PluginTab.INSTALLED && installed.isNotEmpty()) "${t.label} ${installed.size}" else t.label
                    },
                    selected = tab,
                    onSelect = { tab = it },
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (tab == PluginTab.DISCOVER) {
                item(key = "search") {
                    PillSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "搜索社区 / GitHub / npm 插件、订阅或工具…",
                    )
                }

                // Fine-grained desktop-aligned category strip (全部 / 订阅 / 中间件 / 隐私 / 工具 / 页面 / Agent)
                item(key = "cat-strip") {
                    val cats = remember(showDesktopOptIn, categoryCounts) {
                        PluginCategoryFilter.entries.filter { cat ->
                            cat != PluginCategoryFilter.AGENT || showDesktopOptIn || (categoryCounts[cat] ?: 0) > 0
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        cats.forEach { cat ->
                            val selected = selectedCategory == cat
                            val cnt = categoryCounts[cat] ?: 0
                            Row(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) c.ink else c.card)
                                    .border(
                                        width = 0.75.dp,
                                        color = if (selected) c.ink else c.line,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedCategory = cat }
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                cat.kind?.let { k ->
                                    Icon(
                                        imageVector = pluginKindGlyph(k),
                                        contentDescription = null,
                                        tint = if (selected) c.onInk else kindColor(c, k),
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = cat.labelZh,
                                    color = if (selected) c.onInk else c.fg,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                                if (cnt > 0) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = cnt.toString(),
                                        color = if (selected) c.onInk.copy(alpha = 0.72f) else c.muted,
                                        fontSize = 10.5.sp,
                                        fontFamily = MagpieMono,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Single-line compact Source + Sort + Uninstalled filter strip
                item(key = "filter-sort-strip") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PluginSourceFilter.entries.forEach { src ->
                            val sel = selectedSource == src
                            FlatFilterPill(
                                label = src.labelZh,
                                selected = sel,
                                accentTint = true,
                                onClick = { selectedSource = src },
                            )
                        }
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.dp)
                                .width(1.dp)
                                .height(14.dp)
                                .background(c.line),
                        )
                        PluginSortMode.entries.forEach { mode ->
                            val sel = sortMode == mode
                            FlatFilterPill(
                                label = mode.labelZh,
                                selected = sel,
                                accentTint = false,
                                onClick = { sortMode = mode },
                            )
                        }
                        FlatFilterPill(
                            label = "仅未装",
                            selected = onlyUninstalled,
                            accentTint = true,
                            onClick = { onlyUninstalled = !onlyUninstalled },
                        )
                    }
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                item(key = "err") {
                    MagpieCard(backgroundColor = c.redSoft, cornerRadius = 16.dp) {
                        Text(errorMsg.orEmpty(), color = c.red, fontSize = 12.5.sp, modifier = Modifier.padding(14.dp))
                    }
                }
            }

            when (tab) {
                PluginTab.INSTALLED -> {
                    if (installed.isEmpty()) {
                        item(key = "empty-installed") {
                            if (loading || !hasLoaded) SkeletonCards(2)
                            else EmptyPluginsCard(
                                title = "尚未安装扩展插件",
                                body = "在「订阅反代」或「账号扩展」中安装所需插件，或点击右上角 + 输入 npm 包名 / GitHub 仓库。",
                            )
                        }
                    } else {
                        items(installed, key = { "e:" + it.spec }) { e ->
                            val listing = listingFor(e)
                            val matchedSubs = subsFor(e, listing)
                            val page = if (!e.off) pageFor(e) else null
                            val signedSub = matchedSubs.firstOrNull { it.signedIn }
                            InstalledPluginCard(
                                entry = e,
                                listing = listing,
                                matchedSubs = matchedSubs,
                                pluginPage = page,
                                canSignIn = canSignIn(e, listing, matchedSubs),
                                mcpToolsUrl = mcpToolsUrl,
                                busy = busyKey != null && busyKey == e.spec,
                                onToggle = { on -> runOp(e.spec, "off", e.spec, off = !on) },
                                onSignIn = { signIn(e, listing) },
                                onManageAccounts = if (signedSub != null && onOpenProvider != null) {
                                    { onOpenProvider(signedSub.id) }
                                } else null,
                                onOpenPage = page?.let { pg -> { openingPage = pg } },
                                onOptions = { optionsTarget = e },
                                onToggleTools = { pluginPkg, nextOn ->
                                    scope.launch {
                                        safeSuspendCatching { app.api.setPluginToolsOn(pluginPkg, nextOn) }
                                            .onSuccess {
                                                refreshTick++
                                                Toast.makeText(
                                                    context,
                                                    if (nextOn) "已向所有 Agent 暴露 MCP 工具" else "已对 Agent 隐藏 MCP 工具",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                            .onFailure { Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                                onUpgrade = { upgrade(e) },
                                onRemove = { removeTarget = e },
                                onOpen = { detail = PluginDetail(listing, e) },
                            )
                        }
                    }
                }

                PluginTab.DISCOVER -> {
                    val showSpotlight = query.isBlank() &&
                        selectedCategory == PluginCategoryFilter.ALL &&
                        selectedSource == PluginSourceFilter.ALL &&
                        !onlyUninstalled &&
                        weekPicks.day != null
                    if (showSpotlight) {
                        val pick = weekPicks.day!!
                        val pickEntry = entryFor(pick)
                        item(key = "discover-spotlight") {
                            TodayPickSpotlightCard(
                                listing = pick,
                                entry = pickEntry,
                                stat = PluginMarket.countFor(pick, counts),
                                action = actionFor(pick),
                                busy = busyKey != null && (busyKey == pick.`package` || busyKey == pickEntry?.spec),
                                onAction = { onAction(pick) },
                                onOpen = { detail = PluginDetail(pick, pickEntry) },
                                onOpenRanking = { tab = PluginTab.RANKING },
                            )
                        }
                    }

                    if (discoverListings.isEmpty() && filteredNpmHits.isEmpty() && !npmSearching) {
                        item(key = "empty-discover") {
                            if ((loading || !hasLoaded) && allCatalog.isEmpty()) SkeletonCards(3)
                            else EmptyPluginsCard(
                                title = if (query.isBlank()) "当前分类暂无插件" else "没有匹配的插件",
                                body = "尝试切换分类、来源筛选，或点击右上角 + 直接安装 npm / GitHub 插件。",
                            )
                        }
                    } else {
                        items(discoverListings, key = { "l:" + it.`package` }) { l ->
                            val e = entryFor(l)
                            PluginListingCard(
                                listing = l,
                                entry = e,
                                stat = PluginMarket.countFor(l, counts),
                                liked = isLiked(l.`package`),
                                action = actionFor(l),
                                busy = busyKey != null && (busyKey == l.`package` || busyKey == e?.spec),
                                desktopOnly = PluginFilterPolicy.classifyListing(l) == MobilePluginTier.DESKTOP_OR_AGENT,
                                onAction = { onAction(l) },
                                onOpen = { detail = PluginDetail(l, e) },
                            )
                        }
                    }

                    // Live npm search section (ported from desktop plugins.js `On npm`)
                    if (query.trim().length >= 2) {
                        if (npmSearching) {
                            item(key = "npm-searching") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(strokeWidth = 1.8.dp, color = c.accent, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("正在检索 npm 插件仓库…", color = c.muted, fontSize = 12.sp)
                                }
                            }
                        } else if (filteredNpmHits.isNotEmpty()) {
                            item(key = "npm-head") {
                                SectionHeaderText("来自 npm 全库搜索 (${filteredNpmHits.size})")
                            }
                            items(filteredNpmHits, key = { "npm:" + it.`package` }) { hit ->
                                val e = entryFor(hit)
                                PluginListingCard(
                                    listing = hit,
                                    entry = e,
                                    stat = PluginMarket.countFor(hit, counts),
                                    liked = isLiked(hit.`package`),
                                    action = actionFor(hit),
                                    busy = busyKey != null && (busyKey == hit.`package` || busyKey == e?.spec),
                                    desktopOnly = PluginFilterPolicy.classifyListing(hit) == MobilePluginTier.DESKTOP_OR_AGENT,
                                    onAction = { onAction(hit) },
                                    onOpen = { detail = PluginDetail(hit, e) },
                                )
                            }
                        }
                    }
                }

                PluginTab.RANKING -> {
                    if (allCatalog.isEmpty() && (loading || !hasLoaded)) {
                        item(key = "rank-skel") { SkeletonCards(3) }
                    } else {
                        weekPicks.day?.let { pick ->
                            val e = entryFor(pick)
                            item(key = "rank-day") {
                                TodayPickHeroCard(
                                    listing = pick,
                                    entry = e,
                                    stat = PluginMarket.countFor(pick, counts),
                                    action = actionFor(pick),
                                    busy = busyKey != null && (busyKey == pick.`package` || busyKey == e?.spec),
                                    onAction = { onAction(pick) },
                                    onOpen = { detail = PluginDetail(pick, e) },
                                )
                            }
                        }

                        if (weekPicks.used.isNotEmpty()) {
                            item(key = "rank-used") {
                                LeaderboardShelfCard(
                                    title = "最多使用",
                                    subtitle = "基于 Magpie 社区近 7 天活跃用户",
                                    icon = Icons.Outlined.EmojiEvents,
                                    iconTint = c.amber,
                                    items = weekPicks.used,
                                    metricText = { l ->
                                        val u = PluginMarket.countFor(l, counts)?.users ?: 0
                                        "${PluginMarket.formatCount(u.toLong())} 人在用"
                                    },
                                    actionFor = ::actionFor,
                                    entryFor = ::entryFor,
                                    busyKey = busyKey,
                                    onAction = ::onAction,
                                    onOpen = { l -> detail = PluginDetail(l, entryFor(l)) },
                                )
                            }
                        }

                        if (weekPicks.liked.isNotEmpty()) {
                            item(key = "rank-liked") {
                                LeaderboardShelfCard(
                                    title = "最受欢迎",
                                    subtitle = "社区用户点赞数最高",
                                    icon = Icons.Filled.Favorite,
                                    iconTint = c.red,
                                    items = weekPicks.liked,
                                    metricText = { l ->
                                        val lk = PluginMarket.countFor(l, counts)?.likes ?: 0
                                        "♥ ${PluginMarket.formatCount(lk.toLong())}"
                                    },
                                    actionFor = ::actionFor,
                                    entryFor = ::entryFor,
                                    busyKey = busyKey,
                                    onAction = ::onAction,
                                    onOpen = { l -> detail = PluginDetail(l, entryFor(l)) },
                                )
                            }
                        }

                        if (weekPicks.trending.isNotEmpty()) {
                            item(key = "rank-trending") {
                                LeaderboardShelfCard(
                                    title = "飙升趋势",
                                    subtitle = "本周新增安装增速最快",
                                    icon = Icons.AutoMirrored.Outlined.TrendingUp,
                                    iconTint = c.green,
                                    items = weekPicks.trending,
                                    metricText = { l ->
                                        val f = PluginMarket.countFor(l, counts)?.fresh ?: 0
                                        "+${PluginMarket.formatCount(f.toLong())} 本周"
                                    },
                                    actionFor = ::actionFor,
                                    entryFor = ::entryFor,
                                    busyKey = busyKey,
                                    onAction = ::onAction,
                                    onOpen = { l -> detail = PluginDetail(l, entryFor(l)) },
                                )
                            }
                        }

                        if (weekPicks.downloaded.isNotEmpty()) {
                            item(key = "rank-downloaded") {
                                LeaderboardShelfCard(
                                    title = "本周下载榜",
                                    subtitle = "npm 仓库近 7 天下载量排行",
                                    icon = Icons.Outlined.Download,
                                    iconTint = c.accent,
                                    items = weekPicks.downloaded,
                                    metricText = { l ->
                                        "${PluginMarket.formatCount(l.npm?.weekly ?: 0L)}/周"
                                    },
                                    actionFor = ::actionFor,
                                    entryFor = ::entryFor,
                                    busyKey = busyKey,
                                    onAction = ::onAction,
                                    onOpen = { l -> detail = PluginDetail(l, entryFor(l)) },
                                )
                            }
                        }

                        if (weekPicks.featured.isNotEmpty()) {
                            item(key = "rank-featured") {
                                LeaderboardShelfCard(
                                    title = "社区精选榜",
                                    subtitle = "联网同步统计后自动展示实时用户与下载榜单",
                                    icon = Icons.Outlined.AutoAwesome,
                                    iconTint = c.accent,
                                    items = weekPicks.featured,
                                    metricText = { l -> PluginMarket.kindOf(l).labelZh },
                                    actionFor = ::actionFor,
                                    entryFor = ::entryFor,
                                    busyKey = busyKey,
                                    onAction = ::onAction,
                                    onOpen = { l -> detail = PluginDetail(l, entryFor(l)) },
                                )
                            }
                        }
                    }
                }

                PluginTab.BUILTIN -> {
                    item(key = "builtin-note") {
                        Text(
                            text = "Magpie 内核自带的模块化能力（对应桌面版「内置」插件页）。正在被路由组或配置使用中的模块将保持开启。",
                            color = c.muted,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                        )
                    }
                    if (visibleBuiltins.isEmpty()) {
                        item(key = "builtin-empty") {
                            if (loading || !hasLoaded) SkeletonCards(3)
                            else EmptyPluginsCard(title = "正在读取内置插件", body = "等待本机网关返回模块状态…")
                        }
                    } else {
                        items(visibleBuiltins, key = { "bi:" + it.id }) { b ->
                            BuiltinPluginCard(
                                item = b,
                                busy = busyKey == "bi:${b.id}",
                                onToggle = { nextOn ->
                                    scope.launch {
                                        busyKey = "bi:${b.id}"
                                        safeSuspendCatching {
                                            app.catalogSync.runMutation { app.api.setBuiltinPlugin(b.id, nextOn) }
                                        }
                                            .onSuccess {
                                                builtinsRaw = it
                                                cache.builtinPlugins = it
                                            }
                                            .onFailure { Toast.makeText(context, "切换失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                        busyKey = null
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    detail?.let { d ->
        val liveEntry = d.entry?.let { e -> installed.firstOrNull { it.spec == e.spec } }
            ?: d.listing?.let { entryFor(it) }
        val liveListing = d.listing?.let { l -> allCatalog.firstOrNull { it.`package` == l.`package` } ?: l }
        val matchedSubs = liveEntry?.let { subsFor(it, liveListing) }.orEmpty()
        val livePage = liveEntry?.takeIf { !it.off }?.let(::pageFor)
        val signedSub = matchedSubs.firstOrNull { it.signedIn }
        val detailPkg = liveListing?.`package` ?: liveEntry?.let { it.`package`.ifBlank { PluginMarket.packageName(it.spec) } }.orEmpty()
        val detailStat = liveListing?.let { PluginMarket.countFor(it, counts) }
            ?: counts[PluginMarket.packageName(detailPkg)]
        PluginDetailSheet(
            app = app,
            listing = liveListing,
            entry = liveEntry,
            stat = detailStat,
            liked = isLiked(detailPkg),
            likeBusy = likeBusyPkg != null && likeBusyPkg == PluginMarket.packageName(detailPkg),
            matchedSubs = matchedSubs,
            pluginPage = livePage,
            canSignIn = liveEntry?.let { canSignIn(it, liveListing, matchedSubs) } == true,
            mcpToolsUrl = mcpToolsUrl,
            action = liveListing?.let { actionFor(it) },
            bunReady = bunReady,
            busy = busyKey != null && (busyKey == liveListing?.`package` || busyKey == liveEntry?.spec),
            onToggleLike = {
                if (liveEntry == null) {
                    Toast.makeText(context, "安装该插件后即可点赞", Toast.LENGTH_SHORT).show()
                } else {
                    toggleLike(detailPkg)
                }
            },
            onInstall = { liveListing?.let(::install) },
            onUpgrade = { liveEntry?.let(::upgrade) },
            onToggle = { on -> liveEntry?.let { runOp(it.spec, "off", it.spec, off = !on) } },
            onSignIn = { liveEntry?.let { detail = null; signIn(it, liveListing) } },
            onManageAccounts = if (signedSub != null && onOpenProvider != null) {
                {
                    detail = null
                    onOpenProvider(signedSub.id)
                }
            } else null,
            onOpenPage = livePage?.let { pg ->
                {
                    detail = null
                    openingPage = pg
                }
            },
            onOpenOptions = { liveEntry?.let { detail = null; optionsTarget = it } },
            onToggleProviderOption = { pid, optKey, nextOn ->
                scope.launch {
                    safeSuspendCatching {
                        app.catalogSync.runProviderMutation {
                            app.api.setPluginProviderOption(pid, optKey, nextOn)
                            app.api.getProviders()
                        }
                    }.onSuccess { resp ->
                        pluginSubs = resp.plugins
                    }.onFailure {
                        Toast.makeText(context, "保存开关失败: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onToggleTools = { pluginPkg, nextOn ->
                scope.launch {
                    safeSuspendCatching { app.api.setPluginToolsOn(pluginPkg, nextOn) }
                        .onSuccess { refreshTick++ }
                        .onFailure { Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            },
            onRemove = { liveEntry?.let { removeTarget = it } },
            onDismiss = { detail = null },
        )
    }

    optionsTarget?.let { targetEntry ->
        val live = installed.firstOrNull { it.spec == targetEntry.spec } ?: targetEntry
        val listing = listingFor(live)
        PluginOptionsSheet(
            app = app,
            entry = live,
            displayName = PluginMarket.shownName(live, listing),
            busy = busyKey == live.spec,
            onSave = { parsedObj ->
                optionsTarget = null
                runOp(live.spec, "options", live.spec, options = parsedObj, okMsg = "已保存插件参数")
            },
            onClear = {
                optionsTarget = null
                runOp(live.spec, "options", live.spec, clearOptions = true, okMsg = "已清空自定义参数")
            },
            onDismiss = { optionsTarget = null },
        )
    }

    if (showManualInstall) {
        ManualInstallDialog(
            busy = busyKey == "manual",
            onInstall = { specInput ->
                showManualInstall = false
                runOp("manual", "add", specInput, okMsg = "已安装 $specInput")
            },
            onDismiss = { showManualInstall = false },
        )
    }

    heldWarning?.let { held ->
        HeldScanDialog(
            held = held,
            onConfirm = {
                val warnCount = held.report.findings.size + held.report.more
                val specToAdd = held.spec
                heldWarning = null
                runOp(specToAdd, "add", specToAdd, seen = warnCount.coerceAtLeast(1), okMsg = "已安装 $specToAdd")
            },
            onDismiss = { heldWarning = null },
        )
    }

    removeTarget?.let { e ->
        val titleName = PluginMarket.shownName(e, listingFor(e))
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            containerColor = c.card,
            title = { Text("卸载 $titleName？", color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    if (e.providers.isNotEmpty() || subsFor(e).isNotEmpty()) "它登录的订阅账号会随插件保留，重新安装后可继续使用。" else "插件会从 Magpie 中移除。",
                    color = c.fg2,
                    fontSize = 13.5.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    removeTarget = null
                    detail = null
                    runOp(e.spec, "remove", e.spec, okMsg = "已卸载 $titleName")
                }) { Text("卸载", color = c.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) { Text("取消", color = c.muted) }
            },
        )
    }

    signInTarget?.let { target ->
        UnifiedSignInSheet(
            app = app,
            target = target,
            onDone = {
                signInTarget = null
                refreshTick++
            },
            onDismiss = { signInTarget = null },
        )
    }

    openingPage?.let { pg ->
        PluginPageHostDialog(
            app = app,
            page = pg,
            onDismiss = { openingPage = null },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Leaderboard & fine-grained filter components (mirroring desktop pluginweek.js + plugins.js)
// ---------------------------------------------------------------------------------------------

@Composable
private fun FlatFilterPill(
    label: String,
    selected: Boolean,
    accentTint: Boolean,
    onClick: () -> Unit,
) {
    val c = MagpieTheme.colors
    val bg = when {
        selected && accentTint -> c.accentSoft
        selected -> c.pill
        else -> Color.Transparent
    }
    val fg = when {
        selected && accentTint -> c.accent
        selected -> c.fg
        else -> c.muted
    }
    Box(
        modifier = Modifier
            .height(27.dp)
            .clip(CircleShape)
            .background(bg)
            .border(
                width = if (selected) 0.dp else 0.6.dp,
                color = if (selected) Color.Transparent else c.line2,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun TodayPickSpotlightCard(
    listing: PluginListingItem,
    entry: PluginEntryItem?,
    stat: PluginCountStat?,
    action: PluginAction,
    busy: Boolean,
    onAction: () -> Unit,
    onOpen: () -> Unit,
    onOpenRanking: () -> Unit,
) {
    val c = MagpieTheme.colors
    val kind = PluginMarket.kindOf(listing)
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(0.9.dp, c.accent.copy(alpha = 0.32f), shape)
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.5.dp))
            Spacer(Modifier.width(5.dp))
            Text("今日精选", color = c.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .clickable(onClick = onOpenRanking)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("排行榜", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MagpieLogoTile(icon = PluginMarket.iconOf(listing), size = 42.dp, fallback = pluginKindGlyph(kind))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listing.name.ifBlank { listing.`package` },
                    color = c.fg,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val desc = listing.summaryFor("zh").ifBlank { shortPackage(listing.`package`) }
                Text(
                    text = desc,
                    color = c.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildList {
                    add(kind.labelZh)
                    stat?.users?.takeIf { it > 0 }?.let { add("${PluginMarket.formatCount(it.toLong())} 人在用") }
                    listing.npm?.weekly?.takeIf { it > 0 }?.let { add("${PluginMarket.formatCount(it)}/周") }
                    if (entry != null) add("已安装")
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, color = c.faint, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            ActionPill(action = action, busy = busy, onClick = onAction)
        }
    }
}

@Composable
private fun TodayPickHeroCard(
    listing: PluginListingItem,
    entry: PluginEntryItem?,
    stat: PluginCountStat?,
    action: PluginAction,
    busy: Boolean,
    onAction: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = MagpieTheme.colors
    val kind = PluginMarket.kindOf(listing)
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(1.dp, c.accent.copy(alpha = 0.35f), shape)
            .clickable(onClick = onOpen)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(c.accentSoft)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(12.5.dp))
                Spacer(Modifier.width(4.dp))
                Text("今日精选 · 每日轮换", color = c.accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.weight(1f))
            KindChip(kind)
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            MagpieLogoTile(icon = PluginMarket.iconOf(listing), size = 50.dp, fallback = pluginKindGlyph(kind))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listing.name.ifBlank { listing.`package` },
                    color = c.fg,
                    fontSize = 16.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Byline(listing)
            }
            Spacer(Modifier.width(10.dp))
            ActionPill(action = action, busy = busy, onClick = onAction)
        }
        val summary = listing.summaryFor("zh")
        if (summary.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(summary, color = c.fg2, fontSize = 12.5.sp, lineHeight = 18.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            stat?.users?.takeIf { it > 0 }?.let { CommunityUsersBadge(it) }
            stat?.likes?.takeIf { it > 0 }?.let { CommunityLikesBadge(it, liked = false) }
            listing.npm?.weekly?.takeIf { it > 0 }?.let { WeeklyDownloads(it) }
            VersionLabel(listing, entry)
        }
    }
}

@Composable
private fun LeaderboardShelfCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    items: List<PluginListingItem>,
    metricText: (PluginListingItem) -> String,
    actionFor: (PluginListingItem) -> PluginAction,
    entryFor: (PluginListingItem) -> PluginEntryItem?,
    busyKey: String?,
    onAction: (PluginListingItem) -> Unit,
    onOpen: (PluginListingItem) -> Unit,
) {
    val c = MagpieTheme.colors
    MagpieCard(cornerRadius = 20.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(7.dp))
                Text(title, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = subtitle,
                    color = c.faint,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            items.forEachIndexed { idx, l ->
                MagpieCardDivider(indentStart = 16.dp)
                val e = entryFor(l)
                val kind = PluginMarket.kindOf(l)
                val rank = idx + 1
                val rankBg = when (rank) {
                    1 -> c.amberSoft
                    2 -> c.accentSoft
                    3 -> c.greenSoft
                    else -> c.pill
                }
                val rankFg = when (rank) {
                    1 -> c.amber
                    2 -> c.accent
                    3 -> c.green
                    else -> c.muted
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(l) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(rankBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = rank.toString(),
                            color = rankFg,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = MagpieMono,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    MagpieLogoTile(icon = PluginMarket.iconOf(l), size = 36.dp, fallback = pluginKindGlyph(kind))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = l.name.ifBlank { l.`package` },
                            color = c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = kind.labelZh,
                                color = kindColor(c, kind),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                            Text(
                                text = " · ${metricText(l)}",
                                color = c.muted,
                                fontSize = 11.sp,
                                fontFamily = MagpieMono,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    ActionPill(
                        action = actionFor(l),
                        busy = busyKey != null && (busyKey == l.`package` || busyKey == e?.spec),
                        onClick = { onAction(l) },
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Market card (plugins.js card(): pm-top · pm-sum · pm-meta)
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginListingCard(
    listing: PluginListingItem,
    entry: PluginEntryItem?,
    stat: PluginCountStat?,
    liked: Boolean,
    action: PluginAction,
    busy: Boolean,
    desktopOnly: Boolean,
    onAction: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = MagpieTheme.colors
    val kind = PluginMarket.kindOf(listing)
    PmCardSurface(highlighted = entry != null, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MagpieLogoTile(
                icon = PluginMarket.iconOf(listing),
                size = 44.dp,
                fallback = pluginKindGlyph(kind),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = listing.name.ifBlank { listing.`package` },
                    color = c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(1.dp))
                Byline(listing)
            }
            Spacer(Modifier.width(10.dp))
            ActionPill(action = action, busy = busy, onClick = onAction)
        }
        val summary = listing.summaryFor("zh")
        if (summary.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = summary,
                color = c.fg2,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (!listing.kindUnknown) KindChip(kind)
            if (desktopOnly) PmChip("桌面", bg = c.pill, fg = c.muted)
            if (listing.github != null) {
                PmChip("GitHub 社区", bg = c.amberSoft, fg = c.amber)
                if (listing.github.stars > 0) GithubStars(listing.github.stars)
            }
            stat?.users?.takeIf { it > 0 }?.let { CommunityUsersBadge(it) }
            stat?.likes?.takeIf { it > 0 }?.let { CommunityLikesBadge(it, liked = liked) }
            listing.npm?.weekly?.takeIf { it > 0 }?.let { WeeklyDownloads(it) }
            VersionLabel(listing, entry)
            if (entry?.error?.isNotBlank() == true && !entry.off) PmChip("未加载", bg = c.redSoft, fg = c.red)
            else if (entry?.off == true) PmChip("已停用", bg = c.pill, fg = c.muted)
            if (listing.replaces.isNotBlank()) PmChip("替代内置", bg = c.accentSoft, fg = c.accent)
        }
    }
}

@Composable
private fun CommunityUsersBadge(users: Int) {
    val c = MagpieTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
        Icon(Icons.Outlined.Group, contentDescription = null, tint = c.muted, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(2.5.dp))
        Text(PluginMarket.formatCount(users.toLong()), color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
    }
}

@Composable
private fun CommunityLikesBadge(likes: Int, liked: Boolean) {
    val c = MagpieTheme.colors
    val tint = if (liked) c.red else c.muted
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
        Icon(
            imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(11.5.dp),
        )
        Spacer(Modifier.width(2.5.dp))
        Text(PluginMarket.formatCount(likes.toLong()), color = tint, fontSize = 11.sp, fontFamily = MagpieMono)
    }
}

@Composable
private fun Byline(listing: PluginListingItem) {
    val c = MagpieTheme.colors
    val author = listing.npm?.publisher?.takeIf { it.isNotBlank() } ?: listing.github?.owner.orEmpty()
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (listing.community) {
            Icon(Icons.Outlined.Verified, contentDescription = null, tint = c.green, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = when {
                listing.community -> "magpie 社区"
                author.isNotBlank() -> "by $author"
                else -> shortPackage(listing.`package`)
            },
            color = if (listing.community) c.green else c.muted,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (listing.community || author.isNotBlank()) {
            Text(
                text = " · " + shortPackage(listing.github?.repo ?: listing.`package`),
                color = c.faint,
                fontSize = 11.sp,
                fontFamily = MagpieMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun shortPackage(pkg: String): String =
    pkg.removePrefix("github:").substringAfterLast('/').removePrefix("opencode-").ifBlank { pkg }

@Composable
private fun VersionLabel(listing: PluginListingItem, entry: PluginEntryItem?) {
    val c = MagpieTheme.colors
    val installedV = entry?.version.orEmpty()
    val npmV = listing.npm?.version.orEmpty()
    if (installedV.isBlank() && npmV.isBlank()) return
    val up = entry != null && PluginMarket.hasUpdate(entry)
    Text(
        text = "v" + installedV.ifBlank { npmV } + if (up) " → v${entry!!.latest}" else "",
        color = if (up) c.accent else c.muted,
        fontSize = 11.sp,
        fontFamily = MagpieMono,
        fontWeight = if (up) FontWeight.Medium else FontWeight.Normal,
        modifier = Modifier.padding(top = 1.dp),
    )
}

@Composable
private fun WeeklyDownloads(n: Long) {
    val c = MagpieTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
        Icon(Icons.Outlined.Download, contentDescription = null, tint = c.muted, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(2.dp))
        Text("${PluginMarket.formatCount(n)}/周", color = c.muted, fontSize = 11.sp)
    }
}

@Composable
private fun GithubStars(stars: Int) {
    val c = MagpieTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 1.dp)) {
        Icon(Icons.Outlined.StarOutline, contentDescription = null, tint = c.muted, modifier = Modifier.size(12.dp))
        Spacer(Modifier.width(2.dp))
        Text(PluginMarket.formatCount(stars.toLong()), color = c.muted, fontSize = 11.sp)
    }
}

@Composable
private fun ActionPill(action: PluginAction, busy: Boolean, onClick: () -> Unit) {
    val c = MagpieTheme.colors
    val (label, bg, fg) = when (action) {
        PluginAction.INSTALL -> Triple("安装", c.ink, c.onInk)
        PluginAction.SIGN_IN -> Triple("登录", c.accent, c.accentFg)
        PluginAction.OPEN_PAGE -> Triple("打开", c.accent, c.accentFg)
        PluginAction.UPDATE -> Triple("更新", c.accent, c.accentFg)
        PluginAction.INSTALLED -> Triple("已装", c.greenSoft, c.green)
        PluginAction.NEEDS_FULL -> Triple("需 Full", c.amberSoft, c.amber)
    }
    val icon: ImageVector? = when (action) {
        PluginAction.INSTALL -> Icons.Outlined.Download
        PluginAction.SIGN_IN -> Icons.AutoMirrored.Outlined.Login
        PluginAction.OPEN_PAGE -> Icons.AutoMirrored.Outlined.OpenInNew
        PluginAction.UPDATE -> Icons.Outlined.Upgrade
        PluginAction.INSTALLED -> Icons.Outlined.Check
        PluginAction.NEEDS_FULL -> null
    }
    Row(
        modifier = Modifier
            .height(30.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(strokeWidth = 1.8.dp, color = fg, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------------------------------------
// Installed card (plugininstalled.js row, adapted for touch)
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledPluginCard(
    entry: PluginEntryItem,
    listing: PluginListingItem?,
    matchedSubs: List<PluginSubItem>,
    pluginPage: PluginPageItem?,
    canSignIn: Boolean,
    mcpToolsUrl: String,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onSignIn: () -> Unit,
    onManageAccounts: (() -> Unit)?,
    onOpenPage: (() -> Unit)?,
    onOptions: () -> Unit,
    onToggleTools: (String, Boolean) -> Unit,
    onUpgrade: () -> Unit,
    onRemove: () -> Unit,
    onOpen: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val kinds = PluginMarket.kindsOf(entry)
    val update = PluginMarket.hasUpdate(entry)
    val dot = when {
        entry.off -> DotKind.IDLE
        entry.error.isNotBlank() || entry.middleware?.error?.isNotBlank() == true -> DotKind.ERROR
        else -> DotKind.OK
    }
    val icon = installedIconOf(entry, listing, matchedSubs)
    val name = PluginMarket.shownName(entry, listing)
    val tier = PluginFilterPolicy.classifyInstalled(entry)
    val hasOptions = !entry.off && (
        entry.isMiddleware || entry.isGateway || entry.isPrivacy ||
            entry.options != null || entry.optionsExample != null
        )

    PmCardSurface(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MagpieLogoTile(icon = icon, size = 44.dp, fallback = pluginKindGlyph(kinds.firstOrNull()), dimmed = entry.off)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(kind = dot, size = 6.5.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = name,
                        color = if (entry.off) c.muted else c.fg,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(1.dp))
                val verPart = when {
                    entry.version.isNotBlank() -> " · v${entry.version}"
                    entry.commit.isNotBlank() -> " · ${entry.commit}"
                    else -> ""
                }
                Text(
                    text = shortPackage(entry.`package`.ifBlank { PluginMarket.packageName(entry.spec) }) + verPart,
                    color = c.muted,
                    fontSize = 11.5.sp,
                    fontFamily = MagpieMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = !entry.off,
                onCheckedChange = onToggle,
                enabled = !busy,
                colors = magpieSwitchColors(),
            )
        }

        Spacer(Modifier.height(10.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            kinds.take(2).forEach { KindChip(it) }
            PmChip(
                text = if (tier == MobilePluginTier.MIDDLEWARE && !entry.isGateway && entry.tools.isEmpty()) "纯 Go / 网关" else "Bun",
                bg = c.pill,
                fg = c.fg2,
            )
            if (matchedSubs.isNotEmpty()) {
                matchedSubs.take(3).forEach { sub ->
                    val subLabel = sub.name.ifBlank { sub.pid }
                    if (sub.signedIn) {
                        PmChip("$subLabel · 已登录", bg = c.greenSoft, fg = c.green)
                    } else {
                        PmChip("$subLabel · 未登录", bg = c.accentSoft, fg = c.accent)
                    }
                }
            } else {
                entry.providers.take(3).forEach { pName ->
                    PmChip(pName, bg = c.accentSoft, fg = c.accent)
                }
            }
            if (update) PmChip("v${entry.version} → v${entry.latest}", bg = c.accentSoft, fg = c.accent, mono = true)
        }

        // Middleware / Request Hook telemetry line
        entry.middleware?.takeIf { !entry.off }?.let { mw ->
            Spacer(Modifier.height(8.dp))
            if (mw.error.isNotBlank()) {
                Text("中间件未加载: ${mw.error}", color = c.red, fontSize = 11.5.sp, maxLines = 2)
            } else if (mw.hooks.isNotEmpty() || mw.strategies.isNotEmpty()) {
                val info = buildList {
                    if (mw.hooks.isNotEmpty()) add("钩子: ${mw.hooks.joinToString(", ")}")
                    if (mw.calls > 0) add("${mw.calls} 次调用")
                    if (mw.strategies.isNotEmpty()) add("路由策略: ${mw.strategies.joinToString(", ")}")
                }.joinToString(" · ")
                Text(info, color = c.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        entry.gateway?.takeIf { !entry.off && it.calls > 0 }?.let { gw ->
            Spacer(Modifier.height(6.dp))
            Text(
                text = "请求钩子 · ${gw.calls} 次调用 · 平均 ${"%.1f".format(gw.avgMillis)}ms",
                color = c.muted,
                fontSize = 11.5.sp,
            )
        }

        // MCP Tools bridge line
        if (entry.tools.isNotEmpty() && !entry.off) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.card2)
                    .clickable { copyToClipboard(context, "MCP Tools URL", mcpToolsUrl, "已复制插件 MCP 工具服务地址") }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.Build, contentDescription = null, tint = c.accent, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "MCP 工具 (${entry.tools.size}): " + entry.tools.joinToString(", ") { it.mcp.ifBlank { it.name } },
                    color = c.fg2,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.ContentCopy, contentDescription = "复制 MCP 地址", tint = c.muted, modifier = Modifier.size(13.dp))
            }
        }

        if (entry.error.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(entry.error, color = c.red, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }

        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            if (onOpenPage != null && pluginPage != null) {
                SmallAction(
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    label = "打开页面",
                    tint = c.accent,
                    enabled = !busy,
                    onClick = onOpenPage,
                )
            }
            if (canSignIn) {
                val anySignedIn = matchedSubs.any { it.signedIn }
                val allSignedIn = matchedSubs.isNotEmpty() && matchedSubs.all { it.signedIn }
                if (anySignedIn && onManageAccounts != null) {
                    SmallAction(
                        icon = Icons.Outlined.ManageAccounts,
                        label = "账号管理",
                        tint = c.accent,
                        enabled = !busy,
                        onClick = onManageAccounts,
                    )
                } else {
                    SmallAction(
                        icon = Icons.AutoMirrored.Outlined.Login,
                        label = when {
                            allSignedIn -> "账号管理"
                            anySignedIn && matchedSubs.size > 1 -> "登录其他"
                            else -> "登录账号"
                        },
                        tint = if (allSignedIn) c.fg2 else c.accent,
                        enabled = !busy,
                        onClick = onSignIn,
                    )
                }
            }
            if (hasOptions) {
                SmallAction(
                    icon = Icons.Outlined.Tune,
                    label = "参数",
                    tint = if (entry.options != null) c.accent else c.fg2,
                    enabled = !busy,
                    onClick = onOptions,
                )
            }
            entry.toolsServer?.takeIf { !entry.off && entry.tools.isNotEmpty() }?.let { sv ->
                SmallAction(
                    icon = Icons.Outlined.Build,
                    label = if (sv.on) "隐藏工具" else "暴露工具",
                    tint = if (sv.on) c.fg2 else c.accent,
                    enabled = !busy,
                    onClick = { onToggleTools(sv.plugin, !sv.on) },
                )
            }
            SmallAction(
                Icons.Outlined.Upgrade,
                if (update) "更新" else "检查更新",
                if (update) c.accent else c.fg2,
                enabled = !busy,
                onClick = onUpgrade,
            )
            Spacer(Modifier.weight(1f))
            if (busy) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            IconButton(onClick = onRemove, enabled = !busy, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "卸载", tint = c.muted, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun installedIconOf(entry: PluginEntryItem, listing: PluginListingItem?, subs: List<PluginSubItem>): String =
    listing?.let { PluginMarket.iconOf(it) }.orEmpty()
        .ifBlank { entry.icon }
        .ifBlank {
            subs.firstNotNullOfOrNull { sub -> sub.icon.takeIf { ic -> ic.isNotBlank() && ic != "generic" } }.orEmpty()
        }

@Composable
private fun SmallAction(icon: ImageVector, label: String, tint: Color, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 7.dp, vertical = 0.dp),
        modifier = Modifier.height(34.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.5.dp))
        Spacer(Modifier.width(3.5.dp))
        Text(label, color = tint, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Built-in core Go plugin card (ported from desktop Plugins › Built-in)
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuiltinPluginCard(
    item: BuiltinPluginItem,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    val c = MagpieTheme.colors
    val (titleZh, descZh) = remember(item.id, item.name, item.sub) { PluginMarket.builtinMetaZh(item) }
    val locked = item.inUse > 0 || item.broken.isNotBlank()
    val glyph = remember(item.id) { builtinGlyph(item.id) }

    PmCardSurface(highlighted = item.on, onClick = { if (!locked && !busy) onToggle(!item.on) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MagpieLogoTile(
                icon = "",
                size = 42.dp,
                fallback = glyph,
                dimmed = !item.on,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(kind = if (item.on) DotKind.OK else DotKind.IDLE, size = 6.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = titleZh,
                        color = if (item.on) c.fg else c.muted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "magpie 内置模块 · ${item.id}",
                    color = c.faint,
                    fontSize = 11.sp,
                    fontFamily = MagpieMono,
                )
            }
            if (busy) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
            }
            Switch(
                checked = item.on,
                onCheckedChange = onToggle,
                enabled = !locked && !busy,
                colors = magpieSwitchColors(),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(descZh, color = c.fg2, fontSize = 12.5.sp, lineHeight = 18.sp)

        if (item.inUse > 0 || item.searches.isNotEmpty() || item.why.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PmChip("纯 Go 内核", bg = c.pill, fg = c.fg2)
                if (item.inUse > 0) {
                    PmChip("使用中 (${item.inUse}) · 保持开启", bg = c.greenSoft, fg = c.green)
                }
                item.searches.take(3).forEach { s ->
                    PmChip("搜索源: $s", bg = c.accentSoft, fg = c.accent)
                }
                if (item.why.isNotBlank()) {
                    PmChip(item.why, bg = c.amberSoft, fg = c.amber)
                }
            }
        }
    }
}

private fun builtinGlyph(id: String): ImageVector = when (id) {
    "budget" -> Icons.Outlined.AccountBalanceWallet
    "gateway" -> Icons.Outlined.Router
    "groups" -> Icons.Outlined.Hub
    "library" -> Icons.AutoMirrored.Outlined.LibraryBooks
    "middleware" -> Icons.Outlined.Bolt
    "otel" -> Icons.Outlined.TrackChanges
    "redact" -> Icons.Outlined.Shield
    "rotation", "routing" -> Icons.AutoMirrored.Outlined.AltRoute
    "search" -> Icons.Outlined.Language
    "sessions" -> Icons.Outlined.Forum
    "skydive" -> Icons.Outlined.DesktopWindows
    "tools" -> Icons.Outlined.Build
    "usage" -> Icons.Outlined.BarChart
    "warmups" -> Icons.Outlined.Schedule
    else -> Icons.Outlined.Extension
}

// ---------------------------------------------------------------------------------------------
// Detail sheet (plugins.js detail(): big pm-logo, facts, options, tools, README, actions)
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun PluginDetailSheet(
    app: MagpieApplication,
    listing: PluginListingItem?,
    entry: PluginEntryItem?,
    stat: PluginCountStat?,
    liked: Boolean,
    likeBusy: Boolean,
    matchedSubs: List<PluginSubItem>,
    pluginPage: PluginPageItem?,
    canSignIn: Boolean,
    mcpToolsUrl: String,
    action: PluginAction?,
    bunReady: Boolean,
    busy: Boolean,
    onToggleLike: () -> Unit,
    onInstall: () -> Unit,
    onUpgrade: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onSignIn: () -> Unit,
    onManageAccounts: (() -> Unit)?,
    onOpenPage: (() -> Unit)?,
    onOpenOptions: () -> Unit,
    onToggleProviderOption: (String, String, Boolean) -> Unit,
    onToggleTools: (String, Boolean) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val kind = listing?.let { PluginMarket.kindOf(it) } ?: entry?.let { PluginMarket.kindsOf(it).first() } ?: PluginKind.PROVIDER
    val tier = listing?.let { PluginFilterPolicy.classifyListing(it) } ?: entry?.let { PluginFilterPolicy.classifyInstalled(it) }
    val name = listing?.name?.takeIf { it.isNotBlank() } ?: entry?.let { PluginMarket.shownName(it, listing) }.orEmpty()
    val pkg = listing?.`package` ?: entry?.let { it.`package`.ifBlank { PluginMarket.packageName(it.spec) } }.orEmpty()
    val icon = entry?.let { installedIconOf(it, listing, matchedSubs) } ?: listing?.let { PluginMarket.iconOf(it) }.orEmpty()
    val npm = listing?.npm
    val summary = listing?.summaryFor("zh").orEmpty().ifBlank { npm?.description.orEmpty() }
    val hasOptions = entry != null && !entry.off && (
        entry.isMiddleware || entry.isGateway || entry.isPrivacy ||
            entry.options != null || entry.optionsExample != null
        )

    var readmeText by remember(pkg) { mutableStateOf<String?>(null) }
    var readmeLoading by remember(pkg) { mutableStateOf(false) }
    var showReadme by remember(pkg) { mutableStateOf(false) }

    LaunchedEffect(pkg, showReadme) {
        if (!showReadme || pkg.isBlank() || readmeText != null) return@LaunchedEffect
        readmeLoading = true
        try {
            safeSuspendCatching { app.api.getPluginPage(pkg, "zh-CN") }
                .onSuccess { readmeText = it.readme.ifBlank { "（该插件未附带 README 文档）" } }
                .onFailure { readmeText = "读取 README 失败：${it.message}" }
        } finally {
            readmeLoading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MagpieLogoTile(icon = icon, size = 56.dp, fallback = pluginKindGlyph(kind), dimmed = entry?.off == true)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, color = c.fg, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(2.dp))
                    if (listing != null) Byline(listing)
                    else Text(shortPackage(pkg), color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
                }
                if (busy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(18.dp))
                } else {
                    Row(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(CircleShape)
                            .background(if (liked) c.redSoft else c.pill)
                            .clickable(enabled = !likeBusy, onClick = onToggleLike)
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (liked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (liked) "已点赞" else "点赞",
                            tint = if (liked) c.red else c.fg2,
                            modifier = Modifier.size(14.dp),
                        )
                        val likeNum = stat?.likes ?: 0
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (likeNum > 0) PluginMarket.formatCount(likeNum.toLong()) else if (liked) "已赞" else "点赞",
                            color = if (liked) c.red else c.fg2,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = if (likeNum > 0) MagpieMono else null,
                        )
                    }
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                KindChip(kind)
                if (tier == MobilePluginTier.DESKTOP_OR_AGENT) PmChip("桌面", bg = c.pill, fg = c.muted)
                if (listing?.github != null) PmChip("GitHub 社区", bg = c.amberSoft, fg = c.amber)
                if (entry != null) PmChip(if (entry.off) "已停用" else "已安装", bg = if (entry.off) c.pill else c.greenSoft, fg = if (entry.off) c.muted else c.green)
                if (listing?.replaces?.isNotBlank() == true) PmChip("替代内置订阅", bg = c.accentSoft, fg = c.accent)
                matchedSubs.take(4).forEach { sub ->
                    val label = sub.name.ifBlank { sub.pid }
                    PmChip(
                        text = if (sub.signedIn) "$label · 已登录" else label,
                        bg = if (sub.signedIn) c.greenSoft else c.accentSoft,
                        fg = if (sub.signedIn) c.green else c.accent,
                    )
                }
            }

            if (summary.isNotBlank()) {
                Text(summary, color = c.fg2, fontSize = 13.5.sp, lineHeight = 20.sp)
            }

            // Facts
            val facts = buildList {
                val v = entry?.version?.takeIf { it.isNotBlank() } ?: npm?.version.orEmpty()
                if (v.isNotBlank()) add("版本" to ("v$v" + if (entry != null && PluginMarket.hasUpdate(entry)) " → v${entry.latest}" else ""))
                stat?.users?.takeIf { it > 0 }?.let { add("社区使用" to "${PluginMarket.formatCount(it.toLong())} 人") }
                stat?.likes?.takeIf { it > 0 }?.let { add("社区点赞" to "♥ ${PluginMarket.formatCount(it.toLong())}") }
                npm?.weekly?.takeIf { it > 0 }?.let { add("每周下载" to "${PluginMarket.formatCount(it)} 次") }
                listing?.github?.stars?.takeIf { it > 0 }?.let { add("GitHub 星标" to "★ ${PluginMarket.formatCount(it.toLong())}") }
                npm?.publisher?.takeIf { it.isNotBlank() }?.let { add("发布者" to it) }
                npm?.license?.takeIf { it.isNotBlank() }?.let { add("许可证" to it) }
                npm?.needs?.takeIf { it.isNotBlank() }?.let { add("需要 Magpie" to "≥ $it") }
                if (pkg.isNotBlank()) add("包" to pkg)
            }
            if (facts.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.card2),
                ) {
                    facts.forEachIndexed { i, (k, v) ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(start = 14.dp).height(0.7.dp).background(c.line2))
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(k, color = c.muted, fontSize = 12.5.sp, modifier = Modifier.width(88.dp))
                            Text(
                                v,
                                color = c.fg,
                                fontSize = 12.5.sp,
                                fontFamily = if (k == "包" || k == "版本") MagpieMono else null,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            // Provider boolean switches declared via auth.options
            val subsWithOptions = matchedSubs.filter { it.options.isNotEmpty() }
            if (subsWithOptions.isNotEmpty() && entry?.off != true) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.card2),
                ) {
                    var rowIdx = 0
                    subsWithOptions.forEach { sub ->
                        sub.options.forEach { opt ->
                            if (rowIdx++ > 0) MagpieCardDivider(indentStart = 14.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleProviderOption(sub.pid, opt.key, !opt.on) }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(opt.labelZh(), color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                    val desc = opt.descriptionZh()
                                    if (desc.isNotBlank()) {
                                        Text(desc, color = c.muted, fontSize = 11.5.sp)
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = opt.on,
                                    onCheckedChange = { onToggleProviderOption(sub.pid, opt.key, it) },
                                    colors = magpieSwitchColors(),
                                )
                            }
                        }
                    }
                }
            }

            // MCP Tools bridge block
            if (entry != null && entry.tools.isNotEmpty() && !entry.off) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(c.card2)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Build, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("MCP 工具服务 (${entry.tools.size})", color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        entry.toolsServer?.let { sv ->
                            Switch(
                                checked = sv.on,
                                onCheckedChange = { onToggleTools(sv.plugin, it) },
                                colors = magpieSwitchColors(),
                            )
                        }
                    }
                    entry.tools.take(8).forEach { tool ->
                        Text(
                            text = "• ${tool.mcp.ifBlank { tool.name }}" + if (tool.description.isNotBlank()) " — ${tool.description}" else "",
                            color = c.fg2,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = { copyToClipboard(context, "MCP Tools URL", mcpToolsUrl, "已复制插件 MCP 地址") },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("复制 Streamable HTTP MCP 地址", fontSize = 12.5.sp)
                    }
                }
            }

            CompatibilityNote(tier = tier, bunReady = bunReady)

            if (entry?.error?.isNotBlank() == true) {
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.redSoft).padding(12.dp),
                ) { Text(entry.error, color = c.red, fontSize = 12.sp) }
            }

            // Primary action
            when {
                entry == null && action == PluginAction.NEEDS_FULL -> Unit
                entry == null -> PrimaryButton("安装插件", Icons.Outlined.Download, enabled = !busy, onClick = onInstall)
                PluginMarket.hasUpdate(entry) -> PrimaryButton("更新到 v${entry.latest}", Icons.Outlined.Upgrade, enabled = !busy, onClick = onUpgrade)
                onOpenPage != null && pluginPage != null -> PrimaryButton(
                    label = "打开「${pluginPage.titleZh()}」页面",
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    enabled = !busy,
                    onClick = onOpenPage,
                )
                canSignIn && onManageAccounts != null -> PrimaryButton(
                    label = "打开账号与模型管理",
                    icon = Icons.Outlined.ManageAccounts,
                    enabled = !busy,
                    onClick = onManageAccounts,
                )
                canSignIn -> PrimaryButton(
                    label = if (matchedSubs.isNotEmpty() && matchedSubs.all { it.signedIn }) "管理 / 重新登录订阅账号" else "登录订阅账号",
                    icon = Icons.AutoMirrored.Outlined.Login,
                    enabled = !busy,
                    onClick = onSignIn,
                )
            }

            if (entry != null && canSignIn && onManageAccounts != null) {
                OutlinedButton(
                    onClick = onSignIn,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("添加 / 重新登录账号", fontSize = 13.sp, color = c.fg)
                }
            }

            if (hasOptions) {
                OutlinedButton(
                    onClick = onOpenOptions,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (entry?.options != null) "编辑插件参数 (JSON · 已生效)" else "配置插件参数 (JSON)", fontSize = 13.sp, color = c.fg)
                }
            }

            if (entry != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onToggle(entry.off) },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (entry.off) "启用" else "停用", fontSize = 13.sp, color = c.fg) }
                    if (!PluginMarket.hasUpdate(entry)) {
                        OutlinedButton(
                            onClick = onUpgrade,
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) { Text("检查更新", fontSize = 13.sp, color = c.fg) }
                    }
                    OutlinedButton(
                        onClick = onRemove,
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text("卸载", fontSize = 13.sp, color = c.red) }
                }
            }

            // Collapsible README documentation viewer (`/api/plugins/page`)
            if (pkg.isNotBlank()) {
                OutlinedButton(
                    onClick = { showReadme = !showReadme },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (showReadme) "收起 README 说明文档" else "查看 README 说明文档", fontSize = 12.5.sp, color = c.fg2)
                }
                if (showReadme) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.card2)
                            .padding(14.dp),
                    ) {
                        if (readmeLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(strokeWidth = 1.8.dp, color = c.accent, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("正在加载 README…", color = c.muted, fontSize = 12.sp)
                            }
                        } else {
                            Text(
                                text = readmeText.orEmpty().take(6000),
                                color = c.fg2,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                fontFamily = MagpieMono,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Native Plugin JSON Options Editor (`POST /api/plugins/options`)
// ---------------------------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginOptionsSheet(
    app: MagpieApplication,
    entry: PluginEntryItem,
    displayName: String,
    busy: Boolean,
    onSave: (JsonObject) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val prettyJson = remember {
        kotlinx.serialization.json.Json { prettyPrint = true }
    }
    val initialText = remember(entry.spec, entry.options, entry.optionsExample) {
        val base = entry.options ?: entry.optionsExample ?: JsonObject(emptyMap())
        prettyJson.encodeToString(JsonObject.serializer(), base)
    }
    var draft by remember(initialText) { mutableStateOf(initialText) }
    var parseErr by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.sheet,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("$displayName · 参数配置", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = if (entry.options != null) "修改后将在下一次请求立即生效。" else "当前尚未自定义参数，下方为该插件提供的示例模板。",
                color = c.muted,
                fontSize = 12.5.sp,
            )
            OutlinedTextField(
                value = draft,
                onValueChange = {
                    draft = it
                    parseErr = null
                },
                minLines = 6,
                maxLines = 14,
                textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 12.5.sp, color = c.fg),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            parseErr?.let { err ->
                Text(err, color = c.red, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (entry.options != null) {
                    OutlinedButton(
                        onClick = onClear,
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("恢复默认", color = c.red, fontSize = 13.sp)
                    }
                }
                Button(
                    onClick = {
                        val parsed: JsonElement? = runCatching { app.api.json.parseToJsonElement(draft.ifBlank { "{}" }) }.getOrElse {
                            parseErr = "JSON 格式有误: ${it.message}"
                            return@Button
                        }
                        if (parsed !is JsonObject) {
                            parseErr = "插件参数必须是 JSON 对象 ({ ... })"
                            return@Button
                        }
                        onSave(parsed)
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("保存并生效", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Manual Install (`npm package` or `github:owner/repo`) & Security Hold Confirmation
// ---------------------------------------------------------------------------------------------

@Composable
private fun ManualInstallDialog(
    busy: Boolean,
    onInstall: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var spec by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("手动安装桌面 / 社区插件", color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "支持任意 OpenCode / Magpie npm 插件包名，或 GitHub 仓库（如 github:owner/repo）。",
                    color = c.muted,
                    fontSize = 12.5.sp,
                )
                OutlinedTextField(
                    value = spec,
                    onValueChange = { spec = it },
                    placeholder = { Text("@scope/pkg 或 github:owner/repo", fontSize = 12.5.sp) },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 13.sp, color = c.fg),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onInstall(spec.trim()) },
                enabled = !busy && spec.trim().isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
            ) { Text("安装") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = c.muted) }
        },
    )
}

@Composable
private fun HeldScanDialog(
    held: PluginHeldInfo,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("插件安全检查提示", color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "安装包 ${held.spec} 触发了 ${held.report.findings.size + held.report.more} 项静态安全扫描提醒，请确认来源可信后再继续：",
                    color = c.fg2,
                    fontSize = 12.5.sp,
                )
                held.report.findings.take(6).forEach { f ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.amberSoft)
                            .padding(10.dp),
                    ) {
                        Text(
                            text = "${f.kind} · ${f.file}" + if (f.line > 0) ":${f.line}" else "",
                            color = c.amber,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = MagpieMono,
                        )
                        if (f.text.isNotBlank()) {
                            Text(f.text, color = c.fg2, fontSize = 11.sp, fontFamily = MagpieMono, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("信任并继续安装", color = c.amber, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = c.muted) }
        },
    )
}

@Composable
private fun CompatibilityNote(tier: MobilePluginTier?, bunReady: Boolean) {
    val c = MagpieTheme.colors
    val (bg, fg, text) = when {
        tier == MobilePluginTier.DESKTOP_OR_AGENT -> Triple(
            c.amberSoft, c.amber,
            "桌面 / Agent 系插件：服务桌面窗口或依赖桌面二进制 CLI，本机通常无法直接运行（连接远程电脑模式下可用）。",
        )
        tier == MobilePluginTier.ACCOUNT_AND_PAGE -> Triple(
            c.accentSoft, c.accent,
            "账号与扩展页面插件：在手机端沙箱视图内直接运行，支持多账号配额看板、窗口预热、计费映射与账号池巡检。",
        )
        tier == MobilePluginTier.MIDDLEWARE -> Triple(
            c.greenSoft, c.green,
            "在 Magpie 网关内处理请求、脱敏或暴露 MCP 工具，手机上的所有 Agent 均可共享生效。",
        )
        !bunReady -> Triple(
            c.amberSoft, c.amber,
            "订阅插件需要 Bun 运行时：请安装 Magpie Full 版本后使用。",
        )
        else -> Triple(
            c.accentSoft, c.accent,
            "登录后把订阅账号转为本机 /v1 接口，手机上的 Agent 可直接使用其模型。",
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 11.dp),
    ) {
        Text(text, color = fg, fontSize = 12.5.sp, lineHeight = 18.sp)
    }
}

@Composable
private fun PrimaryButton(label: String, icon: ImageVector, enabled: Boolean, onClick: () -> Unit) {
    val c = MagpieTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
        contentPadding = PaddingValues(vertical = 13.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------------------------------------
// Shared bits
// ---------------------------------------------------------------------------------------------

@Composable
private fun PmCardSurface(
    highlighted: Boolean = false,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .border(
                width = 0.8.dp,
                color = if (highlighted) c.green.copy(alpha = 0.35f) else c.line.copy(alpha = if (c.isDark) 0.7f else 1f),
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) { content() }
}

private fun kindColor(c: MagpieColors, kind: PluginKind): Color = when (kind) {
    PluginKind.PROVIDER -> c.accent
    PluginKind.MIDDLEWARE, PluginKind.HOOK -> c.green
    PluginKind.PRIVACY -> c.quotaFill
    PluginKind.AGENT -> c.amber
    PluginKind.TOOLS -> c.fg2
    PluginKind.PAGE -> c.muted
}

@Composable
private fun KindChip(kind: PluginKind) {
    val c = MagpieTheme.colors
    val color = kindColor(c, kind)
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(color.copy(alpha = if (c.isDark) 0.16f else 0.09f))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(pluginKindGlyph(kind), contentDescription = null, tint = color, modifier = Modifier.size(11.dp))
        Spacer(Modifier.width(3.dp))
        Text(kind.labelZh, color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PmChip(text: String, bg: Color, fg: Color, mono: Boolean = false, radius: Dp = 6.dp) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(radius))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (mono) MagpieMono else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun EmptyPluginsCard(title: String, body: String) {
    val c = MagpieTheme.colors
    MagpieCard(cornerRadius = 20.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MagpieLogoTile(icon = "", size = 48.dp)
            Spacer(Modifier.height(12.dp))
            Text(title, color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(body, color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun SkeletonCards(n: Int) {
    val c = MagpieTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        repeat(n) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.card)
                    .padding(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(c.pill))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.width(120.dp).height(12.dp).clip(CircleShape).background(c.pill))
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.width(80.dp).height(9.dp).clip(CircleShape).background(c.line2))
                    }
                    Box(Modifier.width(54.dp).height(28.dp).clip(CircleShape).background(c.pill))
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(c.line2))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.6f).height(9.dp).clip(CircleShape).background(c.line2))
            }
        }
    }
}
