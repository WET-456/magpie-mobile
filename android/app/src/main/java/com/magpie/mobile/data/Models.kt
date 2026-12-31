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
data class ProviderLoginItem(
    val agent: String = "",
    val user: String = "",
    val plan: String = "",
    val seen: String = "",
    val active: Boolean = false,
    val on: Boolean = true,
    val paused: Boolean = false,
    val lapsed: String = "",
    val until: String = "",
)

@Serializable
data class ProviderKeyListItem(
    val id: String = "",
    val name: String = "",
    val masked: String = "",
    val active: Boolean = false,
    val on: Boolean = true,
    val protocol: String = "",
    val weight: Double = 0.0,
    val plan: String = "",
)

@Serializable
data class ProviderAccountInfo(
    val agent: String = "",
    val user: String = "",
    val plan: String = "",
    val agentName: String = "",
    val agentIcon: String = "",
    /** Go's accountJSON.Builtin is a string (`json:"builtin,omitempty"`), e.g. `"opencode-zen-free"`. */
    val builtin: String = "",
    val noUsage: Boolean = false,
    val logins: List<ProviderLoginItem> = emptyList(),
)

@Serializable
data class ModelPriceItem(
    val input: Double = 0.0,
    val output: Double = 0.0,
    val cacheRead: Double = 0.0,
    val cacheWrite: Double = 0.0,
)

@Serializable
data class ProviderModelItem(
    val id: String = "",
    val name: String = "",
    val default: String = "",
    val on: Boolean = true,
    val images: Boolean = false,
    val imageSet: Boolean = false,
    val ownImages: Boolean = false,
    val kept: List<String> = emptyList(),
    val efforts: List<String> = emptyList(),
    val reasonless: Boolean = false,
    val context: Int = 0,
    val listed: Int = 0,
    val output: Int = 0,
    val listedOutput: Int = 0,
    val api: String = "",
    val auto: List<String> = emptyList(),
    val same: String = "",
    val headers: Map<String, String> = emptyMap(),
    val system: String = "",
    val upstream: String = "",
    val proxy: String = "",
    val override: Boolean = false,
    val price: ModelPriceItem? = null,
    val list: ModelPriceItem? = null,
    val free: Boolean = false,
    val zero: Boolean = false,
    val rate: Double = 0.0,
    val tag: String = "",
    val tier: String = "",
    /** Go's modelJSON.Disabled is the pattern string (`json:"disabled,omitempty"`), `""` when enabled. */
    @SerialName("disabled") val disabledPattern: String = "",
) {
    val disabled: Boolean get() = disabledPattern.isNotBlank()
    val hasCustomSettings: Boolean
        get() = default.isNotBlank() ||
            imageSet ||
            kept.isNotEmpty() ||
            reasonless ||
            api.isNotBlank() ||
            headers.isNotEmpty() ||
            system.isNotBlank() ||
            proxy.isNotBlank() ||
            upstream.isNotBlank() ||
            override ||
            price != null
}

@Serializable
data class ProviderMoveWhy(
    val code: String = "",
    val args: Map<String, String> = emptyMap(),
)

@Serializable
data class ProviderMoveInfo(
    val `package`: String = "",
    val state: String = "",
    val error: String = "",
    val why: ProviderMoveWhy? = null,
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
    val website: String = "",
    val chat: String = "",
    val responses: String = "",
    val anthropic: String = "",
    val gemini: String = "",
    val modelsURL: String = "",
    val key: ProviderKeyInfo = ProviderKeyInfo(),
    val account: ProviderAccountInfo? = null,
    val ready: Boolean = false,
    val off: Boolean = false,
    val offUntil: String = "",
    val listError: String = "",
    val models: List<ProviderModelItem> = emptyList(),
    val chosen: List<String> = emptyList(),
    val speaks: List<String> = emptyList(),
    val exposed: Int = 0,
    val noModels: Boolean = false,
    val bestInFamily: Boolean = false,
    val freeOnly: Boolean = false,
    val listOff: Boolean = false,
    val unlisted: Boolean = false,
    val routing: String = "",
    val proxy: String = "",
    val priceRate: Double = 0.0,
    val countFree: Boolean = false,
    val maxConcurrency: Int? = null,
    val pluginConcurrency: Int = 0,
    val maxRPM: Int = 0,
    val firstToken: Int = 0,
    val replayReasoning: Boolean = false,
    val passErrors: Boolean = false,
    val streamOff: Boolean = false,
    val streamOnly: Boolean = false,
    val http1: Boolean = false,
    val insecureTLS: Boolean = false,
    val takesInsecureTLS: Boolean = false,
    val takesHTTP1: Boolean = false,
    val takesPassErrors: Boolean = false,
    val takesListOff: Boolean = false,
    val takesModelHeaders: Boolean = false,
    val picksUpstream: Boolean = false,
    val takesCheckin: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val accountNames: Map<String, String> = emptyMap(),
    val accountUsers: Map<String, String> = emptyMap(),
    val accountSeats: Map<String, String> = emptyMap(),
    val accountConcurrency: Map<String, Int> = emptyMap(),
    val accountCaps: Map<String, Double> = emptyMap(),
    val accountProxies: Map<String, String> = emptyMap(),
    val keyList: List<ProviderKeyListItem> = emptyList(),
    val contexts: Map<String, Int> = emptyMap(),
    val outputs: Map<String, Int> = emptyMap(),
    val compacts: Map<String, Int> = emptyMap(),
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
    val keyAsked: Boolean = false,
)

@Serializable
data class PluginPromptOption(
    val value: String = "",
    val label: String = "",
    val hint: String = "",
)

@Serializable
data class PluginSignInPrompt(
    val type: String = "text", // text | select
    val key: String = "",
    val message: String = "",
    val placeholder: String = "",
    val options: List<PluginPromptOption> = emptyList(),
)

@Serializable
data class PluginPromptResponse(
    val prompt: PluginSignInPrompt? = null,
    val inputs: Map<String, String> = emptyMap(),
    val error: String = "",
)

@Serializable
data class PluginSubOption(
    val key: String = "",
    val label: String = "",
    val labels: Map<String, String> = emptyMap(),
    val description: String = "",
    val descriptions: Map<String, String> = emptyMap(),
    val default: Boolean = false,
    val on: Boolean = false,
) {
    fun labelZh(): String = labels["zh-CN"] ?: labels["zh"] ?: label.ifBlank { key }
    fun descriptionZh(): String = descriptions["zh-CN"] ?: descriptions["zh"] ?: description
}

@Serializable
data class PluginSubItem(
    val pid: String = "",
    val id: String = "",
    val name: String = "",
    val icon: String = "",
    /** Go's pluginSubJSON uses `json:"spec"` for the owning plugin spec. */
    val spec: String = "",
    val plugin: String = "",
    val methods: List<PluginSubMethod> = emptyList(),
    val signedIn: Boolean = false,
    val single: Boolean = false,
    val keys: Boolean = false,
    val models: Int = 0,
    val keysUrl: String = "",
    val importable: Boolean = false,
    val importFrom: String = "",
    val options: List<PluginSubOption> = emptyList(),
    val risk: Boolean = false,
    val riskNote: String = "",
) {
    val owningSpec: String get() = spec.ifBlank { plugin }
}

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
    val ids: List<Long> = emptyList(),
    val by: TraceBy? = null,
    val lifted: Map<String, String> = emptyMap(),
    val mine: Boolean = false,
    val now: String = "",
    val owners: Int = 0,
)

@Serializable
data class TraceTotals(
    val requests: Int = 0,
    val rerouted: Int = 0,
    val errors: Int = 0,
)

@Serializable
data class TraceBy(
    val pid: Int = 0,
    val serves: String = "",
)

@Serializable
data class RouteHistoryResponse(
    val days: List<String> = emptyList(),
    val routes: List<RouteItem> = emptyList(),
    val cut: Boolean = false,
    val tallies: List<RouteTally> = emptyList(),
    val serves: Map<String, ServedProvider>? = null,
)

@Serializable
data class RouteTally(
    val id: String = "",
    val provider: String = "",
    val name: String = "",
    val icon: String = "",
    val preset: String = "",
    val who: String = "",
    val user: String = "",
    val kind: String = "",
    val agent: String = "",
    val plan: String = "",
    val model: String = "",
    val routing: String = "",
    val rank: Int = 0,
    val tried: Int = 0,
    val ok: Int = 0,
    val fails: Map<String, Int> = emptyMap(),
    val last: Long = 0,
    val authAt: Long = 0,
    val models: List<String> = emptyList(),
    val rest: RouteRest? = null,
    val restAt: Long = 0,
    val accountId: String = "",
)

@Serializable
data class ServedProvider(
    val name: String = "",
    val was: List<String> = emptyList(),
    val accounts: List<String> = emptyList(),
)

@Serializable
data class RouteGroupRef(
    val id: String = "",
    val ref: String = "",
    val name: String = "",
    val routing: String = "",
    val affinity: String = "",
    val auto: Boolean = false,
    val members: List<String> = emptyList(),
)

@Serializable
data class RouteRest(
    val why: String = "",
    val status: Int = 0,
    val until: String = "",
    val by: String = "",
)

@Serializable
data class RouteTryNet(
    val own: Double = 0.0,
    val before: Double = 0.0,
    val asks: Int = 0,
    val pool: Double = 0.0,
    val dns: Double = 0.0,
    val connect: Double = 0.0,
    val tls: Double = 0.0,
    val reused: Boolean = false,
    val send: Double = 0.0,
    val up: Double = 0.0,
    val wait: Double = 0.0,
    val head: Double = 0.0,
)

@Serializable
data class RouteTry(
    val id: String = "",
    val model: String = "",
    val effort: String = "",
    val fast: Boolean = false,
    val start: String = "",
    val done: Boolean = false,
    val status: Int = 0,
    val ms: Long = 0,
    val ttft: Long = 0,
    val firstText: Long = 0,
    val flow: Long = 0,
    val served: String = "",
    val wire: String = "",
    val upstream: String = "",
    val tier: String = "",
    val error: String = "",
    val fail: String = "",
    val rest: RouteRest? = null,
    val again: Long = 0,
    val sentBy: String = "",
    val net: RouteTryNet? = null,
)

@Serializable
data class RouteWeighed(
    val id: String = "",
    val provider: String = "",
    val name: String = "",
    val icon: String = "",
    val preset: String = "",
    val who: String = "",
    val user: String = "",
    val kind: String = "",
    val plan: String = "",
    val model: String = "",
    val routing: String = "",
    val fallback: Boolean = false,
    val shared: Boolean = false,
    val known: Boolean = false,
    val learns: Boolean = false,
    val used: Double = 0.0,
    val amount: Double = 0.0,
    val limit: Double = 0.0,
    val unit: String = "",
    val balance: Double? = null,
    val turn: Boolean = false,
    val rest: RouteRest? = null,
)

@Serializable
data class RouteMasked(
    val n: Int = 0,
    val distinct: Int = 0,
)

@Serializable
data class RouteUsage(
    val providerKeyId: String = "",
    val provider: String = "",
    val model: String = "",
    @SerialName("in") val input: Int = 0,
    val out: Int = 0,
    @SerialName("cache_read") val cacheRead: Int = 0,
    @SerialName("cache_write") val cacheWrite: Int = 0,
    val reasoning: Int = 0,
    @SerialName("cache_unknown") val cacheUnknown: Boolean = false,
    val credits: Double? = null,
)

@Serializable
data class PromptInfo(
    val window: Int = 0,
    val tokens: Int = 0,
    val counted: Boolean = false,
    val held: Boolean = false,
    val turns: Int = 0,
    val parts: List<PromptPart> = emptyList(),
)

@Serializable
data class PromptPart(
    val kind: String = "",
    val tokens: Int = 0,
    val items: List<PromptItem> = emptyList(),
)

@Serializable
data class PromptItem(
    val name: String = "",
    val tag: String = "",
    val n: Int = 0,
    val tokens: Int = 0,
)

@Serializable
data class RouteItem(
    val seq: Long = 0,
    val id: Long = 0,
    val time: String = "",
    val agent: String = "",
    val agentHost: String = "",
    val callerKey: String = "",
    val callerKeyName: String = "",
    val client: String = "",
    val clientName: String = "",
    val session: String = "",
    val parentSession: String = "",
    val sessionTitle: String = "",
    val sub: String = "",
    val subagentId: String = "",
    val kind: String = "",
    val model: String = "",
    val effort: String = "",
    val tier: String = "",
    val provider: String = "",
    val served: String = "",
    val swapped: Boolean = false,
    val routed: Boolean = false,
    val upstream: String = "",
    val group: RouteGroupRef? = null,
    val order: List<RouteWeighed> = emptyList(),
    val left: List<RouteWeighed> = emptyList(),
    val tries: List<RouteTry> = emptyList(),
    val masked: RouteMasked? = null,
    val done: Boolean = false,
    val status: Int = 0,
    val error: String = "",
    val fail: String = "",
    val canceled: Boolean = false,
    val ms: Long = 0,
    val ttft: Long = 0,
    val firstText: Long = 0,
    val flow: Long = 0,
    val sent: Long = 0,
    val queued: Long = 0,
    val phase: String = "",
    val bytes: Long = 0,
    val contentAt: Long = 0,
    val estTok: Int = 0,
    val liveMs: Long = 0,
    val tokens: Int = 0,
    val out: Int = 0,
    val reasoning: Int = 0,
    val usage: List<RouteUsage> = emptyList(),
    val prompt: PromptInfo? = null,
    val folder: String = "",
    val cost: Double = 0.0,
    val priced: Boolean = false,
    val unpriced: Int = 0,
    val alone: Double = 0.0,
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
    val startsAt: String = "",
    val period: Long = 0,
    val canPace: Boolean = false,
    val marker: Double? = null,
    val text: Boolean = false,
    val aside: Boolean = false,
    val notReadSince: String = "",
    val display: String = "",
    val amount: Double = 0.0,
    val limit: Double = 0.0,
    val unit: String = "",
    val balance: Double? = null,
    val balanceText: String = "",
)

@Serializable
data class CheckinPastDay(
    val day: String = "",
    val outcome: String = "",
    val msg: String = "",
    val credit: String = "",
)

@Serializable
data class CheckinResultItem(
    val user: String = "",
    val name: String = "",
    val by: String = "",
    val outcome: String = "",
    val msg: String = "",
    val credit: String = "",
    val streak: Int = 0,
    val day: String = "",
    val again: Boolean = false,
    val asked: Boolean = false,
    val past: List<CheckinPastDay> = emptyList(),
)

@Serializable
data class SubscriptionQuotaItem(
    val provider: String = "",
    val name: String = "",
    val icon: String = "",
    val plan: String = "",
    val user: String = "",
    val balance: String = "",
    val kind: String = "",
    val off: Boolean = false,
    val error: String = "",
    val checkins: Boolean = false,
    val checkinBy: String = "",
    val checkinKey: String = "",
    val checkinOff: Boolean = false,
    val checkin: CheckinResultItem? = null,
    val windows: List<QuotaWindow> = emptyList(),
    /** Raw login key from `/api/login/usage` map entries (preserved even if `NamedBy` rewrites `user`). */
    val accountKey: String = "",
)

@Serializable
data class PluginPageItem(
    val spec: String = "",
    val name: String = "",
    val key: String = "",
    val title: String = "",
    val titles: Map<String, String> = emptyMap(),
    val icon: String = "",
    val url: String = "",
    val reads: List<String> = emptyList(),
    val service: String = "",
    val keepAlive: Boolean = false,
) {
    fun titleZh(): String = titles["zh-CN"] ?: titles["zh"] ?: title.ifBlank { name }
}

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
data class MaskingPreviewHit(
    val kind: String = "",
    val by: String = "",
    val action: String = "",
    val placeholder: String = "",
    val head: String = "",
    val len: Int = 0,
)

@Serializable
data class MaskingPreviewResponse(
    val text: String = "",
    val hits: List<MaskingPreviewHit> = emptyList(),
    val off: Boolean = false,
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
data class PluginScanFinding(
    val kind: String = "",
    val level: String = "",
    val file: String = "",
    val line: Int = 0,
    val text: String = "",
)

@Serializable
data class PluginScanReport(
    val findings: List<PluginScanFinding> = emptyList(),
    val more: Int = 0,
    val off: Boolean = false,
)

@Serializable
data class PluginHeldInfo(
    val spec: String = "",
    val report: PluginScanReport = PluginScanReport(),
)

@Serializable
data class PluginMiddlewareState(
    val hooks: List<String> = emptyList(),
    val events: List<String> = emptyList(),
    val error: String = "",
    val calls: Long = 0,
    val avgMicros: Double = 0.0,
    val failures: Long = 0,
    val lastError: String = "",
    val strategies: List<String> = emptyList(),
    val orders: Long = 0,
    val usage: Boolean = false,
    val rows: Long = 0,
)

@Serializable
data class PluginGatewayState(
    val calls: Long = 0,
    val failures: Long = 0,
    val avgMillis: Double = 0.0,
    val lastOutcome: String = "",
    val lastBytes: Long = 0,
)

@Serializable
data class PluginToolItem(
    val name: String = "",
    val description: String = "",
    val mcp: String = "",
)

@Serializable
data class PluginToolsServer(
    val name: String = "",
    val plugin: String = "",
    val on: Boolean = true,
)

@Serializable
data class PluginsResponse(
    val plugins: List<PluginEntryItem> = emptyList(),
    val bun: Boolean = false,
    val bunVersion: String = "",
    val error: String = "",
    val mirror: Boolean = false,
    val held: PluginHeldInfo? = null,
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
    /** Note: in Go's `/api/plugins`, `providers` holds human display names (`p.Name`), NOT `pid`s. */
    val providers: List<String> = emptyList(),
    val named: Boolean = false,
    val isMiddleware: Boolean = false,
    val middlewareOnly: Boolean = false,
    val isGateway: Boolean = false,
    val gatewayOnly: Boolean = false,
    val isAgent: Boolean = false,
    val isPage: Boolean = false,
    val inMagpieOnly: Boolean = false,
    val isPrivacy: Boolean = false,
    /** Picture its own package.json gives (magpie.icon), already kept by magpie as `file:…`. */
    val icon: String = "",
    val commit: String = "",
    val head: String = "",
    val pin: String = "",
    val moved: List<String> = emptyList(),
    val serves: List<String> = emptyList(),
    val options: JsonObject? = null,
    val optionsExample: JsonObject? = null,
    val middleware: PluginMiddlewareState? = null,
    val gateway: PluginGatewayState? = null,
    val tools: List<PluginToolItem> = emptyList(),
    val toolsServer: PluginToolsServer? = null,
    val auto: Boolean = false,
    val autoWanted: Boolean = false,
    val pinned: Boolean = false,
    val autoUpdated: PluginAutoUpdated? = null,
    val looked: PluginLook? = null,
) {
    val displayName: String
        get() {
            if (ownName.isNotBlank()) return ownName
            if (`package`.isNotBlank()) return humanizePackageLabel(`package`)
            return humanizePackageLabel(spec)
        }
}

private fun humanizePackageLabel(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    // Strip trailing @version while preserving @scope/
    val lastAt = trimmed.lastIndexOf('@')
    val noVer = if (lastAt > 0 && trimmed.indexOf('/', lastAt) < 0) trimmed.substring(0, lastAt) else trimmed
    val tail = noVer.substringAfterLast('/').removePrefix("github:").ifBlank { noVer }
    val slug = tail
        .removePrefix("opencode-")
        .removePrefix("magpie-")
        .removeSuffix("-auth")
        .removeSuffix("-plugin")
    if (slug.isBlank() || slug == tail) return tail
    return slug.split('-', '_').filter { it.isNotBlank() }.joinToString(" ") { part ->
        part.replaceFirstChar { ch -> if (ch.isLowerCase()) ch.titlecase() else ch.toString() }
    }
}

@Serializable
data class PluginWaitingUpdate(
    val spec: String = "",
    val `package`: String = "",
    val version: String = "",
    val latest: String = "",
    val git: Boolean = false,
)

@Serializable
data class PluginAutoUpdated(
    val `package`: String = "",
    val from: String = "",
    val to: String = "",
    val at: String = "",
)

@Serializable
data class PluginLook(
    val at: String = "",
    val failed: String = "",
    val why: String = "",
    val error: String = "",
)

@Serializable
data class PluginUpdatesResponse(
    val checked: String = "",
    val waiting: List<PluginWaitingUpdate> = emptyList(),
    val updated: List<PluginAutoUpdated> = emptyList(),
    val looked: Map<String, PluginLook> = emptyMap(),
)

@Serializable
data class PluginVersionCheck(
    val spec: String = "",
    val `package`: String = "",
    val version: String = "",
    val latest: String = "",
    val status: String = "",
    val commit: String = "",
    val head: String = "",
    val pin: String = "",
    val why: String = "",
    val error: String = "",
    val auto: Boolean = false,
    val off: Boolean = false,
)

@Serializable
data class PluginCheckResponse(
    val at: String = "",
    val plugins: List<PluginVersionCheck> = emptyList(),
    val state: PluginsResponse? = null,
)

@Serializable
data class PluginProgressResponse(
    val done: Int = 0,
    val total: Int = 0,
    val waiting: Map<String, String> = emptyMap(),
)

@Serializable
data class PluginListingsResponse(
    val listings: List<PluginListingItem> = emptyList(),
    val stale: Boolean = false,
)

@Serializable
data class PluginCountStat(
    val users: Int = 0,
    val likes: Int = 0,
    @SerialName("new") val fresh: Int = 0,
)

@Serializable
data class PluginCountsResponse(
    val plugins: Map<String, PluginCountStat> = emptyMap(),
    val liked: List<String> = emptyList(),
    val error: String = "",
)

@Serializable
data class PluginLikeResponse(
    val likes: Int = 0,
    val liked: List<String> = emptyList(),
)

@Serializable
data class PluginNpmMeta(
    val version: String = "",
    val description: String = "",
    val publisher: String = "",
    val license: String = "",
    val homepage: String = "",
    val repository: String = "",
    val weekly: Long = 0,
    /** package.json magpie.icon, as magpie kept it (`file:…`) for the page to show. */
    val icon: String = "",
    val needs: String = "",
)

/** GET /api/plugins/npm?names=… — package → what npm says of it. */
@Serializable
data class PluginNpmResponse(
    val npm: Map<String, PluginNpmMeta> = emptyMap(),
    val stale: Boolean = false,
)

@Serializable
data class PluginGithubRepo(
    val spec: String = "",
    val repo: String = "",
    val url: String = "",
    val owner: String = "",
    val description: String = "",
    val homepage: String = "",
    val stars: Int = 0,
    val license: String = "",
    val pkgLicense: String = "",
    val pushed: String = "",
    val `package`: String = "",
    val version: String = "",
    val kind: String = "",
    val toolKind: Boolean = false,
    val icon: String = "",
    val name: String = "",
    val summary: Map<String, String> = emptyMap(),
)

@Serializable
data class PluginGithubResponse(
    val repos: List<PluginGithubRepo> = emptyList(),
    val topic: String = "magpie-plugin",
    val stale: Boolean = false,
    val error: String = "",
    val why: String = "",
    val missing: Int = 0,
)

@Serializable
data class PluginSearchHit(
    val `package`: String = "",
    val kind: String = "",
    val kindUnknown: Boolean = false,
    val version: String = "",
    val description: String = "",
    val publisher: String = "",
    val license: String = "",
    val homepage: String = "",
    val repository: String = "",
    val weekly: Long = 0,
    val icon: String = "",
    val needs: String = "",
)

@Serializable
data class PluginSearchResponse(
    val hits: List<PluginSearchHit> = emptyList(),
)

@Serializable
data class PluginPageResponse(
    val readme: String = "",
    val updated: String = "",
)

@Serializable
data class BuiltinPluginItem(
    val id: String = "",
    val name: String = "",
    val sub: String = "",
    val on: Boolean = true,
    val chosen: Boolean = true,
    val state: String = "",
    val why: String = "",
    val inUse: Int = 0,
    val use: String = "",
    val page: String = "",
    val broken: String = "",
    val searches: List<String> = emptyList(),
)

@Serializable
data class PluginListingItem(
    val `package`: String = "",
    val name: String = "",
    val icon: String = "",
    val providers: List<String> = emptyList(),
    val community: Boolean = false,
    val replaces: String = "",
    val kind: String = "",
    val kindUnknown: Boolean = false,
    val summary: Map<String, String> = emptyMap(),
    val npm: PluginNpmMeta? = null,
    val github: PluginGithubRepo? = null,
    val own: Boolean = false,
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

data class GatewayProbeResult(
    val ok: Boolean,
    val latencyMs: Long,
    val models: List<String>,
    val error: String = "",
)
