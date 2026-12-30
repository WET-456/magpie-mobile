package com.magpie.mobile.ui.routing

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.UnfoldLess
import androidx.compose.material.icons.outlined.UnfoldMore
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.R
import com.magpie.mobile.agents.MobileAgentCatalog
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieIcon
import com.magpie.mobile.ui.components.MobileAgentIcon
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlin.math.PI
import kotlin.math.sin

/**
 * Portrait-first Live Routing Stage implementing the Opus 5.5 desktop-narrow-window blueprint:
 * - Idle / Down: pure 56dp squircle Magpie app-icon tile (`0.6dp` hairline border) + status text,
 *   zero synthetic demo animations and zero running frame loops.
 * - Live / Replay: top summary banner -> upper two-column zone (stacked Agent cards left, Magpie
 *   hub right) -> dotted descent sweeping left to primary vertical rail -> collapsible Provider
 *   cards with secondary rail, colored junction dots, and nested Account/Key cards showing live
 *   `回答中… · 24 B` progress -> footnotes.
 * - Zero scroll-time recomposition: stage-local [AnchorTable] and [StagePaths] are read strictly
 *   inside draw lambdas, and `withFrameMillis` runs only while animations are active.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PortraitRoutingStage(
    model: StageModel,
    director: RouteFlightDirector,
    collapsedProviders: Set<String>,
    onToggleProvider: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val motionSpec = MaterialTheme.motionScheme.defaultSpatialSpec<androidx.compose.ui.unit.IntSize>()
    val isLiveOrReplay = model.mode == StageMode.Live || model.mode == StageMode.Replay

    MagpieCard(cornerRadius = 22.dp, modifier = modifier) {
        AnimatedContent(
            targetState = isLiveOrReplay,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                } else {
                    (fadeIn(tween(180)) togetherWith fadeOut(tween(120))) using
                        SizeTransform(clip = false) { _, _ -> motionSpec }
                }
            },
            label = "routing_stage_mode",
        ) { active ->
            if (!active) {
                IdleHub(
                    gatewayReady = model.mode != StageMode.Down,
                    address = model.hubAddress,
                )
            } else {
                LivePortraitStageContent(
                    model = model,
                    director = director,
                    reducedMotion = reducedMotion,
                    collapsedProviders = collapsedProviders,
                    onToggleProvider = onToggleProvider,
                )
            }
        }
    }
}

@Composable
fun IdleHub(
    gatewayReady: Boolean,
    address: String,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val tileShape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 188.dp)
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(tileShape)
                    .background(c.card)
                    .border(0.6.dp, c.line, tileShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_stat_magpie),
                    contentDescription = "Magpie",
                    colorFilter = ColorFilter.tint(if (gatewayReady) c.fg else c.muted),
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (gatewayReady) "等待调用" else "等待本机网关启动…",
                color = c.fg,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (gatewayReady) "Agent 发起请求后将在此实时呈现路由轨迹" else address,
                color = c.muted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun LivePortraitStageContent(
    model: StageModel,
    director: RouteFlightDirector,
    reducedMotion: Boolean,
    collapsedProviders: Set<String>,
    onToggleProvider: (String) -> Unit,
) {
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    val flierPaths = remember { MagpieFlierPaths() }
    val anchors = remember { AnchorTable() }
    val stagePaths = remember { StagePaths() }
    var stageCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var bannerExpanded by rememberSaveable { mutableStateOf(false) }

    // Retain only currently visible anchor keys
    LaunchedEffect(model.agents, model.providers, collapsedProviders) {
        val keys = HashSet<String>()
        keys.add("hubTile")
        keys.add("hubLabels")
        keys.add("upperZone")
        model.agents.forEach { keys.add("agent:${it.id}") }
        model.providers.forEach { p ->
            keys.add("prov:${p.id}")
            if (p.id !in collapsedProviders) {
                p.seats.forEach { s -> keys.add("seat:${s.seatId}") }
            }
        }
        anchors.retain(keys)
    }

    // Single frame clock active ONLY when live calls, replay, or lingering sprites exist
    val frameClock = remember { mutableLongStateOf(System.currentTimeMillis()) }
    val needsAnim = !reducedMotion && (model.inFlight > 0 || model.mode == StageMode.Replay || director.hasActiveVisuals)
    LaunchedEffect(needsAnim) {
        if (!needsAnim) {
            frameClock.longValue = System.currentTimeMillis()
            return@LaunchedEffect
        }
        while (true) {
            withFrameMillis {
                val now = System.currentTimeMillis()
                frameClock.longValue = now
                director.prune(now)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // 1. Summary banner
        model.banner?.let { banner ->
            StageBannerBlock(
                banner = banner,
                isReplay = model.mode == StageMode.Replay,
                expanded = bannerExpanded || banner.singleSeat,
                canToggle = !banner.singleSeat,
                onToggle = { bannerExpanded = !bannerExpanded },
            )
        }

        // 2. Two-zone interactive canvas stage (stage-local anchors + background wires + foreground fliers)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .onPlaced { stageCoords = it }
                .drawBehind {
                    val ver = anchors.version.intValue
                    val now = frameClock.longValue
                    stagePaths.ensureVersion(ver)
                    val dashPhase = activeDashPhasePx(now, density, reducedMotion)
                    val railX = 6.dp.toPx()
                    val subRailX = 26.dp.toPx()
                    val cornerR = 10.dp.toPx()

                    val hubTileRect = anchors["hubTile"]
                    val hubLabelsRect = anchors["hubLabels"]
                    val upperRect = anchors["upperZone"]

                    if (hubTileRect != null) {
                        val hubIn = Offset(hubTileRect.left - 4.dp.toPx(), hubTileRect.center.y)
                        val hubOut = Offset(
                            hubTileRect.center.x,
                            (hubLabelsRect?.bottom ?: hubTileRect.bottom) + 6.dp.toPx(),
                        )

                        // A. Upper Agent -> Hub dotted Bézier connectors
                        for (agent in model.agents) {
                            val aRect = anchors["agent:${agent.id}"] ?: continue
                            val start = Offset(aRect.right, aRect.center.y)
                            val wireKey = "agent:${agent.id}"
                            val isLive = wireKey in director.liveWires || model.inFlight > 0
                            val wireColor = if (isLive) {
                                agentHueForIndex(agent.hueIdx, c.isDark).copy(alpha = 0.90f)
                            } else {
                                palette.connectorIdle
                            }
                            val path = stagePaths.getOrPutPath("a2h:${agent.id}") {
                                routeBezierPath(start, hubIn)
                            }
                            drawDottedPath(
                                path = path,
                                color = wireColor,
                                strokeDp = 1.2f,
                                dashPhasePx = if (isLive) dashPhase else 0f,
                            )
                        }

                        // B. Hub -> Descent -> Primary rail -> Providers -> Secondary rails -> Junction dots
                        val descentY = (upperRect?.bottom ?: (hubOut.y + 8.dp.toPx())) + 10.dp.toPx()
                        val providerRects = model.providers.mapNotNull { p ->
                            anchors["prov:${p.id}"]?.let { p to it }
                        }

                        if (providerRects.isNotEmpty()) {
                            val lastProvCy = providerRects.last().second.center.y
                            val anyLiveDown = director.liveWires.any { it.startsWith("seat:") } || model.inFlight > 0
                            val descentPath = stagePaths.getOrPutPath("descent") {
                                buildDescentAndPrimaryRailPath(
                                    hubOut = hubOut,
                                    descentY = descentY,
                                    railX = railX,
                                    railBottomY = lastProvCy,
                                    cornerRadiusPx = cornerR,
                                )
                            }
                            val descentColor = if (anyLiveDown) {
                                val leadHue = model.agents.firstOrNull()?.let { agentHueForIndex(it.hueIdx, c.isDark) }
                                    ?: palette.railIdle
                                leadHue.copy(alpha = 0.80f)
                            } else {
                                palette.railIdle
                            }
                            drawDottedPath(
                                path = descentPath,
                                color = descentColor,
                                strokeDp = 1.2f,
                                dashPhasePx = if (anyLiveDown) dashPhase else 0f,
                            )

                            for ((prov, pRect) in providerRects) {
                                val provCy = pRect.center.y
                                // Branch tick railX -> provider card left
                                val tickPath = stagePaths.getOrPutPath("tick:${prov.id}") {
                                    androidx.compose.ui.graphics.Path().apply {
                                        moveTo(railX, provCy)
                                        lineTo(pRect.left, provCy)
                                    }
                                }
                                drawDottedPath(path = tickPath, color = palette.railIdle, strokeDp = 1.2f)

                                if (prov.id in collapsedProviders) continue
                                val seatRects = prov.seats.mapNotNull { s ->
                                    anchors["seat:${s.seatId}"]?.let { s to it }
                                }
                                if (seatRects.isEmpty()) continue

                                // Secondary vertical rail from provider header bottom down to last seat center
                                val secPath = stagePaths.getOrPutPath("sec:${prov.id}") {
                                    androidx.compose.ui.graphics.Path().apply {
                                        moveTo(subRailX, pRect.bottom)
                                        lineTo(subRailX, seatRects.last().second.center.y)
                                    }
                                }
                                drawDottedPath(path = secPath, color = palette.railIdle, strokeDp = 1.2f)

                                for ((seat, sRect) in seatRects) {
                                    val seatCy = sRect.center.y
                                    val seatWireKey = "seat:${seat.seatId}"
                                    val isReroute = seatWireKey in director.rerouteWires
                                    val isLiveSeat = seatWireKey in director.liveWires || seat.state == SeatState.Live

                                    // Register full hub->seat PathMeasure for carrier flights
                                    val fullPath = stagePaths.getOrPutPath("h2s:${seat.seatId}") {
                                        buildHubToSeatPath(
                                            hubOut = hubOut,
                                            descentY = descentY,
                                            railX = railX,
                                            providerCy = provCy,
                                            subRailX = subRailX,
                                            seatCy = seatCy,
                                            cornerRadiusPx = cornerR,
                                        )
                                    }
                                    if (isReroute) {
                                        drawDottedPath(
                                            path = fullPath,
                                            color = palette.connectorReroute,
                                            strokeDp = 1.5f,
                                            dashPhasePx = dashPhase,
                                        )
                                    }

                                    // Short dotted stub subRailX -> seat card left
                                    val stubPath = stagePaths.getOrPutPath("stub:${seat.seatId}") {
                                        androidx.compose.ui.graphics.Path().apply {
                                            moveTo(subRailX, seatCy)
                                            lineTo(sRect.left, seatCy)
                                        }
                                    }
                                    val dotHue = seat.junctionHueIdx?.let { agentHueForIndex(it, c.isDark) }
                                        ?: director.activeWireHue[seatWireKey]?.let { agentHueColor(it, c.isDark) }
                                    val stubColor = when {
                                        isReroute -> palette.connectorReroute
                                        isLiveSeat && dotHue != null -> dotHue.copy(alpha = 0.85f)
                                        else -> palette.railIdle
                                    }
                                    drawDottedPath(
                                        path = stubPath,
                                        color = stubColor,
                                        strokeDp = if (isReroute) 1.5f else 1.2f,
                                        dashPhasePx = if (isLiveSeat || isReroute) dashPhase else 0f,
                                    )

                                    // Colored junction dot on secondary rail
                                    val junction = Offset(subRailX, seatCy)
                                    val dotColor = dotHue ?: palette.railIdle
                                    if (seat.state == SeatState.Live && !reducedMotion) {
                                        val phase = ((now % 1200L) / 1200f)
                                        val haloR = (4.5f + 4.5f * phase).dp.toPx()
                                        val haloAlpha = (0.35f * (1f - phase)).coerceIn(0f, 0.35f)
                                        drawCircle(color = dotColor.copy(alpha = haloAlpha), radius = haloR, center = junction)
                                    }
                                    val baseAlpha = if (seat.state == SeatState.Live) 1f else if (dotHue != null) 0.70f else 0.55f
                                    drawCircle(color = c.card, radius = 6.dp.toPx(), center = junction)
                                    drawCircle(color = dotColor.copy(alpha = baseAlpha), radius = 4.5.dp.toPx(), center = junction)
                                }
                            }
                        }
                    }
                }
                .drawWithContent {
                    drawContent()
                    if (reducedMotion) return@drawWithContent
                    val ver = anchors.version.intValue
                    val now = frameClock.longValue
                    stagePaths.ensureVersion(ver)
                    val subRailX = 26.dp.toPx()
                    val hubTileRect = anchors["hubTile"] ?: return@drawWithContent
                    val hubLabelsRect = anchors["hubLabels"]
                    val hubIn = Offset(hubTileRect.left - 4.dp.toPx(), hubTileRect.center.y)
                    val hubOut = Offset(
                        hubTileRect.center.x,
                        (hubLabelsRect?.bottom ?: hubTileRect.bottom) + 6.dp.toPx(),
                    )

                    fun resolvePoint(ref: NodeAnchorRef): Offset? = when (ref) {
                        is NodeAnchorRef.Agent -> anchors["agent:${ref.id}"]?.let { Offset(it.right, it.center.y) }
                        NodeAnchorRef.HubIn -> hubIn
                        NodeAnchorRef.HubOut -> hubOut
                        is NodeAnchorRef.Provider -> anchors["prov:${ref.id}"]?.let { Offset(6.dp.toPx(), it.center.y) }
                        is NodeAnchorRef.Seat -> anchors["seat:${ref.id}"]?.let { Offset(subRailX, it.center.y) }
                    }

                    fun sampleLeg(from: NodeAnchorRef, to: NodeAnchorRef, u: Float): Pair<Offset, Offset>? {
                        return when {
                            from is NodeAnchorRef.Agent && to == NodeAnchorRef.HubIn ->
                                stagePaths.sample("a2h:${from.id}", u, reverse = false)
                            from == NodeAnchorRef.HubIn && to is NodeAnchorRef.Agent ->
                                stagePaths.sample("a2h:${to.id}", u, reverse = true)
                            from == NodeAnchorRef.HubOut && to is NodeAnchorRef.Seat ->
                                stagePaths.sample("h2s:${to.id}", u, reverse = false)
                            from is NodeAnchorRef.Seat && to == NodeAnchorRef.HubOut ->
                                stagePaths.sample("h2s:${from.id}", u, reverse = true)
                            else -> {
                                val a = resolvePoint(from) ?: return null
                                val b = resolvePoint(to) ?: return null
                                samplePolyLegs(listOf(a to b), u, 8.dp.toPx())
                            }
                        }
                    }

                    // Held packets (waiting at hub or awaiting seat response)
                    for (hp in director.heldPackets) {
                        val pt = resolvePoint(hp.anchor) ?: continue
                        val pulse = 0.72f + 0.28f * sin((now - hp.sinceMs) / 360.0 * PI).toFloat()
                        drawRoutePacket(
                            center = pt,
                            agentColor = agentHueColor(hp.agentId, c.isDark),
                            cardColor = c.card,
                            errorColor = c.red,
                            kind = hp.kind,
                            alpha = pulse,
                        )
                    }

                    // Active flights + carrier Magpie bird
                    for (f in director.flights) {
                        val rawK = if (f.durationMs <= 0L) 1f else ((now - f.startedAtMs).toFloat() / f.durationMs).coerceIn(0f, 1f)
                        val eased = cosineEase(rawK)
                        val legCount = f.legs.size
                        if (legCount == 0) continue
                        val scaled = eased * legCount
                        val legIdx = scaled.toInt().coerceIn(0, legCount - 1)
                        val localT = (scaled - legIdx).coerceIn(0f, 1f)
                        val (fromRef, toRef) = f.legs[legIdx]
                        val sampled = sampleLeg(fromRef, toRef, localT) ?: continue
                        val (pt, tangent) = sampled

                        f.lastFacingLeft = resolveFacingLeft(tangent, f.lastFacingLeft)
                        val aim = tangentToAimDeg(tangent)
                        f.smoothedAimDeg += (aim - f.smoothedAimDeg) * 0.22f

                        val agentColor = agentHueColor(f.agentId, c.isDark)
                        if (!f.finished) {
                            drawRoutePacket(
                                center = pt,
                                agentColor = agentColor,
                                cardColor = c.card,
                                errorColor = c.red,
                                kind = f.packetKind,
                            )
                        }
                        drawMagpieFlier(
                            paths = flierPaths,
                            anchor = pt,
                            headingDeg = f.smoothedAimDeg,
                            facingLeft = f.lastFacingLeft,
                            nowMs = now,
                            bornAtMs = f.carrierBornAtMs,
                            leavingAtMs = f.carrierLeavingAtMs,
                            bodyColor = c.fg,
                            cardColor = c.card,
                            reducedMotion = reducedMotion,
                        )
                    }
                },
        ) {
            val agentColWidth = (maxWidth * 0.54f).coerceIn(152.dp, 212.dp)

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                // UPPER ZONE: Left stacked Agent cards -> Right minimalist Hub tile
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPlaced { c0 ->
                            stageCoords?.let { sc ->
                                anchors.put("upperZone", sc.localBoundingBoxOf(c0, clipBounds = false))
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.width(agentColWidth),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        model.agents.forEach { agent ->
                            StageAgentCard(
                                agent = agent,
                                stageCoords = { stageCoords },
                                anchors = anchors,
                                frameClock = frameClock,
                                director = director,
                            )
                        }
                        if (model.moreAgents > 0) {
                            Text(
                                text = "另外 ${model.moreAgents} 个 Agent",
                                color = c.muted,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(start = 6.dp, top = 2.dp),
                            )
                        }
                    }

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        HubTile(
                            active = model.inFlight > 0 || model.mode == StageMode.Replay,
                            address = model.hubAddress,
                            stageCoords = { stageCoords },
                            anchors = anchors,
                            frameClock = frameClock,
                            director = director,
                        )
                    }
                }

                // LOWER ZONE: Left dotted rail -> Collapsible Provider cards -> Nested Account/Key cards
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    model.providers.forEach { prov ->
                        ProviderGroup(
                            provider = prov,
                            expanded = prov.id !in collapsedProviders,
                            onToggle = { onToggleProvider(prov.id) },
                            stageCoords = { stageCoords },
                            anchors = anchors,
                            frameClock = frameClock,
                            director = director,
                        )
                    }
                    if (model.moreProviders > 0) {
                        Text(
                            text = "另外 ${model.moreProviders} 个供应商",
                            color = c.muted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(start = 18.dp),
                        )
                    }
                }
            }
        }

        // 3. Single-seat provider footnotes
        if (model.footnotes.isNotEmpty()) {
            MagpieCardDivider(indentStart = 12.dp, indentEnd = 12.dp)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                model.footnotes.forEach { note ->
                    Text(
                        text = note,
                        color = c.fg2,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StageBannerBlock(
    banner: StageBanner,
    isReplay: Boolean,
    expanded: Boolean,
    canToggle: Boolean,
    onToggle: () -> Unit,
) {
    val c = MagpieTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isReplay) {
                Text(
                    text = "重放 · ",
                    color = c.muted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            MaskedSpan(
                text = banner.provider,
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = c.fg,
            )
            Text(
                text = " · 启用 ${banner.enabled} 个 · ${banner.agentsSending} 个 Agent 同时在发" +
                    if (banner.moreProviders > 0) " +${banner.moreProviders}" else "",
                color = c.fg2,
                fontSize = 13.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (canToggle) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggle)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.UnfoldLess else Icons.Outlined.UnfoldMore,
                        contentDescription = if (expanded) "收起" else "展开",
                        tint = c.fg2,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        text = if (expanded) "收起" else "展开",
                        color = c.fg2,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        if (expanded) {
            Text(
                text = banner.explain,
                color = c.fg2,
                fontSize = 12.5.sp,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun StageAgentCard(
    agent: StageAgent,
    stageCoords: () -> LayoutCoordinates?,
    anchors: AnchorTable,
    frameClock: LongState,
    director: RouteFlightDirector,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val hue = agentHueForIndex(agent.hueIdx, c.isDark)
    val spec = remember(agent.agentKey) {
        MobileAgentCatalog.all.firstOrNull { it.id == agent.agentKey || agent.agentKey.contains(it.id) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .onPlaced { coords ->
                stageCoords()?.let { sc ->
                    anchors.put("agent:${agent.id}", sc.localBoundingBoxOf(coords, clipBounds = false))
                }
            }
            .graphicsLayer {
                val tick = director.cardTicks["agent:${agent.id}"]
                if (tick != null) {
                    val dt = frameClock.longValue - tick.startedAtMs
                    if (dt in 0L..400L) {
                        val s = 1f + 0.04f * sin((dt / 400.0) * PI).toFloat()
                        scaleX = s
                        scaleY = s
                    }
                }
            }
            .clip(shape)
            .background(c.card)
            .border(0.6.dp, c.line, shape)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (spec != null) {
            MobileAgentIcon(
                iconRes = spec.iconRes,
                installedPackage = null,
                accent = Color(spec.accentHex),
                size = 18.dp,
            )
        } else {
            Image(
                painter = painterResource(R.drawable.ic_stat_magpie),
                contentDescription = null,
                colorFilter = ColorFilter.tint(c.fg),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(hue),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = agent.label,
                color = c.fg,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val modelDesc = buildString {
            append(agent.modelLine)
            if (agent.effort.isNotBlank()) append(" · ").append(agent.effort)
        }
        if (modelDesc.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = modelDesc,
                color = c.muted,
                fontSize = 10.5.sp,
                fontFamily = MagpieMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HubTile(
    active: Boolean,
    address: String,
    stageCoords: () -> LayoutCoordinates?,
    anchors: AnchorTable,
    frameClock: LongState,
    director: RouteFlightDirector,
) {
    val c = MagpieTheme.colors
    val tileShape = RoundedCornerShape(16.dp)
    val borderColor = if (active) c.accent.copy(alpha = 0.72f) else c.line

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .padding(start = 6.dp)
            .graphicsLayer {
                val tick = director.cardTicks["hub"]
                if (tick != null) {
                    val dt = frameClock.longValue - tick.startedAtMs
                    if (dt in 0L..400L) {
                        val s = 1f + 0.04f * sin((dt / 400.0) * PI).toFloat()
                        scaleX = s
                        scaleY = s
                    }
                }
            },
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .onPlaced { coords ->
                    stageCoords()?.let { sc ->
                        anchors.put("hubTile", sc.localBoundingBoxOf(coords, clipBounds = false))
                    }
                }
                .clip(tileShape)
                .background(c.card)
                .border(0.6.dp, borderColor, tileShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_stat_magpie),
                contentDescription = "Magpie",
                colorFilter = ColorFilter.tint(c.fg),
                modifier = Modifier.size(30.dp),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(top = 4.dp)
                .onPlaced { coords ->
                    stageCoords()?.let { sc ->
                        anchors.put("hubLabels", sc.localBoundingBoxOf(coords, clipBounds = false))
                    }
                },
        ) {
            Text(
                text = "magpie",
                color = c.fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = address.removePrefix("http://").removePrefix("https://"),
                color = c.muted,
                fontSize = 10.5.sp,
                fontFamily = MagpieMono,
            )
        }
    }
}

@Composable
private fun ProviderGroup(
    provider: StageProvider,
    expanded: Boolean,
    onToggle: () -> Unit,
    stageCoords: () -> LayoutCoordinates?,
    anchors: AnchorTable,
    frameClock: LongState,
    director: RouteFlightDirector,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(14.dp)

    Column(modifier = Modifier.fillMaxWidth()) {
        // Provider header card (indented 18dp from stage left to leave space for primary rail)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp)
                .onPlaced { coords ->
                    stageCoords()?.let { sc ->
                        anchors.put("prov:${provider.id}", sc.localBoundingBoxOf(coords, clipBounds = false))
                    }
                }
                .clip(shape)
                .background(c.card)
                .border(0.6.dp, c.line, shape)
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MagpieIcon(icon = provider.icon, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                MaskedSpan(
                    text = provider.name,
                    style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    color = c.fg,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                MaskedSpan(
                    text = provider.modelRef,
                    style = TextStyle(fontSize = 12.5.sp, fontFamily = MagpieMono),
                    color = c.fg2,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "收起账号" else "展开账号",
                    tint = c.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (expanded) {
            Column(
                modifier = Modifier.padding(top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                provider.seats.forEach { seat ->
                    SeatCard(
                        seat = seat,
                        stageCoords = stageCoords,
                        anchors = anchors,
                        frameClock = frameClock,
                        director = director,
                    )
                }
                if (provider.moreSeats > 0) {
                    Text(
                        text = "另外 ${provider.moreSeats} 个账号",
                        color = c.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 34.dp, top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SeatCard(
    seat: StageSeat,
    stageCoords: () -> LayoutCoordinates?,
    anchors: AnchorTable,
    frameClock: LongState,
    director: RouteFlightDirector,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(14.dp)
    val dotColor = when (seat.state) {
        SeatState.Live -> c.fg
        SeatState.Ok -> c.green
        SeatState.Failed, SeatState.Resting -> c.red
        SeatState.Untried -> c.faint
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 34.dp)
            .onPlaced { coords ->
                stageCoords()?.let { sc ->
                    anchors.put("seat:${seat.seatId}", sc.localBoundingBoxOf(coords, clipBounds = false))
                }
            }
            .graphicsLayer {
                val fail = director.failureTags[seat.seatId]
                if (fail != null) {
                    translationX = shakeOffsetPx(frameClock.longValue, fail.startedAtMs, 3.dp.toPx())
                }
            }
            .clip(shape)
            .background(c.card)
            .border(0.6.dp, c.line, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(Modifier.width(8.dp))
            MagpieIcon(icon = seat.icon, size = 16.dp)
            Spacer(Modifier.width(6.dp))
            MaskedSpan(
                text = seat.name,
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = c.fg,
                modifier = Modifier.weight(0.42f, fill = false),
            )
            if (seat.model.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = seat.model,
                    color = c.fg2,
                    fontSize = 12.sp,
                    fontFamily = MagpieMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(0.58f),
                )
            }
        }
        Text(
            text = seat.line2,
            color = c.fg2,
            fontSize = 12.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = seat.status,
                color = if (seat.statusIsError) c.red else c.fg2,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val failTag = seat.failTag ?: director.failureTags[seat.seatId]?.text
            if (!failTag.isNullOrBlank()) {
                Text(
                    text = failTag,
                    color = c.red,
                    fontSize = 9.5.sp,
                    fontFamily = MagpieMono,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(c.redSoft)
                        .border(0.6.dp, c.red.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
        }
    }
}
