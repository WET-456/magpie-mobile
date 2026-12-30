package com.magpie.mobile.data

import android.graphics.Bitmap
import com.magpie.mobile.agents.DetectedMobileAgent
import com.magpie.mobile.ui.components.ModelPickOption
import java.util.concurrent.ConcurrentHashMap

/**
 * In-memory snapshot cache shared across top-level tabs and sub-pages inside [MagpieApplication].
 *
 * Pre-populated during the launch entrance animation by [com.magpie.mobile.core.AppPreloader],
 * eliminating tab-switch white/empty-state flicker and main-thread icon decoding stalls so every
 * screen hydrates on Frame 1.
 */
class MagpieUiCache {
    // AgentsScreen
    @Volatile var agentsLoaded: Boolean = false
    @Volatile var detectedAgents: List<DetectedMobileAgent> = emptyList()
    @Volatile var modelOptions: List<ModelPickOption> = emptyList()
    @Volatile var servedModels: Int = 0
    @Volatile var recentAgents: Set<String> = emptySet()
    val agentLauncherBitmaps: MutableMap<String, Bitmap> = ConcurrentHashMap()

    // ProvidersScreen
    @Volatile var providersLoaded: Boolean = false
    @Volatile var providers: List<ProviderItem> = emptyList()
    @Volatile var presets: List<PresetItem> = emptyList()
    @Volatile var pluginSubs: List<PluginSubItem> = emptyList()
    @Volatile var groupCount: Int = 0

    // InsightsScreen
    @Volatile var usageLoaded: Boolean = false
    @Volatile var quotasLoaded: Boolean = false
    @Volatile var currency: String = "usd"
    @Volatile var usageByPeriod: Map<String, UsageResponse> = emptyMap()
    @Volatile var quotas: List<SubscriptionQuotaItem> = emptyList()

    // PluginsScreen
    @Volatile var pluginsLoaded: Boolean = false
    @Volatile var installedPlugins: List<PluginEntryItem> = emptyList()
    @Volatile var pluginListings: List<PluginListingItem> = emptyList()
    @Volatile var githubRepos: List<PluginGithubRepo> = emptyList()
    @Volatile var builtinPlugins: List<BuiltinPluginItem> = emptyList()
    @Volatile var pluginPages: List<PluginPageItem> = emptyList()
    @Volatile var pluginNpm: Map<String, PluginNpmMeta> = emptyMap()
    @Volatile var pluginCounts: Map<String, PluginCountStat> = emptyMap()
    @Volatile var likedPlugins: Set<String> = emptySet()
    @Volatile var bunReady: Boolean = false
    @Volatile var bunVersion: String = ""
    @Volatile var chinaMirror: Boolean = false

    // RoutingScreen
    @Volatile var routingLoaded: Boolean = false
    @Volatile var routes: List<RouteItem> = emptyList()
    @Volatile var traceTotals: TraceTotals = TraceTotals()
    @Volatile var routingGroups: List<RoutingGroupItem> = emptyList()
    @Volatile var groupModelRefs: List<GroupModelRef> = emptyList()
    @Volatile var routeHistory: RouteHistoryResponse? = null
    @Volatile var contextResp: ContextResponse? = null

    // MaskingScreen, GatewayLanScreen & SettingsScreen
    @Volatile var maskingLoaded: Boolean = false
    @Volatile var maskingSummary: MaskingSummaryResponse? = null
    @Volatile var maskingOff: Boolean = false
    @Volatile var settingsSummary: SettingsSummary? = null
    @Volatile var callerKeys: List<CallerKeyItem> = emptyList()
    @Volatile var davSync: DavSyncView? = null
}
