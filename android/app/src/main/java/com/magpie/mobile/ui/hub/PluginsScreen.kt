package com.magpie.mobile.ui.hub

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.BuiltinPluginItem
import com.magpie.mobile.data.PluginCountStat
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginHeldInfo
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginPageItem
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.plugins.LocalPluginImporter
import com.magpie.mobile.plugins.MobilePluginTier
import com.magpie.mobile.plugins.PluginCardAction
import com.magpie.mobile.plugins.PluginCategoryFilter
import com.magpie.mobile.plugins.PluginFilterPolicy
import com.magpie.mobile.plugins.PluginKind
import com.magpie.mobile.plugins.PluginMarket
import com.magpie.mobile.plugins.PluginQuery
import com.magpie.mobile.plugins.PluginSortMode
import com.magpie.mobile.plugins.PluginSourceFilter
import com.magpie.mobile.plugins.PluginView
import com.magpie.mobile.plugins.PluginWeekPicks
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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

/**
 * Magpie-faithful mobile Plugin Center powered by off-main-thread [com.magpie.mobile.plugins.PluginCatalogStore]:
 * - Consumes pre-indexed snapshots (zero main-thread sorting/filtering on entry).
 * - Paginates large marketplace lists incrementally (40 + 60) with `contentType` recycling.
 * - Supports community registry, GitHub `magpie-plugin` repos, live npm search, leaderboard shelves,
 *   fine-grained categories, 15 built-in Go plugins, JSON options, and MCP tools bridge.
 */
@Composable
fun PluginsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: (() -> Unit)? = null,
    onOpenProvider: ((String) -> Unit)? = null,
    onOpenPluginPage: ((PluginPageItem) -> Unit)? = null,
    pendingOpenSpec: String? = null,
    onPendingOpenSpecConsumed: (() -> Unit)? = null,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val showDesktopOptIn by app.prefs.showDesktopAgentPlugins.collectAsState()
    val autoUpdatePlugins by app.prefs.autoUpdatePlugins.collectAsState()
    val updateState by app.updates.state.collectAsState()
    val index by app.pluginCatalog.index.collectAsState()

    var tab by remember { mutableStateOf(PluginTab.DISCOVER) }
    var filterQuery by remember { mutableStateOf(PluginQuery()) }
    var shownCount by rememberSaveable { mutableIntStateOf(40) }
    var likeBusyPkg by remember { mutableStateOf<String?>(null) }
    var npmSearchHits by remember { mutableStateOf<List<PluginListingItem>>(emptyList()) }
    var npmSearching by remember { mutableStateOf(false) }
    var mirrorBusy by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var busyKey by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var signInTarget by remember { mutableStateOf<SignInTarget?>(null) }
    var detail by remember { mutableStateOf<PluginDetail?>(null) }
    var optionsTarget by remember { mutableStateOf<PluginEntryItem?>(null) }
    var removeTarget by remember { mutableStateOf<PluginEntryItem?>(null) }
    var heldWarning by remember { mutableStateOf<PluginHeldInfo?>(null) }
    var showManualInstall by remember { mutableStateOf(false) }
    var manualInitialSpec by remember { mutableStateOf("") }
    var openingPage by remember { mutableStateOf<PluginPageItem?>(null) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val listState = rememberLazyListState()

    // Reset pagination when query / filter / tab changes
    LaunchedEffect(filterQuery, tab) {
        shownCount = 40
    }

    // Off-main-thread single-pass query over pre-sorted index (120ms debounce while typing)
    val pluginView by produceState<PluginView?>(
        initialValue = if (filterQuery.text.isEmpty()) index?.query(filterQuery) else null,
        index,
        filterQuery,
    ) {
        val idx = index
        if (idx == null) {
            value = null
            return@produceState
        }
        if (filterQuery.text.isNotEmpty()) delay(120)
        value = withContext(Dispatchers.Default) { idx.query(filterQuery) }
    }

    // Incremental pagination: append +60 rows as user nears the bottom of Discover
    LaunchedEffect(listState, tab, pluginView) {
        if (tab != PluginTab.DISCOVER) return@LaunchedEffect
        val total = pluginView?.rows?.size ?: 0
        if (total <= 40) return@LaunchedEffect
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { lastVisible ->
                if (shownCount < total && lastVisible >= shownCount - 8) {
                    shownCount = (shownCount + 60).coerceAtMost(total)
                }
            }
    }

    val installed = index?.installed.orEmpty()
    val allCatalog = index?.allCatalog.orEmpty()
    val visibleBuiltins = index?.visibleBuiltins.orEmpty()
    val weekPicks = index?.weekPicks ?: PluginWeekPicks()
    val counts = index?.counts.orEmpty()
    val totalHiddenCount = index?.totalHiddenCount ?: 0
    val bunReady = if (index?.loaded == true) index!!.bunReady else status.hasBun
    val bunVersion = (index?.bunVersion?.takeIf { it.isNotBlank() } ?: status.bunVersion).ifBlank { "1.5.0" }
    val chinaMirror = index?.chinaMirror ?: app.uiCache.chinaMirror
    val hasLoaded = index?.loaded == true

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

                val plRes = plDef.await()
                val lsRes = lsDef.await()
                val prRes = prDef.await()
                val biRes = biDef.await()
                val pgRes = pgDef.await()

                plRes.onFailure { errorMsg = it.message ?: "读取插件失败" }
                val plResp = plRes.getOrNull()
                if (plResp != null && plResp.error.isNotBlank()) errorMsg = plResp.error
                val lsResp = lsRes.getOrNull()
                if (lsResp != null) listingsStale = lsResp.stale
                val prResp = prRes.getOrNull()
                if (prResp != null) app.catalogSync.applyProvidersSnapshot(prResp)

                app.pluginCatalog.submit { cur ->
                    cur.copy(
                        installed = plResp?.plugins ?: cur.installed,
                        bunReady = plResp?.bun ?: cur.bunReady,
                        bunVersion = plResp?.bunVersion ?: cur.bunVersion,
                        chinaMirror = plResp?.mirror ?: cur.chinaMirror,
                        listings = lsResp?.listings ?: cur.listings,
                        subs = prResp?.plugins ?: cur.subs,
                        builtins = biRes.getOrNull() ?: cur.builtins,
                        pages = pgRes.getOrNull() ?: cur.pages,
                        loaded = true,
                    )
                }
            }
        } finally {
            loading = false
        }

        // Non-blocking background enrichments: counts, stale listings, GitHub repos, npm metadata
        safeSuspendCatching { app.api.getPluginCounts() }
            .onSuccess { res ->
                if (res.plugins.isNotEmpty() || res.liked.isNotEmpty()) {
                    app.pluginCatalog.submit { cur ->
                        cur.copy(
                            counts = if (res.plugins.isNotEmpty()) res.plugins else cur.counts,
                            liked = if (res.liked.isNotEmpty() || cur.liked.isEmpty()) res.liked.toSet() else cur.liked,
                        )
                    }
                }
            }
        if (listingsStale) {
            safeSuspendCatching { app.api.getPluginListings(wait = true) }
                .onSuccess { res ->
                    if (res.listings.isNotEmpty()) {
                        app.pluginCatalog.submit { it.copy(listings = res.listings) }
                    }
                }
        }
        val ghFirst = safeSuspendCatching { app.api.getPluginGithub() }.getOrNull()
        if (ghFirst != null && ghFirst.repos.isNotEmpty()) {
            app.pluginCatalog.submit { it.copy(githubRepos = ghFirst.repos) }
        }
        if (ghFirst?.stale == true) {
            safeSuspendCatching { app.api.getPluginGithub(wait = true) }
                .onSuccess { res ->
                    if (res.repos.isNotEmpty()) {
                        app.pluginCatalog.submit { it.copy(githubRepos = res.repos) }
                    }
                }
        }

        val snap = app.pluginCatalog.snapshotInputs()
        val names = PluginMarket.npmNames(snap.listings, snap.installed)
        if (names.isNotEmpty()) {
            val first = safeSuspendCatching { app.api.getPluginNpm(names) }.getOrNull()
            if (first != null && first.npm.isNotEmpty()) {
                app.pluginCatalog.submit { cur -> cur.copy(npm = cur.npm + first.npm) }
            }
            if (first?.stale == true) {
                safeSuspendCatching { app.api.getPluginNpm(names, wait = true) }
                    .onSuccess { res ->
                        if (res.npm.isNotEmpty()) {
                            app.pluginCatalog.submit { cur -> cur.copy(npm = cur.npm + res.npm) }
                        }
                    }
            }
        }
        if (app.pluginCatalog.snapshotInputs().listings.any { it.icon.isBlank() }) {
            delay(1500)
            safeSuspendCatching { app.api.getPluginListings() }
                .onSuccess { refreshed ->
                    if (refreshed.listings.isNotEmpty()) {
                        app.pluginCatalog.submit { it.copy(listings = refreshed.listings) }
                    }
                }
        }
    }

    // Desktop `awaitNamed`: quietly poll until newly installed plugin finishes warming up in Bun
    val needsNamedPoll = remember(index?.version) {
        val idx = index ?: return@remember false
        idx.installed.any { e ->
            !e.off && e.error.isBlank() && (
                !e.named || (e.providers.isNotEmpty() && idx.subsFor(e).isEmpty())
                )
        }
    }
    LaunchedEffect(gatewayReady, needsNamedPoll, installed.size) {
        if (!gatewayReady || !needsNamedPoll) return@LaunchedEffect
        for (i in 0 until 12) {
            delay(1200)
            val pl = safeSuspendCatching { app.api.getPlugins() }.getOrNull()
            val pr = safeSuspendCatching { app.api.getProviders() }.getOrNull()
            val pg = safeSuspendCatching { app.api.getPluginPages() }.getOrNull()
            if (pl != null || pr != null || pg != null) {
                app.pluginCatalog.submit { cur ->
                    cur.copy(
                        installed = pl?.plugins ?: cur.installed,
                        subs = pr?.plugins ?: cur.subs,
                        pages = pg ?: cur.pages,
                    )
                }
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
    LaunchedEffect(gatewayReady, filterQuery.text, tab) {
        val q = filterQuery.text.trim()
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

    val filteredNpmHits = remember(npmSearchHits, index?.version, showDesktopOptIn, filterQuery.category, filterQuery.source) {
        if (npmSearchHits.isEmpty() || filterQuery.source == PluginSourceFilter.GITHUB) emptyList()
        else {
            val knownMap = index?.listingByPkg.orEmpty()
            PluginFilterPolicy.visibleListings(npmSearchHits, showDesktopOptIn)
                .filter { PluginMarket.packageName(it.`package`).lowercase() !in knownMap }
                .filter { PluginMarket.matchesCategory(it, filterQuery.category) }
                .filter { filterQuery.source == PluginSourceFilter.ALL || PluginMarket.matchesSource(it, filterQuery.source) }
        }
    }

    fun entryFor(listing: PluginListingItem): PluginEntryItem? = index?.entryFor(listing)
    fun listingFor(entry: PluginEntryItem): PluginListingItem? = index?.listingFor(entry)
    fun pageFor(entry: PluginEntryItem): PluginPageItem? = index?.pageFor(entry)
    fun subsFor(entry: PluginEntryItem, listing: PluginListingItem? = listingFor(entry)): List<PluginSubItem> =
        index?.subsFor(entry, listing).orEmpty()
    fun actionFor(listing: PluginListingItem): PluginCardAction =
        index?.actionFor(listing) ?: PluginCardAction.INSTALL
    fun isLiked(pkg: String): Boolean = index?.isLiked(pkg) == true

    fun toggleLike(pkg: String) {
        val norm = PluginMarket.packageName(pkg)
        if (norm.isBlank() || likeBusyPkg != null) return
        val nextOn = !isLiked(norm)
        likeBusyPkg = norm
        scope.launch {
            safeSuspendCatching { app.api.likePlugin(norm, nextOn) }
                .onSuccess { res ->
                    app.pluginCatalog.submit { cur ->
                        val prev = cur.counts[norm] ?: PluginCountStat()
                        cur.copy(
                            liked = res.liked.toSet(),
                            counts = cur.counts + (norm to prev.copy(likes = res.likes)),
                        )
                    }
                    Toast.makeText(context, if (nextOn) "已点赞 ♥" else "已取消点赞", Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    Toast.makeText(context, it.message ?: "点赞失败（需先安装该插件）", Toast.LENGTH_SHORT).show()
                }
            likeBusyPkg = null
        }
    }

    fun canSignIn(entry: PluginEntryItem, listing: PluginListingItem?, subs: List<PluginSubItem>): Boolean {
        if (entry.off) return false
        if (subs.isNotEmpty()) return true
        if (entry.providers.isNotEmpty() || listing?.providers?.isNotEmpty() == true) return true
        val tier = PluginFilterPolicy.classifyInstalled(entry)
        return tier == MobilePluginTier.PROVIDER_PROXY && !entry.inMagpieOnly && !entry.middlewareOnly && !entry.gatewayOnly
    }

    fun runOp(
        key: String,
        op: String,
        spec: String,
        off: Boolean? = null,
        seen: Int? = null,
        value: String? = null,
        options: JsonObject? = null,
        clearOptions: Boolean = false,
        okMsg: String? = null,
    ) {
        val affectsCatalog = op == "add" || op == "remove" || op == "upgrade" || op == "off" || op == "update"
        scope.launch {
            busyKey = key
            safeSuspendCatching {
                app.catalogSync.runPluginMutation(affectsCatalog = affectsCatalog) {
                    app.api.pluginOp(op, spec, off = off, seen = seen, value = value, options = options, clearOptions = clearOptions)
                }
            }.onSuccess { resp ->
                if (resp.held != null) {
                    heldWarning = resp.held
                } else {
                    app.pluginCatalog.submit { cur ->
                        cur.copy(
                            installed = resp.plugins,
                            subs = if (affectsCatalog) app.uiCache.pluginSubs else cur.subs,
                            pages = if (affectsCatalog) app.uiCache.pluginPages else cur.pages,
                        )
                    }
                    if (okMsg != null) Toast.makeText(context, okMsg, Toast.LENGTH_SHORT).show()
                    if (affectsCatalog) refreshTick++
                }
            }.onFailure {
                Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show()
            }
            busyKey = null
        }
    }

    val localPluginPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busyKey = "manual"
            safeSuspendCatching { LocalPluginImporter.stageFromUri(context, uri) }
                .onSuccess { staged ->
                    runOp("manual", "add", staged.specPath, okMsg = "已从本地安装 ${staged.displayName}")
                }
                .onFailure { err ->
                    busyKey = null
                    Toast.makeText(context, "本地导入失败: ${err.message}", Toast.LENGTH_LONG).show()
                }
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
            PluginCardAction.INSTALL -> install(listing)
            PluginCardAction.UPDATE -> entryFor(listing)?.let(::upgrade)
            PluginCardAction.SIGN_IN -> entryFor(listing)?.let { signIn(it, listing) }
            PluginCardAction.OPEN_PAGE -> entryFor(listing)?.let(::pageFor)?.let { openingPage = it }
            PluginCardAction.INSTALLED -> detail = PluginDetail(listing, entryFor(listing))
        }
    }

    val mcpToolsUrl = remember(status.gatewayUrl) {
        "${status.gatewayUrl.trimEnd('/')}/mcp/magpie/tools"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        ScreenHeader(
            title = "插件",
            subtitle = if (bunReady) "Bun $bunVersion 就绪" else "Bun 启动中…",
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
                                        app.pluginCatalog.submit { cur -> cur.copy(chinaMirror = it) }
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
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "seg", contentType = "header") {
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
                item(key = "search", contentType = "header") {
                    PillSearchField(
                        value = filterQuery.text,
                        onValueChange = { filterQuery = filterQuery.copy(text = it) },
                        placeholder = "搜索社区 / GitHub / npm 插件、订阅或工具…",
                    )
                }

                // Fine-grained desktop-aligned category strip (全部 / 订阅 / 中间件 / 隐私 / 工具 / 页面 / Agent)
                item(key = "cat-strip", contentType = "header") {
                    val catCounts = pluginView?.categoryCounts
                    val cats = remember(showDesktopOptIn, catCounts) {
                        PluginCategoryFilter.entries.filter { cat ->
                            cat != PluginCategoryFilter.AGENT || showDesktopOptIn || ((catCounts?.getOrNull(cat.ordinal) ?: 0) > 0)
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
                            val selected = filterQuery.category == cat
                            val cnt = catCounts?.getOrNull(cat.ordinal) ?: 0
                            Row(
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) c.primaryBtn else c.card)
                                    .border(
                                        width = 0.75.dp,
                                        color = if (selected) c.primaryBtn else c.line,
                                        shape = CircleShape,
                                    )
                                    .clickable { filterQuery = filterQuery.copy(category = cat) }
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                cat.kind?.let { k ->
                                    Icon(
                                        imageVector = pluginKindGlyph(k),
                                        contentDescription = null,
                                        tint = if (selected) c.onPrimaryBtn else kindColor(c, k),
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    text = cat.labelZh,
                                    color = if (selected) c.onPrimaryBtn else c.fg,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                                if (cnt > 0) {
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = cnt.toString(),
                                        color = if (selected) c.onPrimaryBtn.copy(alpha = 0.76f) else c.muted,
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
                item(key = "filter-sort-strip", contentType = "header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PluginSourceFilter.entries.forEach { src ->
                            val sel = filterQuery.source == src
                            FlatFilterPill(
                                label = src.labelZh,
                                selected = sel,
                                accentTint = true,
                                onClick = { filterQuery = filterQuery.copy(source = src) },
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
                            val sel = filterQuery.sort == mode
                            FlatFilterPill(
                                label = mode.labelZh,
                                selected = sel,
                                accentTint = false,
                                onClick = { filterQuery = filterQuery.copy(sort = mode) },
                            )
                        }
                        FlatFilterPill(
                            label = "仅未装",
                            selected = filterQuery.onlyUninstalled,
                            accentTint = true,
                            onClick = { filterQuery = filterQuery.copy(onlyUninstalled = !filterQuery.onlyUninstalled) },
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
                                body = "在「发现」的「订阅」「中间件」「工具」等分类中安装所需插件，或点击右上角 + 输入 npm 包名 / GitHub 仓库。",
                            )
                        }
                    } else {
                        item(key = "installed-update-bar", contentType = "header") {
                            PluginAutoUpdateBanner(
                                autoUpdateOn = autoUpdatePlugins,
                                checking = updateState.pluginChecking,
                                updatingAll = updateState.pluginUpdatingAll,
                                done = updateState.pluginUpdateDone,
                                total = updateState.pluginUpdateTotal,
                                pendingCount = updateState.pendingPluginCount,
                                recentUpdatedCount = updateState.recentAutoUpdated.size,
                                enabled = gatewayReady,
                                onToggleAuto = { nextOn ->
                                    app.prefs.setAutoUpdatePlugins(nextOn)
                                    Toast.makeText(
                                        context,
                                        if (nextOn) "已开启插件自动更新" else "已关闭插件自动更新",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    if (nextOn && gatewayReady) {
                                        scope.launch { app.updates.syncPluginUpdatesFromGateway(triggerCheckIfStale = false) }
                                    }
                                },
                                onCheckNow = {
                                    scope.launch {
                                        app.updates.checkPluginUpdatesNow(autoApplyIfEnabled = autoUpdatePlugins)
                                            .onSuccess { n ->
                                                val msg = when {
                                                    n == 0 -> "所有已装插件均为最新版"
                                                    autoUpdatePlugins -> "发现 $n 个更新，已自动升级"
                                                    else -> "发现 $n 个插件有新版本"
                                                }
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                refreshTick++
                                            }
                                            .onFailure { Toast.makeText(context, "检查更新失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                                onUpdateAll = {
                                    scope.launch {
                                        app.updates.updateAllPluginsNow(silent = false)
                                            .onSuccess { n ->
                                                Toast.makeText(context, "已完成 $n 个插件更新", Toast.LENGTH_SHORT).show()
                                                refreshTick++
                                            }
                                            .onFailure { Toast.makeText(context, "批量更新失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                            )
                        }
                        items(installed, key = { "e:" + it.spec }, contentType = { "installed" }) { e ->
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
                    val view = pluginView
                    if (view == null) {
                        item(key = "discover-skel", contentType = "skeleton") { SkeletonCards(3) }
                    } else {
                        view.spotlight?.let { spot ->
                            item(key = "discover-spotlight", contentType = "spotlight") {
                                TodayPickSpotlightCard(
                                    listing = spot.listing,
                                    entry = spot.entry,
                                    stat = spot.stat,
                                    action = spot.action,
                                    busy = busyKey != null && (busyKey == spot.listing.`package` || busyKey == spot.entry?.spec),
                                    onAction = { onAction(spot.listing) },
                                    onOpen = { detail = PluginDetail(spot.listing, spot.entry) },
                                    onOpenRanking = { tab = PluginTab.RANKING },
                                )
                            }
                        }

                        if (view.rows.isEmpty() && filteredNpmHits.isEmpty() && !npmSearching) {
                            item(key = "empty-discover") {
                                if ((loading || !hasLoaded) && allCatalog.isEmpty()) SkeletonCards(3)
                                else EmptyPluginsCard(
                                    title = if (filterQuery.text.isBlank()) "当前分类暂无插件" else "没有匹配的插件",
                                    body = "尝试切换分类、来源筛选，或点击右上角 + 直接安装 npm / GitHub 插件。",
                                )
                            }
                        } else {
                            val pageRows = if (view.rows.size <= shownCount) view.rows else view.rows.subList(0, shownCount)
                            items(pageRows, key = { it.key }, contentType = { "listing" }) { row ->
                                PluginListingCard(
                                    listing = row.listing,
                                    entry = row.entry,
                                    stat = row.stat,
                                    liked = row.liked,
                                    action = row.action,
                                    busy = busyKey != null && (busyKey == row.listing.`package` || busyKey == row.entry?.spec),
                                    desktopOnly = row.desktopOnly,
                                    desktopReason = row.desktopReason,
                                    onAction = { onAction(row.listing) },
                                    onOpen = { detail = PluginDetail(row.listing, row.entry) },
                                )
                            }
                            if (view.rows.size > shownCount) {
                                item(key = "load-more", contentType = "footer") {
                                    Text(
                                        text = "已加载 $shownCount / ${view.rows.size} 个插件，继续滑动加载更多…",
                                        color = c.faint,
                                        fontSize = 11.5.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Live npm search section (ported from desktop plugins.js `On npm`)
                    if (filterQuery.text.trim().length >= 2) {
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
                            items(filteredNpmHits, key = { "npm:" + it.`package` }, contentType = { "listing" }) { hit ->
                                val e = entryFor(hit)
                                PluginListingCard(
                                    listing = hit,
                                    entry = e,
                                    stat = PluginMarket.countFor(hit, counts),
                                    liked = isLiked(hit.`package`),
                                    action = actionFor(hit),
                                    busy = busyKey != null && (busyKey == hit.`package` || busyKey == e?.spec),
                                    desktopOnly = PluginFilterPolicy.desktopReason(hit) != null,
                                    desktopReason = PluginFilterPolicy.desktopReason(hit),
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
                                                app.pluginCatalog.submit { cur -> cur.copy(builtins = it) }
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
            onToggleAutoUpdate = { nextAuto ->
                liveEntry?.let {
                    runOp(
                        key = it.spec,
                        op = "autoupdate",
                        spec = it.spec,
                        value = if (nextAuto) "on" else "off",
                        okMsg = if (nextAuto) "已为该插件开启自动更新" else "已为该插件关闭自动更新",
                    )
                }
            },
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
                        app.pluginCatalog.submit { cur -> cur.copy(subs = resp.plugins) }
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
            initialSpec = manualInitialSpec,
            busy = busyKey == "manual",
            onInstall = { specInput ->
                showManualInstall = false
                manualInitialSpec = ""
                runOp("manual", "add", specInput, okMsg = "已安装 $specInput")
            },
            onPickLocal = {
                showManualInstall = false
                manualInitialSpec = ""
                localPluginPicker.launch(arrayOf("*/*"))
            },
            onDismiss = {
                showManualInstall = false
                manualInitialSpec = ""
            },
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
            containerColor = c.sheet,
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

    LaunchedEffect(pendingOpenSpec, index) {
        val target = pendingOpenSpec?.trim().orEmpty()
        val idx = index
        if (target.isEmpty() || idx == null) return@LaunchedEffect
        val norm = PluginMarket.packageName(target).lowercase()
        val gh = PluginMarket.ghRepo(target)
        val hitListing = idx.listingByPkg[norm]
            ?: (if (gh.isNotEmpty()) idx.listingByPkg["gh:$gh"] else null)
            ?: idx.rows.firstOrNull {
                it.pkgNorm == norm || it.listing.`package`.equals(target, ignoreCase = true)
            }?.listing
        val hitEntry = idx.installedByPkg[norm]
            ?: (if (gh.isNotEmpty()) idx.installedByPkg["gh:$gh"] else null)
            ?: hitListing?.let { idx.entryFor(it) }
        if (hitListing != null || hitEntry != null) {
            detail = PluginDetail(listing = hitListing, entry = hitEntry)
        } else {
            manualInitialSpec = target
            showManualInstall = true
        }
        onPendingOpenSpecConsumed?.invoke()
    }

    openingPage?.let { pg ->
        if (onOpenPluginPage != null) {
            LaunchedEffect(pg) {
                onOpenPluginPage(pg)
                openingPage = null
            }
        } else {
            PluginPageHostOverlay(
                app = app,
                page = pg,
                onDismiss = { openingPage = null },
            )
        }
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
    action: PluginCardAction,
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
    action: PluginCardAction,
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
    actionFor: (PluginListingItem) -> PluginCardAction,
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
    action: PluginCardAction,
    busy: Boolean,
    desktopOnly: Boolean,
    desktopReason: String? = null,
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
            if (desktopOnly) PmChip(desktopReason ?: "桌面", bg = c.pill, fg = c.muted)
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
private fun ActionPill(action: PluginCardAction, busy: Boolean, onClick: () -> Unit) {
    val c = MagpieTheme.colors
    val (label, bg, fg) = when (action) {
        PluginCardAction.INSTALL -> Triple("安装", c.primaryBtn, c.onPrimaryBtn)
        PluginCardAction.SIGN_IN -> Triple("登录", c.accent, c.accentFg)
        PluginCardAction.OPEN_PAGE -> Triple("打开", c.accent, c.accentFg)
        PluginCardAction.UPDATE -> Triple("更新", c.accent, c.accentFg)
        PluginCardAction.INSTALLED -> Triple("已装", c.greenSoft, c.green)
    }
    val icon: ImageVector = when (action) {
        PluginCardAction.INSTALL -> Icons.Outlined.Download
        PluginCardAction.SIGN_IN -> Icons.AutoMirrored.Outlined.Login
        PluginCardAction.OPEN_PAGE -> Icons.AutoMirrored.Outlined.OpenInNew
        PluginCardAction.UPDATE -> Icons.Outlined.Upgrade
        PluginCardAction.INSTALLED -> Icons.Outlined.Check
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
        } else {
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
            if (entry.spec.startsWith("/") || entry.spec.startsWith("file://")) {
                PmChip("本地", bg = c.pill, fg = c.fg2)
            }
            if (update) PmChip("v${entry.version} → v${entry.latest}", bg = c.accentSoft, fg = c.accent, mono = true)
            else if (entry.autoUpdated != null && entry.autoUpdated.to == entry.version && entry.version.isNotBlank()) {
                PmChip("已自动更新 v${entry.autoUpdated.to}", bg = c.greenSoft, fg = c.green, mono = true)
            }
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
            val isLocalPlugin = entry.spec.startsWith("/") || entry.spec.startsWith("file://")
            if (!isLocalPlugin) {
                SmallAction(
                    Icons.Outlined.Upgrade,
                    if (update) "更新" else "检查更新",
                    if (update) c.accent else c.fg2,
                    enabled = !busy,
                    onClick = onUpgrade,
                )
            }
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
    action: PluginCardAction?,
    bunReady: Boolean,
    busy: Boolean,
    onToggleLike: () -> Unit,
    onInstall: () -> Unit,
    onUpgrade: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onToggleAutoUpdate: (Boolean) -> Unit,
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
                if (tier == MobilePluginTier.DESKTOP_OR_AGENT) {
                    val reason = listing?.let { PluginFilterPolicy.desktopReason(it) }
                        ?: entry?.let { PluginFilterPolicy.desktopReason(it) }
                        ?: "桌面"
                    PmChip(reason, bg = c.pill, fg = c.muted)
                }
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
                val isLocalPath = entry.spec.startsWith("/") || entry.spec.startsWith("file://")
                if (!isLocalPath && !entry.pinned) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.card2)
                            .clickable(enabled = !busy) { onToggleAutoUpdate(!entry.autoWanted) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("自动更新此插件", color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (entry.autoWanted) "内核将定期检查并静默升级到最新版本" else "发现新版本时仅提示，等待手动更新",
                                color = c.muted,
                                fontSize = 11.5.sp,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = entry.autoWanted,
                            onCheckedChange = { onToggleAutoUpdate(it) },
                            enabled = !busy,
                            colors = magpieSwitchColors(),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { onToggle(entry.off) },
                        enabled = !busy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                    ) { Text(if (entry.off) "启用" else "停用", fontSize = 13.sp, color = c.fg) }
                    if (!isLocalPath && !PluginMarket.hasUpdate(entry)) {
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
private fun PluginAutoUpdateBanner(
    autoUpdateOn: Boolean,
    checking: Boolean,
    updatingAll: Boolean,
    done: Int,
    total: Int,
    pendingCount: Int,
    recentUpdatedCount: Int,
    enabled: Boolean,
    onToggleAuto: (Boolean) -> Unit,
    onCheckNow: () -> Unit,
    onUpdateAll: () -> Unit,
) {
    val c = MagpieTheme.colors
    MagpieCard(cornerRadius = 18.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            updatingAll -> "正在批量更新插件…"
                            pendingCount > 0 -> "有 $pendingCount 个插件可更新"
                            else -> "自动更新插件"
                        },
                        color = if (pendingCount > 0) c.accent else c.fg,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = when {
                            updatingAll && total > 0 -> "进度 $done / $total"
                            checking -> "正在检查最新插件版本…"
                            autoUpdateOn && recentUpdatedCount > 0 -> "已开启 · 近期自动升级 $recentUpdatedCount 次"
                            autoUpdateOn -> "内核定时静默升级"
                            else -> "当前为手动更新"
                        },
                        color = c.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.width(8.dp))
                val actionBg = if (pendingCount > 0) c.primaryBtn else c.pill
                val actionFg = if (pendingCount > 0) c.onPrimaryBtn else c.fg2
                Row(
                    modifier = Modifier
                        .height(30.dp)
                        .clip(CircleShape)
                        .background(actionBg)
                        .clickable(enabled = enabled && !checking && !updatingAll) {
                            if (pendingCount > 0) onUpdateAll() else onCheckNow()
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (checking || updatingAll) {
                        CircularProgressIndicator(strokeWidth = 1.8.dp, color = if (pendingCount > 0) c.onPrimaryBtn else c.accent, modifier = Modifier.size(12.dp))
                    } else {
                        Icon(
                            imageVector = if (pendingCount > 0) Icons.Outlined.Upgrade else Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = actionFg,
                            modifier = Modifier.size(13.5.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (pendingCount > 0) "更新 $pendingCount" else "检查",
                            color = actionFg,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = autoUpdateOn,
                    onCheckedChange = onToggleAuto,
                    enabled = enabled && !updatingAll,
                    colors = magpieSwitchColors(),
                )
            }
            if (updatingAll && total > 0) {
                LinearProgressIndicator(
                    progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    color = c.accent,
                    trackColor = c.pill,
                    modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape),
                )
            }
        }
    }
}

@Composable
private fun ManualInstallDialog(
    initialSpec: String = "",
    busy: Boolean,
    onInstall: (String) -> Unit,
    onPickLocal: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var spec by remember(initialSpec) { mutableStateOf(initialSpec) }
    val canInstall = !busy && spec.trim().isNotEmpty()
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = c.sheet,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("安装插件", color = c.fg, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "输入 npm 包名或 github:owner/repo，或本地导入",
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.card2)
                        .border(0.75.dp, c.line, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (spec.isEmpty()) {
                        Text(
                            text = "@scope/pkg 或 github:owner/repo",
                            color = c.muted,
                            fontSize = 12.5.sp,
                            fontFamily = MagpieMono,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicTextField(
                        value = spec,
                        onValueChange = { spec = it },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 12.5.sp, color = c.fg),
                        cursorBrush = SolidColor(c.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.pill)
                        .clickable(enabled = !busy, onClick = onPickLocal),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.InsertDriveFile,
                        contentDescription = null,
                        tint = c.fg,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("从本地安装", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp),
                    ) { Text("取消", color = c.muted, fontSize = 13.sp) }
                    Spacer(Modifier.width(4.dp))
                    Button(
                        onClick = { onInstall(spec.trim()) },
                        enabled = canInstall,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp),
                    ) { Text("安装", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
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
        containerColor = c.sheet,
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
            "Bun 运行时正在启动，稍候即可安装与登录订阅插件。",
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
