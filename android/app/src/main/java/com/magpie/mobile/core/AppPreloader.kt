package com.magpie.mobile.core

import android.util.Log
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.ImageRequest
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.agents.MobileAgentCatalog
import com.magpie.mobile.ui.icons.MagpieIconResolver
import com.magpie.mobile.ui.icons.MagpieIconSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger

data class PreloadState(
    val progress: Float = 0f,
    val ready: Boolean = false,
    val label: String = "正在唤醒网关…",
)

/**
 * Full-app startup preloader that runs in parallel while the launch entrance animation plays:
 * 1. Immediately detects mobile Agents and decodes installed launcher icons off the main thread.
 * 2. As soon as the embedded Go gateway becomes [DaemonPhase.RUNNING], fires parallel loopback
 *    fetches for every screen (Agents, Providers, Routing, Insights/Usage/Quotas, Plugins,
 *    Masking, Gateway/CallerKeys, Settings/DavSync) and warms Coil's icon cache.
 *
 * Result: switching to any tab or sub-page hydrates on Frame 1 with zero loading flash or stall.
 */
class AppPreloader(
    private val app: MagpieApplication,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(PreloadState())
    val state: StateFlow<PreloadState> = _state.asStateFlow()

    private val _preloadVersion = MutableStateFlow(0L)
    val preloadVersion: StateFlow<Long> = _preloadVersion.asStateFlow()

    @Volatile
    private var started = false

    @Volatile
    private var lastWarmedEpoch: Long = -1L

    @Volatile
    var lastPreloadedAtMillis: Long = 0L
        private set

    fun isFresh(windowMs: Long = 12_000L): Boolean {
        val ts = lastPreloadedAtMillis
        return ts > 0L && (System.currentTimeMillis() - ts) in 0L..windowMs
    }

    fun start() {
        if (started) return
        started = true

        // Wave 0: Pure-local work before gateway is even up (zero UI-thread PackageManager stalls).
        scope.launch {
            warmLocalAssets()
        }

        // Observe daemon readiness and run full loopback preload immediately on each fresh boot.
        scope.launch {
            app.daemon.status.collect { st ->
                if (st.phase == DaemonPhase.RUNNING) {
                    val epoch = if (st.isRemote) 1L else st.startedAtMillis.coerceAtLeast(1L)
                    if (epoch != lastWarmedEpoch) {
                        lastWarmedEpoch = epoch
                        runGatewayPreload()
                    }
                }
            }
        }
    }

    private fun warmLocalAssets() {
        runCatching {
            val detected = MobileAgentCatalog.detect(app)
            app.uiCache.detectedAgents = detected
            val pm = app.packageManager
            detected.forEach { item ->
                val pkg = item.installedPackage
                if (!pkg.isNullOrBlank() && !app.uiCache.agentLauncherBitmaps.containsKey(pkg)) {
                    runCatching {
                        val bmp = pm.getApplicationIcon(pkg).toBitmap(width = 160, height = 160)
                        app.uiCache.agentLauncherBitmaps[pkg] = bmp
                    }
                }
            }
            if (!_state.value.ready) {
                _state.value = _state.value.copy(
                    progress = maxOf(_state.value.progress, 0.22f),
                    label = "正在预加载工作区…",
                )
            }
        }.onFailure {
            Log.w(TAG, "Local asset warm-up skipped: ${it.message}")
        }
    }

    private suspend fun runGatewayPreload() {
        val t0 = System.currentTimeMillis()
        val cache = app.uiCache
        val totalTasks = 8
        val completed = AtomicInteger(0)

        fun stepDone() {
            val done = completed.incrementAndGet()
            val frac = (0.25f + 0.72f * (done.toFloat() / totalTasks)).coerceIn(0.25f, 0.97f)
            _state.value = _state.value.copy(
                progress = maxOf(_state.value.progress, frac),
                label = if (done >= totalTasks) "工作区已就绪" else "正在预加载全部页面…",
            )
        }

        // Wave 1 (Critical, pure loopback): Hydrates all primary tabs, sub-pages & active icons in <1s.
        // Any endpoint that may touch upstream networks or cold-boot Bun (quotas, listings, npm)
        // runs strictly in Wave 2 so it can never stall entrance dismissal or icon caching.
        supervisorScope {
            val providersAndGroupsJob = async {
                val provDef = async { safeSuspendCatching { app.api.getProviders() }.getOrNull() }
                val groupsDef = async { safeSuspendCatching { app.api.getGroups() }.getOrNull() }
                val provResp = provDef.await()
                val groupsResp = groupsDef.await()
                if (groupsResp != null) {
                    cache.routingGroups = groupsResp.groups
                    cache.groupModelRefs = groupsResp.models
                    cache.groupCount = groupsResp.groups.size
                    cache.routingLoaded = true
                }
                if (provResp != null) {
                    app.catalogSync.applyProvidersSnapshot(provResp, groupsResp?.groups)
                    // Immediately pre-decode active provider icons into Coil memory cache
                    withTimeoutOrNull(500L) { prefetchCriticalIcons() }
                }
                stepDone()
            }
            val traceJob = async {
                safeSuspendCatching { app.api.getTrace(0) }.onSuccess { trace ->
                    cache.routes = trace.routes
                    cache.traceTotals = trace.totals
                    cache.routingLoaded = true
                    cache.recentAgents = trace.routes.mapNotNull { r ->
                        val hint = (r.callerKeyName + " " + r.agent + " " + r.clientName).lowercase()
                        MobileAgentCatalog.all.firstOrNull { spec -> hint.contains(spec.id) }?.id
                    }.toSet()
                    cache.agentsLoaded = true
                }
                stepDone()
            }
            val settingsJob = async {
                safeSuspendCatching { app.api.getSettings() }.onSuccess { st ->
                    cache.settingsSummary = st
                    cache.currency = st.currency
                    cache.maskingOff = st.maskingOff
                }
                stepDone()
            }
            val callerKeysJob = async {
                safeSuspendCatching { app.api.getCallerKeys() }.onSuccess { ck ->
                    cache.callerKeys = ck.keys
                }
                stepDone()
            }
            val usageJob = async {
                val u30 = async { safeSuspendCatching { app.api.getUsage("30d") }.getOrNull() }
                val u7 = async { safeSuspendCatching { app.api.getUsage("7d") }.getOrNull() }
                val map = cache.usageByPeriod.toMutableMap()
                u30.await()?.let { map["30d"] = it }
                u7.await()?.let { map["7d"] = it }
                if (map.isNotEmpty()) {
                    cache.usageByPeriod = map
                    cache.usageLoaded = true
                }
                stepDone()
            }
            val pluginsFastJob = async {
                withTimeoutOrNull(900L) {
                    val plDef = async { safeSuspendCatching { app.api.getPlugins() }.getOrNull() }
                    val biDef = async { safeSuspendCatching { app.api.getBuiltinPlugins() }.getOrNull() }
                    val pgDef = async { safeSuspendCatching { app.api.getPluginPages() }.getOrNull() }
                    plDef.await()?.let { pr ->
                        cache.installedPlugins = pr.plugins
                        cache.bunReady = pr.bun
                        cache.bunVersion = pr.bunVersion
                        cache.chinaMirror = pr.mirror
                        cache.pluginsLoaded = true
                    }
                    biDef.await()?.let { cache.builtinPlugins = it }
                    pgDef.await()?.let { cache.pluginPages = it }
                }
                stepDone()
            }
            val maskingJob = async {
                safeSuspendCatching { app.api.getMaskingSummary(7) }.onSuccess { ms ->
                    cache.maskingSummary = ms
                    cache.maskingLoaded = true
                }
                stepDone()
            }
            val davSyncJob = async {
                safeSuspendCatching { app.api.getDavSync() }.onSuccess { ds ->
                    cache.davSync = ds
                }
                stepDone()
            }

            awaitAll(
                providersAndGroupsJob,
                traceJob,
                settingsJob,
                callerKeysJob,
                usageJob,
                pluginsFastJob,
                maskingJob,
                davSyncJob,
            )
        }

        lastPreloadedAtMillis = System.currentTimeMillis()
        _state.value = PreloadState(progress = 1f, ready = true, label = "工作区已就绪")
        _preloadVersion.value = _preloadVersion.value + 1L
        Log.d(TAG, "Wave 1 full preload + critical icons completed in ${lastPreloadedAtMillis - t0}ms")

        // Wave 2 (Background): Non-blocking warm-up for quotas, secondary usage periods, plugin marketplace & full icon cache.
        scope.launch {
            supervisorScope {
                launch {
                    safeSuspendCatching { app.api.getQuotas(asked = false) }.onSuccess { list ->
                        cache.quotas = list
                        cache.quotasLoaded = true
                        _preloadVersion.value = _preloadVersion.value + 1L
                    }
                }
                launch {
                    if (!cache.pluginsLoaded) {
                        val pl = safeSuspendCatching { app.api.getPlugins() }.getOrNull()
                        val bi = safeSuspendCatching { app.api.getBuiltinPlugins() }.getOrNull()
                        val pg = safeSuspendCatching { app.api.getPluginPages() }.getOrNull()
                        pl?.let { pr ->
                            cache.installedPlugins = pr.plugins
                            cache.bunReady = pr.bun
                            cache.bunVersion = pr.bunVersion
                            cache.chinaMirror = pr.mirror
                            cache.pluginsLoaded = true
                        }
                        bi?.let { cache.builtinPlugins = it }
                        pg?.let { cache.pluginPages = it }
                        _preloadVersion.value = _preloadVersion.value + 1L
                    }
                }
                launch {
                    val today = safeSuspendCatching { app.api.getUsage("today") }.getOrNull()
                    val all = safeSuspendCatching { app.api.getUsage("all") }.getOrNull()
                    if (today != null || all != null) {
                        val map = cache.usageByPeriod.toMutableMap()
                        today?.let { map["today"] = it }
                        all?.let { map["all"] = it }
                        cache.usageByPeriod = map
                    }
                }
                launch {
                    safeSuspendCatching { app.api.getPluginListings(wait = false) }.onSuccess { res ->
                        if (res.listings.isNotEmpty()) cache.pluginListings = res.listings
                    }
                }
                launch {
                    safeSuspendCatching { app.api.getPluginGithub(wait = false) }.onSuccess { res ->
                        if (res.repos.isNotEmpty()) cache.githubRepos = res.repos
                    }
                }
                launch {
                    safeSuspendCatching { app.api.getPluginCounts() }.onSuccess { res ->
                        if (res.plugins.isNotEmpty()) cache.pluginCounts = res.plugins
                        if (res.liked.isNotEmpty()) cache.likedPlugins = res.liked.toSet()
                        if (res.plugins.isNotEmpty() || res.liked.isNotEmpty()) {
                            _preloadVersion.value = _preloadVersion.value + 1L
                        }
                    }
                }
                launch {
                    prefetchIcons()
                }
            }
        }
    }

    private suspend fun prefetchCriticalIcons() {
        runCatching {
            val base = app.api.webBaseUrl()
            if (base.isBlank()) return
            val loader = Coil.imageLoader(app)
            val urls = buildSet {
                fun addIcon(icon: String?) {
                    val src = MagpieIconResolver.resolve(icon, base)
                    if (src is MagpieIconSource.Remote) add(src.url)
                }
                app.uiCache.providers.forEach { p ->
                    addIcon(p.icon)
                    addIcon(p.account?.agentIcon)
                }
                app.uiCache.installedPlugins.forEach { pl ->
                    addIcon(pl.icon)
                }
            }
            if (urls.isEmpty()) return
            supervisorScope {
                urls.take(24).map { url ->
                    async {
                        runCatching {
                            loader.execute(
                                ImageRequest.Builder(app)
                                    .data(url)
                                    .memoryCacheKey(url)
                                    .diskCacheKey(url)
                                    .size(128)
                                    .build(),
                            )
                        }
                    }
                }.awaitAll()
            }
        }
    }

    private fun prefetchIcons() {
        runCatching {
            val base = app.api.webBaseUrl()
            if (base.isBlank()) return
            val loader = Coil.imageLoader(app)
            val urls = buildSet {
                fun addIcon(icon: String?) {
                    val src = MagpieIconResolver.resolve(icon, base)
                    if (src is MagpieIconSource.Remote) add(src.url)
                }
                app.uiCache.providers.forEach { p ->
                    addIcon(p.icon)
                    addIcon(p.account?.agentIcon)
                }
                app.uiCache.presets.take(24).forEach { pr ->
                    addIcon(pr.icon)
                }
                app.uiCache.installedPlugins.forEach { pl ->
                    addIcon(pl.icon)
                }
                app.uiCache.pluginListings.take(20).forEach { l ->
                    addIcon(l.icon)
                }
            }
            urls.take(48).forEach { url ->
                loader.enqueue(
                    ImageRequest.Builder(app)
                        .data(url)
                        .memoryCacheKey(url)
                        .diskCacheKey(url)
                        .size(128)
                        .build(),
                )
            }
        }
    }

    companion object {
        private const val TAG = "AppPreloader"
    }
}
