package com.magpie.mobile.ui.routing

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.R
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.TraceTotals
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme

private enum class RouteVisualState {
    IDLE,
    LIVE,
    OK,
    REROUTED,
    ERROR,
}

private data class StageFlowModel(
    val agents: List<String>,
    val providers: List<String>,
    val activeAgentIndex: Int,
    val activeProviderIndex: Int,
    val failedProviderIndex: Int?,
    val state: RouteVisualState,
    val subtitle: String,
    val latestLatencyMs: Long,
)

/**
 * Animated 3-column Magpie Routing Stage mirroring desktop `plugins/routing/client.js` & `routing.css`:
 * - Left: Mobile Agent source nodes
 * - Center: Magpie bird gateway hub with pulsing halo
 * - Right: Upstream Provider destination nodes
 * - Canvas layer: smooth cubic Bézier wires with flowing dashes, glowing request/reply packets,
 *   and amber reroute / red failure arcs, plus one-tap Replay/Demo animation trigger.
 */
@Composable
fun AnimatedRoutingStageCard(
    gatewayReady: Boolean,
    routes: List<RouteItem>,
    totals: TraceTotals,
    enabledAgentNames: List<String>,
    activeProviderNames: List<String>,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    var replayTick by remember { mutableIntStateOf(0) }
    var replayActive by remember { mutableStateOf(false) }

    val latestId = routes.firstOrNull()?.id ?: 0L
    val stage = remember(routes, enabledAgentNames, activeProviderNames, gatewayReady, replayActive) {
        buildStageModel(
            routes = routes,
            enabledAgentNames = enabledAgentNames,
            activeProviderNames = activeProviderNames,
            gatewayReady = gatewayReady,
            replayActive = replayActive,
        )
    }

    // One-shot burst animation whenever a new route arrives or the user taps Replay/Demo
    val burstProgress = remember { Animatable(0f) }
    LaunchedEffect(latestId, replayTick) {
        if (latestId == 0L && replayTick == 0) return@LaunchedEffect
        replayActive = true
        burstProgress.snapTo(0f)
        burstProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
        )
        replayActive = false
    }

    // Continuous subtle flow for active gateway / live requests
    val infinite = rememberInfiniteTransition(label = "routing-stage-flow")
    val dashPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 36f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "dash-phase",
    )
    val packetCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "packet-cycle",
    )
    val hubPulse by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "hub-pulse",
    )

    val streamColor = when (stage.state) {
        RouteVisualState.ERROR -> c.red
        RouteVisualState.REROUTED -> c.amber
        RouteVisualState.LIVE, RouteVisualState.OK -> c.accent
        RouteVisualState.IDLE -> c.accent.copy(alpha = 0.72f)
    }
    val replyColor = when (stage.state) {
        RouteVisualState.ERROR -> c.red
        RouteVisualState.REROUTED -> c.green
        else -> c.green
    }
    val showPackets = gatewayReady && (replayActive || stage.state == RouteVisualState.LIVE || routes.isNotEmpty())
    val tActive = if (replayActive) burstProgress.value else packetCycle

    MagpieCard(cornerRadius = 22.dp, modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(
                    kind = when {
                        !gatewayReady -> DotKind.IDLE
                        stage.state == RouteVisualState.ERROR && replayActive -> DotKind.ERROR
                        stage.state == RouteVisualState.REROUTED && replayActive -> DotKind.WARN
                        else -> DotKind.LIVE
                    },
                    size = 7.dp,
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "实时调度舞台",
                        color = c.fg,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stage.subtitle,
                        color = c.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(CircleShape)
                        .background(if (replayActive) c.accentSoft else c.pill)
                        .clickable { replayTick++ }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (routes.isNotEmpty()) Icons.Outlined.Replay else Icons.Outlined.PlayArrow,
                        contentDescription = null,
                        tint = if (replayActive) c.accent else c.fg2,
                        modifier = Modifier.size(13.5.dp),
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = if (routes.isNotEmpty()) "重放" else "演示",
                        color = if (replayActive) c.accent else c.fg2,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            // Animated 3-column Routing Topology Canvas + Nodes
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(186.dp)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                // Wire & Particle Canvas Layer
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val leftX = w * 0.255f
                    val centerX = w * 0.50f
                    val centerY = h * 0.46f
                    val rightX = w * 0.745f

                    val leftYs = distributeYs(stage.agents.size, h)
                    val rightYs = distributeYs(stage.providers.size, h)

                    val baseWireColor = c.line.copy(alpha = if (c.isDark) 0.55f else 0.85f)
                    val baseStroke = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round)

                    // 1. Ambient resting wires (Agent -> Hub & Hub -> Provider)
                    leftYs.forEachIndexed { idx, y ->
                        val isActive = idx == stage.activeAgentIndex
                        val p = bezierWire(Offset(leftX, y), Offset(centerX - 24.dp.toPx(), centerY))
                        drawPath(p, color = baseWireColor, style = baseStroke)
                        if (isActive && gatewayReady) {
                            drawPath(
                                path = p,
                                color = streamColor.copy(alpha = if (showPackets) 0.82f else 0.42f),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), -dashPhase),
                                ),
                            )
                        }
                    }

                    rightYs.forEachIndexed { idx, y ->
                        val isActive = idx == stage.activeProviderIndex
                        val isFailed = idx == stage.failedProviderIndex
                        val p = bezierWire(Offset(centerX + 24.dp.toPx(), centerY), Offset(rightX, y))
                        drawPath(p, color = baseWireColor, style = baseStroke)

                        if (isFailed && gatewayReady) {
                            drawPath(
                                path = p,
                                color = c.amber.copy(alpha = 0.75f),
                                style = Stroke(
                                    width = 1.8.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), dashPhase * 0.6f),
                                ),
                            )
                        }
                        if (isActive && gatewayReady) {
                            val outColor = if (stage.state == RouteVisualState.ERROR) c.red else replyColor
                            drawPath(
                                path = p,
                                color = outColor.copy(alpha = if (showPackets) 0.85f else 0.42f),
                                style = Stroke(
                                    width = 2.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), -dashPhase),
                                ),
                            )
                        }
                    }

                    // 2. Center Hub pulsing ring
                    if (gatewayReady) {
                        val baseRadius = 24.dp.toPx()
                        val expandRadius = baseRadius + 15.dp.toPx() * hubPulse
                        val haloAlpha = (1f - hubPulse) * (if (showPackets) 0.34f else 0.16f)
                        drawCircle(
                            color = streamColor.copy(alpha = haloAlpha),
                            radius = expandRadius,
                            center = Offset(centerX, centerY),
                            style = Stroke(width = 1.6.dp.toPx()),
                        )
                    }

                    // 3. Flying Request & Reply Packets along exact cubic Bézier curves
                    if (showPackets && leftYs.isNotEmpty() && rightYs.isNotEmpty()) {
                        val srcY = leftYs[stage.activeAgentIndex.coerceIn(leftYs.indices)]
                        val dstY = rightYs[stage.activeProviderIndex.coerceIn(rightYs.indices)]
                        val failY = stage.failedProviderIndex?.let { rightYs.getOrNull(it) }

                        val inStart = Offset(leftX, srcY)
                        val inEnd = Offset(centerX - 24.dp.toPx(), centerY)
                        val outStart = Offset(centerX + 24.dp.toPx(), centerY)
                        val outEnd = Offset(rightX, dstY)

                        // Phase 1 (0.00..0.34): Request packet Agent -> Magpie Hub
                        if (tActive in 0f..0.36f) {
                            val u = (tActive / 0.36f).coerceIn(0f, 1f)
                            val pt = cubicWirePoint(inStart, inEnd, u)
                            drawGlowingOrb(pt, streamColor, radiusPx = 4.2.dp.toPx())
                        }

                        // Optional reroute hop (0.34..0.52): Amber attempt hits failed provider
                        if (failY != null && tActive in 0.32f..0.54f) {
                            val u = ((tActive - 0.32f) / 0.22f).coerceIn(0f, 1f)
                            val failEnd = Offset(rightX, failY)
                            val pt = cubicWirePoint(outStart, failEnd, u)
                            drawGlowingOrb(pt, c.amber, radiusPx = 3.8.dp.toPx())
                        }

                        // Phase 2 (0.34..0.68): Forward packet Magpie Hub -> Active Provider
                        val fwdStartT = if (failY != null) 0.48f else 0.34f
                        val fwdEndT = if (failY != null) 0.76f else 0.68f
                        if (tActive in fwdStartT..fwdEndT) {
                            val u = ((tActive - fwdStartT) / (fwdEndT - fwdStartT)).coerceIn(0f, 1f)
                            val pt = cubicWirePoint(outStart, outEnd, u)
                            val col = if (stage.state == RouteVisualState.ERROR) c.red else streamColor
                            drawGlowingOrb(pt, col, radiusPx = 4.2.dp.toPx())
                        }

                        // Phase 3 (0.64..1.00): Reply packet Provider -> Hub -> Agent (emerald return)
                        if (stage.state != RouteVisualState.ERROR && tActive in 0.64f..1f) {
                            val ret = ((tActive - 0.64f) / 0.36f).coerceIn(0f, 1f)
                            if (ret <= 0.5f) {
                                val u = ret / 0.5f
                                val pt = cubicWirePoint(outEnd, outStart, u)
                                drawGlowingOrb(pt, replyColor, radiusPx = 3.8.dp.toPx())
                            } else {
                                val u = (ret - 0.5f) / 0.5f
                                val pt = cubicWirePoint(inEnd, inStart, u)
                                drawGlowingOrb(pt, replyColor, radiusPx = 3.8.dp.toPx())
                            }
                        }
                    }
                }

                // Left Column: Mobile Agent Nodes
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(0.28f)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.Start,
                ) {
                    stage.agents.forEachIndexed { idx, name ->
                        val active = idx == stage.activeAgentIndex && gatewayReady
                        StageEndpointChip(
                            label = name,
                            active = active,
                            accentColor = streamColor,
                            alignEnd = false,
                        )
                    }
                }

                // Center Column: Magpie Bird Hub
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(if (gatewayReady) c.ink else c.pill)
                            .border(
                                width = 1.6.dp,
                                color = if (gatewayReady) streamColor.copy(alpha = 0.7f) else c.line,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_launcher_foreground),
                            contentDescription = "Magpie Hub",
                            colorFilter = ColorFilter.tint(if (gatewayReady) c.onInk else c.muted),
                            modifier = Modifier.size(34.dp),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Magpie",
                        color = c.muted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = MagpieMono,
                    )
                }

                // Right Column: Upstream Provider Nodes
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxWidth(0.28f)
                        .fillMaxHeight()
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.End,
                ) {
                    stage.providers.forEachIndexed { idx, name ->
                        val active = idx == stage.activeProviderIndex && gatewayReady
                        val failed = idx == stage.failedProviderIndex && gatewayReady
                        StageEndpointChip(
                            label = name,
                            active = active || failed,
                            accentColor = when {
                                failed -> c.amber
                                active && stage.state == RouteVisualState.ERROR -> c.red
                                active -> replyColor
                                else -> c.muted
                            },
                            alignEnd = true,
                        )
                    }
                }
            }

            MagpieCardDivider(indentStart = 16.dp)

            // Single-line compact telemetry counter strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                InlineStageMetric(label = "请求", value = totals.requests.toString(), color = c.fg)
                InlineStageMetric(label = "改道", value = totals.rerouted.toString(), color = if (totals.rerouted > 0) c.amber else c.muted)
                InlineStageMetric(label = "错误", value = totals.errors.toString(), color = if (totals.errors > 0) c.red else c.muted)
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (stage.latestLatencyMs > 0) "${stage.latestLatencyMs}ms · 自动刷新" else "自动刷新",
                    color = c.faint,
                    fontSize = 11.sp,
                    fontFamily = MagpieMono,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun StageEndpointChip(
    label: String,
    active: Boolean,
    accentColor: Color,
    alignEnd: Boolean,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accentColor.copy(alpha = if (c.isDark) 0.18f else 0.11f) else c.card2)
            .border(
                width = 0.85.dp,
                color = if (active) accentColor.copy(alpha = 0.55f) else c.line2,
                shape = RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (alignEnd) Arrangement.End else Arrangement.Start,
    ) {
        if (!alignEnd) {
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(if (active) accentColor else c.faint),
            )
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = label,
            color = if (active) c.fg else c.fg2,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (alignEnd) TextAlign.End else TextAlign.Start,
        )
        if (alignEnd) {
            Spacer(Modifier.width(5.dp))
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(if (active) accentColor else c.faint),
            )
        }
    }
}

@Composable
private fun InlineStageMetric(label: String, value: String, color: Color) {
    val c = MagpieTheme.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = value,
            color = color,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = MagpieMono,
        )
        Spacer(Modifier.width(4.dp))
        Text(label, color = c.muted, fontSize = 11.5.sp)
    }
}

private fun buildStageModel(
    routes: List<RouteItem>,
    enabledAgentNames: List<String>,
    activeProviderNames: List<String>,
    gatewayReady: Boolean,
    replayActive: Boolean,
): StageFlowModel {
    val latest = routes.firstOrNull()

    fun shortCaller(r: RouteItem): String {
        val raw = r.callerKeyName.ifBlank { r.agent.ifBlank { r.clientName.ifBlank { "Agent" } } }
        return raw.removePrefix("mobile-").trim().ifBlank { "Agent" }
    }

    fun shortProvider(raw: String): String =
        raw.substringBefore('/').substringBefore(':').trim().ifBlank { "Provider" }

    val agents = buildList<String> {
        routes.forEach { r ->
            val name = shortCaller(r)
            if (none { it.equals(name, ignoreCase = true) }) add(name)
        }
        enabledAgentNames.forEach { n ->
            if (size < 3 && none { it.equals(n, ignoreCase = true) }) add(n)
        }
        listOf("dsh-go", "RikkaHub", "Cherry").forEach { fallback ->
            if (size < 3 && none { it.equals(fallback, ignoreCase = true) }) add(fallback)
        }
    }.take(3)

    val providers = buildList<String> {
        routes.forEach { r ->
            val p = shortProvider(r.provider.ifBlank { r.served.ifBlank { r.model } })
            if (none { it.equals(p, ignoreCase = true) }) add(p)
            r.order.forEach { w ->
                val wp = shortProvider(w.provider.ifBlank { w.name.ifBlank { w.model } })
                if (wp.isNotBlank() && none { it.equals(wp, ignoreCase = true) }) add(wp)
            }
            r.tries.forEach { tr ->
                val tp = shortProvider(tr.model.ifBlank { tr.id })
                if (tp.isNotBlank() && none { it.equals(tp, ignoreCase = true) }) add(tp)
            }
        }
        activeProviderNames.forEach { p ->
            if (size < 3 && none { it.equals(p, ignoreCase = true) }) add(p)
        }
        listOf("DeepSeek", "OpenAI", "Anthropic").forEach { fallback ->
            if (size < 3 && none { it.equals(fallback, ignoreCase = true) }) add(fallback)
        }
    }.take(3)

    if (latest == null) {
        return StageFlowModel(
            agents = agents,
            providers = providers,
            activeAgentIndex = 0,
            activeProviderIndex = 0,
            failedProviderIndex = if (replayActive && providers.size >= 2) 1 else null,
            state = when {
                !gatewayReady -> RouteVisualState.IDLE
                replayActive -> RouteVisualState.REROUTED
                else -> RouteVisualState.IDLE
            },
            subtitle = when {
                !gatewayReady -> "等待本机网关启动…"
                replayActive -> "演示容灾改道：${agents.first()} → Magpie → ${providers.first()}"
                else -> "网关运行中 · 点击「演示」预览调度动效"
            },
            latestLatencyMs = 0L,
        )
    }

    val activeAgentName = shortCaller(latest)
    val activeProvName = shortProvider(latest.provider.ifBlank { latest.served.ifBlank { latest.model } })
    val activeAgentIdx = agents.indexOfFirst { it.equals(activeAgentName, ignoreCase = true) }.coerceAtLeast(0)
    val activeProvIdx = providers.indexOfFirst { it.equals(activeProvName, ignoreCase = true) }.coerceAtLeast(0)

    val failedTry = latest.tries.firstOrNull { it.status >= 400 || it.error.isNotBlank() }
    val failedProvIdx = if (latest.tries.size > 1 && failedTry != null) {
        val fp = shortProvider(
            latest.order.firstOrNull { it.id == failedTry.id }?.provider
                ?.takeIf { it.isNotBlank() }
                ?: failedTry.model.ifBlank { failedTry.id },
        )
        val idx = providers.indexOfFirst { it.equals(fp, ignoreCase = true) }
        if (idx >= 0 && idx != activeProvIdx) idx else null
    } else null

    val state = when {
        !latest.done -> RouteVisualState.LIVE
        latest.error.isNotBlank() || latest.status >= 400 -> RouteVisualState.ERROR
        latest.tries.size > 1 -> RouteVisualState.REROUTED
        else -> RouteVisualState.OK
    }
    val modelTag = latest.served.ifBlank { latest.model }.substringAfterLast('/')
    val subtitle = when (state) {
        RouteVisualState.LIVE -> "调度中 · $activeAgentName → $modelTag"
        RouteVisualState.ERROR -> "最近失败 (${latest.status}) · $activeAgentName → $activeProvName"
        RouteVisualState.REROUTED -> "自动改道成功 (${latest.tries.size}次尝试) · $activeProvName"
        RouteVisualState.OK -> "$activeAgentName → $activeProvName · $modelTag"
        RouteVisualState.IDLE -> "网关就绪"
    }
    return StageFlowModel(
        agents = agents,
        providers = providers,
        activeAgentIndex = activeAgentIdx,
        activeProviderIndex = activeProvIdx,
        failedProviderIndex = failedProvIdx,
        state = state,
        subtitle = subtitle,
        latestLatencyMs = latest.ms,
    )
}

private fun distributeYs(count: Int, height: Float): List<Float> {
    if (count <= 0) return emptyList()
    if (count == 1) return listOf(height * 0.46f)
    val top = height * 0.19f
    val bottom = height * 0.77f
    val step = (bottom - top) / (count - 1).toFloat()
    return List(count) { i -> top + step * i }
}

private fun bezierWire(start: Offset, end: Offset): Path {
    val dx = end.x - start.x
    val c1 = Offset(start.x + dx * 0.48f, start.y)
    val c2 = Offset(end.x - dx * 0.48f, end.y)
    return Path().apply {
        moveTo(start.x, start.y)
        cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
    }
}

private fun cubicWirePoint(start: Offset, end: Offset, t: Float): Offset {
    val u = 1f - t
    val dx = end.x - start.x
    val c1 = Offset(start.x + dx * 0.48f, start.y)
    val c2 = Offset(end.x - dx * 0.48f, end.y)
    val x = u * u * u * start.x + 3f * u * u * t * c1.x + 3f * u * t * t * c2.x + t * t * t * end.x
    val y = u * u * u * start.y + 3f * u * u * t * c1.y + 3f * u * t * t * c2.y + t * t * t * end.y
    return Offset(x, y)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGlowingOrb(
    center: Offset,
    color: Color,
    radiusPx: Float,
) {
    drawCircle(color = color.copy(alpha = 0.22f), radius = radiusPx * 2.4f, center = center)
    drawCircle(color = color.copy(alpha = 0.48f), radius = radiusPx * 1.45f, center = center)
    drawCircle(color = color, radius = radiusPx, center = center)
    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = radiusPx * 0.42f, center = center)
}
