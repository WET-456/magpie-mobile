package com.magpie.mobile.ui.routing

import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RouteTry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface NodeAnchorRef {
    data class Agent(val id: String) : NodeAnchorRef
    data object HubIn : NodeAnchorRef
    data object HubOut : NodeAnchorRef
    data class Provider(val id: String) : NodeAnchorRef
    data class Seat(val id: String) : NodeAnchorRef
}

/**
 * Plain non-Compose-state sprite object mutated directly and read only inside the single
 * Routing Canvas draw pass so 60fps animation causes zero recompositions.
 */
class ActiveFlight(
    val routeId: Long,
    val agentId: String,
    val legs: List<Pair<NodeAnchorRef, NodeAnchorRef>>,
    val startedAtMs: Long,
    val durationMs: Long,
    val packetKind: PacketVisualKind,
    val isReroute: Boolean = false,
) {
    var carrierBornAtMs: Long = startedAtMs
    var carrierLeavingAtMs: Long? = null
    var smoothedAimDeg: Float = 0f
    var lastFacingLeft: Boolean = false
    var finished: Boolean = false
}

class HeldPacket(
    val routeId: Long,
    val agentId: String,
    val anchor: NodeAnchorRef,
    val kind: PacketVisualKind,
    val sinceMs: Long,
)

class CardTickEffect(
    val startedAtMs: Long,
)

class AccountFailureTag(
    val text: String,
    val startedAtMs: Long,
) {
    companion object {
        const val DURATION_MS = 1800L
    }
}

private interface RouteSource {
    fun current(routeId: Long): RouteItem?
    suspend fun awaitNextTryOrDone(routeId: Long, index: Int)
    suspend fun awaitTrySettled(routeId: Long, index: Int, tr: RouteTry)
    suspend fun awaitRouteDone(routeId: Long)
    suspend fun awaitHubQueue(route: RouteItem)
}

/**
 * Portrait-stage routing flight director matching desktop Magpie's `play(id)` + `全部重放`:
 * - Animates real live gateway routes and real recorded replays only (zero fake demo loops).
 * - Uses portrait-stage anchor refs (`Agent`, `HubIn`, `HubOut`, `Provider`, `Seat`).
 * - Caps concurrent carriers at [MAX_ALOFT] and total sprites at [MAX_SPRITES].
 */
class RouteFlightDirector(
    private val scope: CoroutineScope,
    private val reducedMotion: () -> Boolean,
) {
    private val latestRoutes = MutableStateFlow<Map<Long, RouteItem>>(emptyMap())
    private val seenIds = LinkedHashSet<Long>()
    private var primed = false
    private var replayJob: Job? = null

    private val _replaying = MutableStateFlow(false)
    val replaying: StateFlow<Boolean> = _replaying.asStateFlow()

    private val _replayRoutes = MutableStateFlow<List<RouteItem>?>(null)
    val replayRoutes: StateFlow<List<RouteItem>?> = _replayRoutes.asStateFlow()

    val flights: MutableList<ActiveFlight> = mutableListOf()
    val heldPackets: MutableList<HeldPacket> = mutableListOf()
    val cardTicks: MutableMap<String, CardTickEffect> = mutableMapOf()
    val failureTags: MutableMap<String, AccountFailureTag> = mutableMapOf()
    val liveWires: MutableSet<String> = mutableSetOf()
    val rerouteWires: MutableSet<String> = mutableSetOf()
    val activeWireHue: MutableMap<String, String> = mutableMapOf()

    @Volatile
    var hasActiveVisuals: Boolean = false
        private set

    private val liveSource = object : RouteSource {
        override fun current(routeId: Long): RouteItem? = latestRoutes.value[routeId]

        override suspend fun awaitNextTryOrDone(routeId: Long, index: Int) {
            latestRoutes.first { map ->
                val cur = map[routeId]
                cur == null || cur.tries.size > index || cur.done
            }
        }

        override suspend fun awaitTrySettled(routeId: Long, index: Int, tr: RouteTry) {
            if (tr.done) return
            latestRoutes.first { map ->
                val cur = map[routeId]
                cur == null || cur.tries.getOrNull(index)?.done == true || cur.done
            }
        }

        override suspend fun awaitRouteDone(routeId: Long) {
            latestRoutes.first { map ->
                val cur = map[routeId]
                cur == null || cur.done
            }
        }

        override suspend fun awaitHubQueue(route: RouteItem) = Unit
    }

    fun onRoutesUpdated(routes: List<RouteItem>, nowMs: Long) {
        val byId = routes.associateBy { it.id }
        latestRoutes.value = byId

        // Mark already-completed routes as seen on initial mount so historical calls never auto-replay.
        if (!primed) {
            primed = true
            routes.filter { it.done }.forEach { seenIds.add(it.id) }
        }

        val toStart = routes
            .filter { it.id > 0L && it.id !in seenIds }
            .sortedBy { it.id }
            .takeLast(MAX_ALOFT)

        for (r in toStart) {
            seenIds.add(r.id)
            if (seenIds.size > 160) {
                val oldest = seenIds.firstOrNull()
                if (oldest != null) seenIds.remove(oldest)
            }
            scope.launch { playRoute(r.id, liveSource) }
        }
        prune(nowMs)
    }

    /**
     * Replays up to the 12 newest completed real routes from the current `请求` filter,
     * oldest first, using real compressed start gaps (`clamp(dt * 0.1, 350ms, 900ms)`).
     */
    fun replay(routes: List<RouteItem>) {
        stopReplay()
        val chosen = routes
            .filter { it.done && it.id > 0L }
            .sortedByDescending { it.id }
            .take(12)
            .reversed()
        if (chosen.isEmpty()) return

        val snapshotMap = chosen.associateBy { it.id }
        val replaySource = object : RouteSource {
            override fun current(routeId: Long): RouteItem? = snapshotMap[routeId]
            override suspend fun awaitNextTryOrDone(routeId: Long, index: Int) = Unit
            override suspend fun awaitTrySettled(routeId: Long, index: Int, tr: RouteTry) {
                val holdMs = if (reducedMotion()) 450L else (tr.ms * 0.08).toLong().coerceIn(350L, 1600L)
                delay(holdMs)
            }
            override suspend fun awaitRouteDone(routeId: Long) = Unit
            override suspend fun awaitHubQueue(route: RouteItem) {
                val q = if (reducedMotion()) 0L else (route.queued * 0.08).toLong().coerceIn(0L, 600L)
                if (q > 0L) delay(q)
            }
        }

        _replayRoutes.value = chosen
        _replaying.value = true
        hasActiveVisuals = true

        replayJob = scope.launch {
            try {
                val jobs = mutableListOf<Job>()
                var prevStartMs: Long? = null
                for (r in chosen) {
                    val startMs = parseGoTime(r.time)?.toEpochMilli()
                    if (prevStartMs != null) {
                        val gap = if (reducedMotion()) {
                            600L
                        } else if (startMs != null) {
                            ((startMs - prevStartMs) * 0.1).toLong().coerceIn(350L, 900L)
                        } else {
                            520L
                        }
                        delay(gap)
                    }
                    prevStartMs = startMs
                    jobs.add(launch { playRoute(r.id, replaySource) })
                }
                jobs.forEach { it.join() }
                delay(400L)
            } finally {
                _replaying.value = false
                _replayRoutes.value = null
                prune(System.currentTimeMillis())
            }
        }
    }

    fun stopReplay() {
        replayJob?.cancel()
        replayJob = null
        if (_replaying.value || _replayRoutes.value != null) {
            _replaying.value = false
            _replayRoutes.value = null
        }
        prune(System.currentTimeMillis())
    }

    fun prune(nowMs: Long) {
        flights.removeAll { f ->
            f.finished && (f.carrierLeavingAtMs == null || nowMs - (f.carrierLeavingAtMs ?: nowMs) > 500L)
        }
        cardTicks.entries.removeAll { nowMs - it.value.startedAtMs > 440L }
        failureTags.entries.removeAll { nowMs - it.value.startedAtMs > AccountFailureTag.DURATION_MS + 100L }
        hasActiveVisuals = flights.isNotEmpty() || heldPackets.isNotEmpty() || cardTicks.isNotEmpty() ||
            failureTags.isNotEmpty() || _replaying.value
    }

    private fun triggerTick(key: String) {
        cardTicks[key] = CardTickEffect(System.currentTimeMillis())
        hasActiveVisuals = true
    }

    private fun addFlight(flight: ActiveFlight) {
        val activeCarriers = flights.filter { it.carrierLeavingAtMs == null }
        if (activeCarriers.size >= MAX_ALOFT) {
            activeCarriers.firstOrNull()?.carrierLeavingAtMs = System.currentTimeMillis()
        }
        while (flights.size >= MAX_SPRITES) {
            flights.removeAt(0)
        }
        flights.add(flight)
        hasActiveVisuals = true
    }

    private suspend fun flyAndAwait(
        routeId: Long,
        agentId: String,
        legs: List<Pair<NodeAnchorRef, NodeAnchorRef>>,
        durationMs: Long,
        kind: PacketVisualKind,
        isReroute: Boolean = false,
    ): ActiveFlight {
        val actualMs = if (reducedMotion()) 0L else durationMs
        val now = System.currentTimeMillis()
        val flight = ActiveFlight(
            routeId = routeId,
            agentId = agentId,
            legs = legs,
            startedAtMs = now,
            durationMs = actualMs,
            packetKind = kind,
            isReroute = isReroute,
        )
        addFlight(flight)
        if (actualMs > 0L) delay(actualMs)
        flight.finished = true
        flight.carrierLeavingAtMs = System.currentTimeMillis()
        return flight
    }

    private suspend fun playRoute(routeId: Long, source: RouteSource) {
        val initial = source.current(routeId) ?: return
        val agentId = shortRouteCaller(initial)
        val agentWireKey = "agent:$agentId"
        liveWires.add(agentWireKey)
        activeWireHue[agentWireKey] = agentId

        var heldAtHub: HeldPacket? = null
        var atHub = false
        try {
            triggerTick(agentWireKey)

            // Step 1: Agent -> HubIn (620ms)
            flyAndAwait(
                routeId = routeId,
                agentId = agentId,
                legs = listOf(NodeAnchorRef.Agent(agentId) to NodeAnchorRef.HubIn),
                durationMs = 620L,
                kind = PacketVisualKind.REQUEST,
            )
            triggerTick("hub")
            atHub = true
            source.awaitHubQueue(initial)

            if (initial.tries.isEmpty() && !initial.done) {
                heldAtHub = HeldPacket(routeId, agentId, NodeAnchorRef.HubIn, PacketVisualKind.REQUEST, System.currentTimeMillis())
                heldPackets.add(heldAtHub)
                hasActiveVisuals = true
            }

            var i = 0
            while (true) {
                val r = source.current(routeId) ?: break
                if (i >= r.tries.size) {
                    if (r.done) break
                    source.awaitNextTryOrDone(routeId, i)
                    continue
                }

                val tr = r.tries[i]
                val seatId = seatKeyOf(r, tr)
                val seatWireKey = "seat:$seatId"
                liveWires.add(seatWireKey)
                activeWireHue[seatWireKey] = agentId
                val isReroute = i > 0
                if (isReroute) rerouteWires.add(seatWireKey)

                if (heldAtHub != null) {
                    heldPackets.remove(heldAtHub)
                    heldAtHub = null
                }
                if (atHub) triggerTick("hub")

                // Step 2: HubOut -> Seat(seatId) along descent + rail + stub (1100ms)
                flyAndAwait(
                    routeId = routeId,
                    agentId = agentId,
                    legs = listOf(NodeAnchorRef.HubOut to NodeAnchorRef.Seat(seatId)),
                    durationMs = 1100L,
                    kind = PacketVisualKind.REQUEST,
                    isReroute = isReroute,
                )
                rerouteWires.remove(seatWireKey)
                atHub = false

                // Hold at junction dot while awaiting answer
                val heldAtSeat = HeldPacket(routeId, agentId, NodeAnchorRef.Seat(seatId), PacketVisualKind.REQUEST, System.currentTimeMillis())
                heldPackets.add(heldAtSeat)
                hasActiveVisuals = true

                source.awaitTrySettled(routeId, i, tr)
                heldPackets.remove(heldAtSeat)

                val afterTry = source.current(routeId) ?: break
                val settledTry = afterTry.tries.getOrNull(i) ?: tr
                val ok = isTryOk(settledTry)

                if (ok) {
                    if (!afterTry.done) {
                        source.awaitRouteDone(routeId)
                    }
                    // Step 3: Reply hollow ring returns Seat -> HubOut -> HubIn -> Agent (1500ms)
                    flyAndAwait(
                        routeId = routeId,
                        agentId = agentId,
                        legs = listOf(
                            NodeAnchorRef.Seat(seatId) to NodeAnchorRef.HubOut,
                            NodeAnchorRef.HubIn to NodeAnchorRef.Agent(agentId),
                        ),
                        durationMs = 1500L,
                        kind = PacketVisualKind.REPLY,
                    )
                    triggerTick(agentWireKey)
                    liveWires.remove(seatWireKey)
                    break
                } else {
                    // Step 4: Failed try -> shake seat card + 1800ms red tag
                    val tagText = buildString {
                        if (settledTry.status > 0) append(settledTry.status)
                        val word = failWordZh(settledTry.fail, settledTry.status)
                        if (word.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(word)
                        }
                    }.ifBlank { "失败" }
                    failureTags[seatId] = AccountFailureTag(tagText, System.currentTimeMillis())
                    hasActiveVisuals = true

                    val hasMoreTries = afterTry.tries.size > i + 1 || !afterTry.done
                    if (!hasMoreTries) {
                        // Step 5: Final failure returns home in 1350ms
                        flyAndAwait(
                            routeId = routeId,
                            agentId = agentId,
                            legs = listOf(
                                NodeAnchorRef.Seat(seatId) to NodeAnchorRef.HubOut,
                                NodeAnchorRef.HubIn to NodeAnchorRef.Agent(agentId),
                            ),
                            durationMs = 1350L,
                            kind = PacketVisualKind.ERROR,
                        )
                        triggerTick(agentWireKey)
                        liveWires.remove(seatWireKey)
                        break
                    } else {
                        // Error returns Seat -> HubOut (620ms), then continues to next try
                        flyAndAwait(
                            routeId = routeId,
                            agentId = agentId,
                            legs = listOf(NodeAnchorRef.Seat(seatId) to NodeAnchorRef.HubOut),
                            durationMs = 620L,
                            kind = PacketVisualKind.ERROR,
                        )
                        liveWires.remove(seatWireKey)
                        triggerTick("hub")
                        atHub = true
                        heldAtHub = HeldPacket(routeId, agentId, NodeAnchorRef.HubOut, PacketVisualKind.REQUEST, System.currentTimeMillis())
                        heldPackets.add(heldAtHub)
                        i++
                    }
                }
            }
        } finally {
            if (heldAtHub != null) heldPackets.remove(heldAtHub)
            liveWires.remove(agentWireKey)
            prune(System.currentTimeMillis())
        }
    }

    companion object {
        private const val MAX_ALOFT = 4
        private const val MAX_SPRITES = 12
    }
}

internal fun shortRouteCaller(r: RouteItem): String {
    val raw = r.callerKeyName.ifBlank { r.agent.ifBlank { r.clientName.ifBlank { "Agent" } } }
    return raw.removePrefix("mobile-").trim().ifBlank { "Agent" }
}

internal fun shortRouteProvider(raw: String): String =
    raw.substringBefore('/').substringBefore(':').trim().ifBlank { "Provider" }

internal fun seatKeyOf(r: RouteItem, tr: RouteTry): String =
    tr.id.ifBlank { tr.model.ifBlank { r.provider.ifBlank { r.model } } }

internal fun isTryOk(tr: RouteTry): Boolean =
    tr.error.isBlank() && tr.fail.isBlank() && (tr.status in 200..299 || (tr.status == 0 && tr.done))
