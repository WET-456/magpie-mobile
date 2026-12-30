package com.magpie.mobile.ui.routing

import androidx.compose.runtime.Immutable
import com.magpie.mobile.data.ContextPoint
import com.magpie.mobile.data.GroupModelRef
import com.magpie.mobile.data.PromptInfo
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RoutingGroupItem
import com.magpie.mobile.ui.components.DotKind

enum class StageMode { Down, Idle, Live, Replay }
enum class SeatState { Live, Ok, Failed, Resting, Untried }
enum class ReqFilter { Live, Today, Day }
enum class CtxLook { Map, Grid }

@Immutable
data class StageAgent(
    val id: String,
    val label: String,
    val agentKey: String,
    val modelLine: String,
    val effort: String,
    val hueIdx: Int,
)

@Immutable
data class StageSeat(
    val seatId: String,
    val providerId: String,
    val name: MaskedText,
    val icon: String,
    val model: String,
    val line2: String,
    val status: String,
    val statusIsError: Boolean,
    val state: SeatState,
    val junctionHueIdx: Int?,
    val failTag: String?,
)

@Immutable
data class StageProvider(
    val id: String,
    val name: MaskedText,
    val icon: String,
    val modelRef: MaskedText,
    val seats: List<StageSeat>,
    val moreSeats: Int,
    val singleSeat: Boolean,
    val seatKind: String,
)

@Immutable
data class StageBanner(
    val provider: MaskedText,
    val enabled: Int,
    val agentsSending: Int,
    val explain: String,
    val moreProviders: Int,
    val singleSeat: Boolean,
)

@Immutable
data class StageModel(
    val mode: StageMode,
    val agents: List<StageAgent>,
    val moreAgents: Int,
    val providers: List<StageProvider>,
    val moreProviders: Int,
    val banner: StageBanner?,
    val footnotes: List<String>,
    val hubAddress: String,
    val inFlight: Int,
)

@Immutable
data class RequestRow(
    val id: Long,
    val time: String,
    val agentLabel: String,
    val agentKey: String,
    val hueIdx: Int,
    val modelAsked: String,
    val line2: MaskedText,
    val providerIcon: String,
    val effort: String,
    val live: Boolean,
    val dot: DotKind,
    val metricsLine1: List<String>,
    val speedText: String?,
    val costText: String?,
    val saveText: String?,
    val contentAtMs: Long,
    val errorText: String?,
    val rerouteText: String?,
    val canceled: Boolean,
    val sessionKey: String,
    val sessionTitle: String,
    val route: RouteItem,
)

@Immutable
data class RequestsModel(
    val filter: ReqFilter,
    val day: String?,
    val bySession: Boolean,
    val rows: List<RequestRow>,
    val keptCount: Int,
    val todayCount: Int,
    val days: List<String>,
    val cut: Boolean,
)

@Immutable
data class AcctSeatRow(
    val id: String,
    val label: MaskedText,
    val line2: String?,
    val tally: String,
    val rest: String?,
    val dot: DotKind,
)

@Immutable
data class AcctProviderCard(
    val id: String,
    val name: MaskedText,
    val icon: String,
    val seats: List<AcctSeatRow>,
)

@Immutable
data class SessionBar(
    val key: String,
    val agent: String,
    val sessionId: String,
    val title: String,
    val tokens: Int,
    val window: Int,
    val prompt: PromptInfo?,
    val lastMs: Long,
    val live: Boolean,
)

@Immutable
data class ContextView(
    val sessions: List<SessionBar>,
    val selectedKey: String?,
    val selectedTitle: String,
    val prompt: PromptInfo?,
    val window: Int,
    val promptIsPrevious: Boolean,
    val points: List<ContextPoint>,
    val selectedIndex: Int,
    val breadcrumb: String,
    val turns: Int,
    val gone: Boolean,
)

@Immutable
data class GroupsState(
    val groups: List<RoutingGroupItem> = emptyList(),
    val availableModels: List<GroupModelRef> = emptyList(),
    val loaded: Boolean = false,
)
