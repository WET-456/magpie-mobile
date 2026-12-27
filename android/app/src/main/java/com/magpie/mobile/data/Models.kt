package com.magpie.mobile.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

// ---- /api/state (minimal mobile fields + options dedup) ----

@Serializable
data class StateResponse(
    val agents: List<AgentInfo> = emptyList(),
    val served: Int = 0,
    val gateway: String = "",
    val gatewayMode: Boolean? = null,
    val gatewayWhy: String = "",
    val fx: FxInfo? = null,
    val fetching: Boolean = false,
    val optionLists: List<List<Int>> = emptyList(),
    val options: List<AgentOption> = emptyList(),
)

@Serializable
data class AgentInfo(
    val id: String = "",
    val name: String = "",
    val icon: String = "",
    val wired: Boolean = false,
    val fields: List<AgentField> = emptyList(),
)

@Serializable
data class AgentField(
    val key: String = "",
    val label: String = "",
    val value: String = "",
    val options: List<AgentOption>? = null,
    val list: Int = 0, // 1-based index into StateResponse.optionLists
)

@Serializable
data class AgentOption(
    val value: String = "",
    val label: String = "",
    val note: String = "",
    val group: String = "",
    val free: Boolean = false,
    val context: Int = 0,
    val fastFor: String = "",
)

@Serializable
data class FxInfo(
    val rate: Double = 0.0,
    val at: String = "",
    val stale: Boolean = false,
)

// ---- /api/providers ----

@Serializable
data class ProvidersResponse(
    val providers: List<ProviderItem> = emptyList(),
    val presets: List<PresetItem> = emptyList(),
    val gateway: GatewaySummary? = null,
    val plugins: List<PluginSubItem> = emptyList(),
    val fetching: Boolean = false,
    val fileError: String = "",
)

@Serializable
data class ProviderKeyInfo(
    val set: Boolean = false,
    val masked: String = "",
    val optional: Boolean = false,
)

@Serializable
data class ProviderAccountInfo(
    val agent: String = "",
    val user: String = "",
    val plan: String = "",
    val agentName: String = "",
    val builtin: Boolean = false,
)

@Serializable
data class ProviderModelItem(
    val id: String = "",
    val name: String = "",
    val on: Boolean = true,
    val images: Boolean = false,
    val context: Int = 0,
    val output: Int = 0,
    val free: Boolean = false,
    val zero: Boolean = false,
    val rate: Double = 0.0,
    val tag: String = "",
    val tier: String = "",
    val disabled: Boolean = false,
)

@Serializable
data class ProviderMoveInfo(
    val `package`: String = "",
    val state: String = "",
    val error: String = "",
    val why: String = "",
)

@Serializable
data class ProviderItem(
    val id: String = "",
    val name: String = "",
    val displayName: String = "",
    val vendorName: String = "",
    val icon: String = "",
    val preset: String = "",
    val host: String = "",
    val chat: String = "",
    val responses: String = "",
    val anthropic: String = "",
    val gemini: String = "",
    val key: ProviderKeyInfo = ProviderKeyInfo(),
    val account: ProviderAccountInfo? = null,
    val ready: Boolean = false,
    val off: Boolean = false,
    val offUntil: String = "",
    val listError: String = "",
    val models: List<ProviderModelItem> = emptyList(),
    val exposed: Int = 0,
    val routing: String = "",
    val proxy: String = "",
    val unredacted: Boolean = false,
    val searches: Boolean = false,
    val balanceURL: String = "",
    val move: ProviderMoveInfo? = null,
) {
    val label: String
        get() = displayName.ifBlank { name.ifBlank { id } }
    val isSubscription: Boolean
        get() = account != null
}

@Serializable
data class PresetItem(
    val id: String = "",
    val name: String = "",
    val kind: String = "",
    val icon: String = "",
    val host: String = "",
    val chat: String = "",
    val responses: String = "",
    val anthropic: String = "",
    val gemini: String = "",
    val website: String = "",
    val keysUrl: String = "",
    val added: Boolean = false,
    val new: Boolean = false,
)

@Serializable
data class PluginSubMethod(
    val type: String = "",
    val label: String = "",
    val placeholder: String = "",
    val keyless: Boolean = false,
)

@Serializable
data class PluginSubItem(
    val pid: String = "",
    val id: String = "",
    val name: String = "",
    val icon: String = "",
    val plugin: String = "",
    val methods: List<PluginSubMethod> = emptyList(),
)

@Serializable
data class GatewaySummary(
    val url: String = "",
    val lan: Boolean = false,
    val lanURLs: List<String> = emptyList(),
    val publicURL: String = "",
    val running: Boolean = false,
    val mine: Boolean = false,
    val paused: Boolean = false,
    val version: String = "",
    val models: Int = 0,
)

@Serializable
data class ProviderTestResult(
    val account: String = "",
    val protocol: String = "",
    val ok: Boolean = false,
    val status: Int = 0,
    val ms: Long = 0,
    val model: String = "",
    val error: String = "",
)

@Serializable
data class ProviderTestResponse(
    val results: List<ProviderTestResult> = emptyList(),
    val provider: ProviderItem? = null,
)

@Serializable
data class ProviderBalanceResponse(
    val ok: Boolean = false,
    val amount: String = "",
    val error: String = "",
)

@Serializable
data class ProviderModelsResponse(
    val count: Int = 0,
    val provider: ProviderItem? = null,
)

// ---- /api/signin ----

@Serializable
data class SignInState(
    val id: String = "",
    val agent: String = "",
    val url: String = "",
    val code: String = "",
    val state: String = "", // installing | waiting | done | failed | canceled
    val pasteCallback: Boolean = false,
    val pasteCode: Boolean = false,
    val pasteKey: Boolean = false,
    val keysURL: String = "",
    val instructions: String = "",
    val user: String = "",
    val plan: String = "",
    val error: String = "",
    val openError: String = "",
    val linkOnly: Boolean = false,
)

// ---- /api/groups ----

@Serializable
data class GroupsResponse(
    val groups: List<RoutingGroupItem> = emptyList(),
    val models: List<GroupModelRef> = emptyList(),
    val found: Boolean = false,
    val ofOne: Boolean = false,
)

@Serializable
data class GroupMemberInfo(
    val id: String = "",
    val ready: Boolean = false,
    val provider: String = "",
    val name: String = "",
    val model: String = "",
    val on: Int = 0,
    val group: Boolean = false,
)

@Serializable
data class RoutingGroupItem(
    val id: String = "",
    val name: String = "",
    val note: String = "",
    val members: List<String> = emptyList(),
    val routing: String = "smart",
    val affinity: String = "",
    val pick: String = "",
    val disabled: Boolean = false,
    val pinned: Boolean = false,
    val auto: Boolean = false,
    val ready: Boolean = false,
    val ref: String = "",
    val memberInfo: List<GroupMemberInfo> = emptyList(),
)

@Serializable
data class GroupModelRef(
    val id: String = "",
    val name: String = "",
    val provider: String = "",
    val providerName: String = "",
    val context: Int = 0,
    val free: Boolean = false,
    val sub: Boolean = false,
)

// ---- /api/gateway/trace & /history & /route ----

@Serializable
data class TraceResponse(
    val seq: Long = 0,
    val routes: List<RouteItem> = emptyList(),
    val totals: TraceTotals = TraceTotals(),
    val mine: Boolean = false,
    val now: String = "",
)

@Serializable
data class TraceTotals(
    val requests: Int = 0,
    val rerouted: Int = 0,
    val errors: Int = 0,
)

@Serializable
data class RouteHistoryResponse(
    val days: List<String> = emptyList(),
    val routes: List<RouteItem> = emptyList(),
    val cut: Boolean = false,
)

@Serializable
data class RouteGroupRef(
    val id: String = "",
    val name: String = "",
    val routing: String = "",
)

@Serializable
data class RouteTry(
    val id: String = "",
    val model: String = "",
    val start: String = "",
    val done: Boolean = false,
    val status: Int = 0,
    val ms: Long = 0,
    val ttft: Long = 0,
    val error: String = "",
    val fail: String = "",
)

@Serializable
data class RouteWeighed(
    val id: String = "",
    val provider: String = "",
    val name: String = "",
    val model: String = "",
    val routing: String = "",
    val used: Double = 0.0,
    val kind: String = "",
)

@Serializable
data class RouteMasked(
    val n: Int = 0,
    val distinct: Int = 0,
)

@Serializable
data class RouteItem(
    val seq: Long = 0,
    val id: Long = 0,
    val time: String = "",
    val agent: String = "",
    val callerKeyName: String = "",
    val clientName: String = "",
    val model: String = "",
    val provider: String = "",
    val served: String = "",
    val group: RouteGroupRef? = null,
    val order: List<RouteWeighed> = emptyList(),
    val tries: List<RouteTry> = emptyList(),
    val masked: RouteMasked? = null,
    val done: Boolean = false,
    val status: Int = 0,
    val error: String = "",
    val ms: Long = 0,
    val ttft: Long = 0,
    val tokens: Int = 0,
    val out: Int = 0,
    val reasoning: Int = 0,
    val cost: Double = 0.0,
    val priced: Boolean = false,
)

// ---- /api/caller-keys ----

@Serializable
data class CallerKeysResponse(
    val keys: List<CallerKeyItem> = emptyList(),
    val secret: String = "",
)

@Serializable
data class CallerKeySpend(
    val calls: Int = 0,
    val tokens: Long = 0,
    val cost: Double = 0.0,
)

@Serializable
data class CallerKeySpendSummary(
    val today: CallerKeySpend = CallerKeySpend(),
    val month: CallerKeySpend = CallerKeySpend(),
    val total: CallerKeySpend = CallerKeySpend(),
)

@Serializable
data class CallerKeyItem(
    val id: String = "",
    val name: String = "",
    val off: Boolean = false,
    val lan: Boolean = false,
    val masked: String = "",
    val models: List<String> = emptyList(),
    val aliases: Map<String, String> = emptyMap(),
    val spend: CallerKeySpendSummary? = null,
)

// ---- /api/usage, /api/usage/requests, /api/usage/quotas ----

@Serializable
data class UsageResponse(
    val period: String = "",
    val bucket: String = "",
    val calls: Int = 0,
    val errors: Int = 0,
    val input: Long = 0,
    val output: Long = 0,
    @SerialName("cache_read") val cacheRead: Long = 0,
    @SerialName("cache_write") val cacheWrite: Long = 0,
    val reasoning: Long = 0,
    val cost: Double = 0.0,
    val unpriced: Int = 0,
    @SerialName("cache_hit_rate") val cacheHitRate: Double? = null,
    @SerialName("ttft_ms") val ttftMs: Long = 0,
    val series: List<UsageSeriesPoint> = emptyList(),
    val agents: List<UsageGroupItem> = emptyList(),
    val models: List<UsageGroupItem> = emptyList(),
    val providers: List<UsageGroupItem> = emptyList(),
)

@Serializable
data class UsageSeriesPoint(
    val label: String = "",
    val time: String = "",
    val calls: Int = 0,
    val input: Long = 0,
    val output: Long = 0,
    @SerialName("cache_read") val cacheRead: Long = 0,
    val cost: Double = 0.0,
)

@Serializable
data class UsageGroupItem(
    val id: String = "",
    val name: String = "",
    val sub: String = "",
    val provider: String = "",
    val calls: Int = 0,
    val input: Long = 0,
    val output: Long = 0,
    @SerialName("cache_read") val cacheRead: Long = 0,
    val cost: Double = 0.0,
)

@Serializable
data class UsageRequestsResponse(
    val period: String = "",
    val offset: Int = 0,
    val total: Int = 0,
    val rows: List<UsageRequestRow> = emptyList(),
)

@Serializable
data class UsageRequestRow(
    val t: String = "",
    @SerialName("route_id") val routeId: Long = 0,
    val agent: String = "",
    val agentName: String = "",
    val provider: String = "",
    val providerName: String = "",
    val model: String = "",
    @SerialName("model_name") val modelName: String = "",
    val served: String = "",
    @SerialName("in") val inputTokens: Long = 0,
    @SerialName("out") val outputTokens: Long = 0,
    @SerialName("cache_read") val cacheRead: Long = 0,
    val reasoning: Long = 0,
    val ms: Long = 0,
    @SerialName("ttft_ms") val ttftMs: Long = 0,
    val status: Int = 0,
    val err: String = "",
    val cost: Double = 0.0,
    val priced: Boolean = false,
)

@Serializable
data class QuotaWindow(
    val name: String = "",
    val used: Double = 0.0,
    val unlimited: Boolean = false,
    val resetsAt: String = "",
    val resetSecs: Long = 0,
    val display: String = "",
    val amount: Double = 0.0,
    val limit: Double = 0.0,
    val unit: String = "",
    val balance: Double? = null,
    val balanceText: String = "",
)

@Serializable
data class SubscriptionQuotaItem(
    val provider: String = "",
    val name: String = "",
    val plan: String = "",
    val user: String = "",
    val balance: String = "",
    val kind: String = "",
    val off: Boolean = false,
    val error: String = "",
    val windows: List<QuotaWindow> = emptyList(),
)

// ---- /api/sessions ----

@Serializable
data class SessionsResponse(
    val sessions: List<SessionItem> = emptyList(),
)

@Serializable
data class SessionItem(
    val agent: String = "",
    val name: String = "",
    val id: String = "",
    val title: String = "",
    val start: String = "",
    val last: String = "",
    val input: Long = 0,
    val output: Long = 0,
    @SerialName("cache_read") val cacheRead: Long = 0,
    val cost: Double = 0.0,
    val gateway: Boolean = false,
    val models: List<SessionModelItem> = emptyList(),
)

@Serializable
data class SessionModelItem(
    val model: String = "",
    val input: Long = 0,
    val output: Long = 0,
    val cost: Double = 0.0,
)

// ---- /api/masking/summary ----

@Serializable
data class MaskingKindStat(
    val name: String = "",
    val n: Int = 0,
    val distinct: Int = 0,
)

@Serializable
data class MaskingValueStat(
    val p: String = "",
    val kind: String = "",
    val by: String = "",
    val head: String = "",
    val n: Int = 0,
    val requests: Int = 0,
)

@Serializable
data class MaskingSummaryResponse(
    val requests: Int = 0,
    val n: Int = 0,
    val distinct: Int = 0,
    val warned: Int = 0,
    val blocked: Int = 0,
    val putBack: Int = 0,
    val kinds: List<MaskingKindStat> = emptyList(),
    val by: Map<String, Int> = emptyMap(),
    val values: List<MaskingValueStat> = emptyList(),
)

// ---- /api/plugins & /api/plugins/listings ----

@Serializable
data class PluginsResponse(
    val plugins: List<PluginEntryItem> = emptyList(),
    val bun: Boolean = false,
    val bunVersion: String = "",
    val error: String = "",
    val mirror: Boolean = false,
)

@Serializable
data class PluginEntryItem(
    val spec: String = "",
    val `package`: String = "",
    val ownName: String = "",
    val version: String = "",
    val latest: String = "",
    val off: Boolean = false,
    val error: String = "",
    val providers: List<String> = emptyList(),
    val isMiddleware: Boolean = false,
    val middlewareOnly: Boolean = false,
    val isGateway: Boolean = false,
    val isAgent: Boolean = false,
    val isPage: Boolean = false,
    val inMagpieOnly: Boolean = false,
) {
    val displayName: String
        get() = ownName.ifBlank { `package`.ifBlank { spec } }
}

@Serializable
data class PluginListingsResponse(
    val listings: List<PluginListingItem> = emptyList(),
    val stale: Boolean = false,
)

@Serializable
data class PluginNpmMeta(
    val version: String = "",
    val description: String = "",
    val weekly: Long = 0,
    val needs: String = "",
)

@Serializable
data class PluginListingItem(
    val `package`: String = "",
    val name: String = "",
    val providers: List<String> = emptyList(),
    val community: Boolean = false,
    val kind: String = "",
    val summary: Map<String, String> = emptyMap(),
    val npm: PluginNpmMeta? = null,
) {
    fun summaryFor(lang: String): String =
        summary[lang].orEmpty().ifBlank { summary["en"].orEmpty().ifBlank { npm?.description.orEmpty() } }
}

// ---- /api/settings, /api/davsync, /api/backup/export, /api/library ----

@Serializable
data class SettingsSummary(
    val version: String = "",
    val gateway: String = "",
    val publicURL: String = "",
    val lan: Boolean = false,
    val lanURLs: List<String> = emptyList(),
    val port: Int = 0,
    val theme: String = "",
    val lang: String = "",
    val redact: Boolean = false,
    val maskingOff: Boolean = false,
    val gatewayMode: String = "",
    val gatewayOn: Boolean = false,
    val currency: String = "usd",
    val raw: JsonObject = JsonObject(emptyMap()),
)

@Serializable
data class DavSyncView(
    val on: Boolean = false,
    val kind: String = "",
    val url: String = "",
    val last: String = "",
    val error: String = "",
    val notice: String = "",
    val auto: Int = 0,
)

@Serializable
data class BackupExportResponse(
    val path: String = "",
    val providers: Int = 0,
    val profiles: Int = 0,
    val agents: Int = 0,
    val library: Boolean = false,
)

@Serializable
data class LibrarySummary(
    val instructionsCount: Int = 0,
    val mcpCount: Int = 0,
    val skillsCount: Int = 0,
    val memoryCount: Int = 0,
    val artifactsCount: Int = 0,
    val routerOn: Boolean = false,
    val skillRouterOn: Boolean = false,
)

// ---- /v1/magpie/agent-config ----

@Serializable
data class AgentConfigFile(
    val path: String = "",
    val content: String = "",
)

@Serializable
data class AgentConfigResponse(
    val files: List<AgentConfigFile> = emptyList(),
    val notes: List<String> = emptyList(),
    val env: Map<String, String> = emptyMap(),
    val raw: JsonElement? = null,
)
