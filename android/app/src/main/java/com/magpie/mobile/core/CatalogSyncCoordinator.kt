package com.magpie.mobile.core

import android.util.Log
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.agents.MobileAgentAutoConnector
import com.magpie.mobile.agents.MobileAgentCatalog
import com.magpie.mobile.data.GroupsResponse
import com.magpie.mobile.data.PluginsResponse
import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.data.ProvidersResponse
import com.magpie.mobile.data.RoutingGroupItem
import com.magpie.mobile.ui.components.ModelPickOption
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Pure JVM-testable reconciliation math for Magpie Mobile's exposed model catalog,
 * per-agent bound default models, and SAF auto-sync change detection.
 */
object CatalogReconcileMath {
    data class CatalogSnapshot(
        val options: List<ModelPickOption>,
        val exposedModelIds: List<String>,
        val servedCount: Int,
    )

    /**
     * Builds the exact currently-served model list from live providers and routing groups:
     * excludes switched-off providers (`off`), `noModels` providers, `unlisted` providers,
     * disabled routing groups, and unticked/disabled individual models.
     */
    fun buildCatalog(
        providers: List<ProviderItem>,
        groups: List<RoutingGroupItem>,
        gatewayModelCount: Int? = null,
    ): CatalogSnapshot {
        val opts = mutableListOf<ModelPickOption>()
        val exposed = mutableListOf<String>()

        groups.filter { !it.disabled }.forEach { g ->
            val ref = g.ref.ifBlank { "group/${g.id}" }
            opts += ModelPickOption(
                id = ref,
                label = g.name.ifBlank { g.id },
                group = "路由组",
                note = g.routing,
            )
        }

        providers.filter { !it.off && !it.noModels && !it.unlisted }.forEach { p ->
            p.models.filter { it.on && !it.disabled }.forEach { m ->
                val fullId = "${p.id}/${m.id}"
                exposed += fullId
                opts += ModelPickOption(
                    id = fullId,
                    label = m.name.ifBlank { m.id },
                    group = p.label,
                    isFree = m.free || m.zero,
                )
            }
        }

        val count = when {
            exposed.isEmpty() && opts.isEmpty() -> 0
            gatewayModelCount != null && gatewayModelCount > 0 -> gatewayModelCount
            else -> exposed.size
        }
        return CatalogSnapshot(options = opts, exposedModelIds = exposed, servedCount = count)
    }

    /**
     * Checks whether an agent's currently bound default model is still valid in [validIds].
     * Returns `null` if no update is required (blank, still exposed, or the corresponding
     * catalog source has not finished loading yet), otherwise returns the replacement model ID
     * (first exposed model/group, or `""` to clear the stale binding).
     */
    fun reconcileAgentModel(
        currentModel: String,
        validIds: Set<String>,
        fallbackModel: String,
        providersLoaded: Boolean = true,
        groupsLoaded: Boolean = true,
    ): String? {
        val trimmed = currentModel.trim()
        if (trimmed.isEmpty() || trimmed in validIds) return null
        val isGroup = trimmed.startsWith("group/")
        if (isGroup && !groupsLoaded) return null
        if (!isGroup && !providersLoaded) return null
        return fallbackModel.trim()
    }

    /**
     * Stable signature for detecting real exposed-catalog changes before rewriting static
     * SAF-bound external agent configs (BotDrop / Termux).
     */
    fun exposedSignature(exposedModelIds: List<String>, gatewayUrl: String): String =
        gatewayUrl.trimEnd('/') + "|" + exposedModelIds.joinToString(",")
}

/**
 * Application-scoped mutation & catalog synchronization coordinator.
 *
 * Solves four real failure modes on mobile:
 * 1. Provider/plugin/group writes run on [mutationScope] instead of a Compose screen's
 *    `rememberCoroutineScope()`, so navigating back or switching tabs mid-request never
 *    aborts an in-flight toggle/save or skips updating [MagpieApplication.uiCache].
 * 2. Every mutation atomically refreshes `uiCache.providers`, `uiCache.modelOptions`,
 *    `uiCache.servedModels`, and bumps [catalogVersion] so every screen reflects closed
 *    providers immediately without restarting the app.
 * 3. Reconciles any agent `selectedModel` and gateway caller-key `default` alias that still
 *    pointed at a closed/deleted provider.
 * 4. Debounced silent background re-sync for SAF-bound static-config mobile agents
 *    (BotDrop `~/.openclaw/openclaw.json`, Termux CLI configs) when exposed models change.
 */
class CatalogSyncCoordinator(
    private val app: MagpieApplication,
) {
    val mutationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _catalogVersion = MutableStateFlow(0L)
    val catalogVersion: StateFlow<Long> = _catalogVersion.asStateFlow()

    private val reconcileLock = Any()
    private var reconcileJob: Job? = null

    @Volatile
    private var lastSafSignature: String = ""

    /**
     * Runs an arbitrary write mutation on [mutationScope] so leaving a Compose screen never
     * cancels the underlying HTTP POST to Magpie's backend.
     */
    suspend fun <T> runMutation(block: suspend () -> T): T =
        mutationScope.async { block() }.await()

    /**
     * Runs a provider-mutating HTTP request on [mutationScope] and atomically commits its
     * [ProvidersResponse] snapshot before returning (even if the calling UI scope was cancelled).
     */
    suspend fun runProviderMutation(block: suspend () -> ProvidersResponse): ProvidersResponse =
        mutationScope.async {
            val resp = block()
            applyProvidersSnapshot(resp)
            resp
        }.await()

    /**
     * Runs a routing-group-mutating HTTP request on [mutationScope] and commits its
     * [GroupsResponse] snapshot immediately.
     */
    suspend fun runGroupsMutation(block: suspend () -> GroupsResponse): GroupsResponse =
        mutationScope.async {
            val resp = block()
            applyGroupsSnapshot(resp)
            resp
        }.await()

    /**
     * Runs a plugin-mutating HTTP request on [mutationScope], updates cached plugin state,
     * and when [affectsCatalog] is true refreshes `/api/providers` & `/api/plugin-pages` on the
     * same app-scoped coroutine so closed plugin providers disappear across all screens at once.
     */
    suspend fun runPluginMutation(
        affectsCatalog: Boolean,
        block: suspend () -> PluginsResponse,
    ): PluginsResponse = mutationScope.async {
        val resp = block()
        if (resp.held == null) {
            app.uiCache.installedPlugins = resp.plugins
            app.uiCache.bunReady = resp.bun
            app.uiCache.bunVersion = resp.bunVersion
            app.uiCache.chinaMirror = resp.mirror
            if (affectsCatalog) {
                safeSuspendCatching { app.api.getProviders() }
                    .onSuccess { applyProvidersSnapshot(it) }
                safeSuspendCatching { app.api.getPluginPages() }
                    .onSuccess { app.uiCache.pluginPages = it }
            }
        }
        resp
    }.await()

    /**
     * Commits a fresh [ProvidersResponse] to [MagpieApplication.uiCache], rebuilds exposed
     * model options immediately, bumps [catalogVersion], and schedules background reconciliation
     * for stale caller-key `default` aliases and SAF-bound static agent configs.
     */
    fun applyProvidersSnapshot(
        resp: ProvidersResponse,
        groups: List<RoutingGroupItem>? = null,
    ) {
        val cache = app.uiCache
        cache.providers = resp.providers
        if (resp.presets.isNotEmpty() || !cache.providersLoaded) {
            cache.presets = resp.presets
        }
        cache.pluginSubs = resp.plugins
        cache.providersLoaded = true
        if (groups != null) {
            cache.routingGroups = groups
            cache.groupCount = groups.size
            cache.routingLoaded = true
        }

        val activeGroups = groups ?: cache.routingGroups
        val snap = CatalogReconcileMath.buildCatalog(
            providers = resp.providers,
            groups = activeGroups,
            gatewayModelCount = resp.gateway?.models,
        )
        cache.modelOptions = snap.options
        cache.servedModels = snap.servedCount
        _catalogVersion.value = _catalogVersion.value + 1L

        scheduleBackgroundReconcile(snap)
    }

    /**
     * Commits a fresh [GroupsResponse] to [MagpieApplication.uiCache], rebuilds exposed
     * model options with cached providers, and bumps [catalogVersion].
     */
    fun applyGroupsSnapshot(resp: GroupsResponse) {
        val cache = app.uiCache
        cache.routingGroups = resp.groups
        cache.groupModelRefs = resp.models
        cache.groupCount = resp.groups.size
        cache.routingLoaded = true

        val snap = CatalogReconcileMath.buildCatalog(
            providers = cache.providers,
            groups = resp.groups,
            gatewayModelCount = null,
        )
        cache.modelOptions = snap.options
        cache.servedModels = snap.servedCount
        _catalogVersion.value = _catalogVersion.value + 1L

        scheduleBackgroundReconcile(snap)
    }

    private fun scheduleBackgroundReconcile(snap: CatalogReconcileMath.CatalogSnapshot) {
        synchronized(reconcileLock) {
            reconcileJob?.cancel()
            reconcileJob = mutationScope.launch {
                delay(300)
                reconcileStaleBindings(snap)
                resyncSafAgentsIfNeeded(snap)
            }
        }
    }

    private suspend fun reconcileStaleBindings(snap: CatalogReconcileMath.CatalogSnapshot) {
        val validIds = snap.options.map { it.id }.toSet()
        val fallback = snap.exposedModelIds.firstOrNull()
            ?: snap.options.firstOrNull()?.id.orEmpty()
        val gatewayReady = app.daemon.status.value.phase == DaemonPhase.RUNNING
        val providersLoaded = app.uiCache.providersLoaded
        val groupsLoaded = app.uiCache.routingLoaded

        var changedAny = false
        for (spec in MobileAgentCatalog.all) {
            val current = app.prefs.agentSelectedModel(spec.id)
            val replacement = CatalogReconcileMath.reconcileAgentModel(
                currentModel = current,
                validIds = validIds,
                fallbackModel = fallback,
                providersLoaded = providersLoaded,
                groupsLoaded = groupsLoaded,
            ) ?: continue
            app.prefs.setAgentSelectedModel(spec.id, replacement)
            changedAny = true
            if (gatewayReady) {
                val keyId = app.prefs.agentCallerKeyId(spec.id)
                if (keyId.isNotBlank()) {
                    safeSuspendCatching {
                        app.api.setCallerKeyAlias(keyId, "default", replacement)
                    }.onFailure {
                        Log.w(TAG, "Failed to update default alias for ${spec.id}: ${it.message}")
                    }
                }
            }
        }
        if (changedAny) {
            _catalogVersion.value = _catalogVersion.value + 1L
        }
    }

    private suspend fun resyncSafAgentsIfNeeded(snap: CatalogReconcileMath.CatalogSnapshot) {
        if (!app.uiCache.providersLoaded) return
        val st = app.daemon.status.value
        if (st.phase != DaemonPhase.RUNNING) return
        val gatewayUrl = st.gatewayUrl
        val sig = CatalogReconcileMath.exposedSignature(snap.exposedModelIds, gatewayUrl)
        if (sig == lastSafSignature) return
        lastSafSignature = sig

        for (agentId in listOf("botdrop", "termux")) {
            val treeUri = app.prefs.agentSafTreeUri(agentId)
            if (!MobileAgentAutoConnector.hasPersistedSafGrant(app, treeUri)) continue
            safeSuspendCatching {
                MobileAgentAutoConnector.silentResyncSafAgent(
                    context = app,
                    app = app,
                    agentId = agentId,
                    gatewayUrl = gatewayUrl,
                    selectedModel = app.prefs.agentSelectedModel(agentId),
                    exposedModels = snap.exposedModelIds,
                )
            }.onFailure {
                Log.w(TAG, "Background SAF resync failed for $agentId: ${it.message}")
            }
        }
    }

    companion object {
        private const val TAG = "CatalogSync"
    }
}
