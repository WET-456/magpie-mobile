package com.magpie.mobile.ui.routing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.R
import com.magpie.mobile.agents.MobileAgentCatalog
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RouteTry
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieIcon
import com.magpie.mobile.ui.components.MagpieMenuAction
import com.magpie.mobile.ui.components.MagpiePopupMenu
import com.magpie.mobile.ui.components.MobileAgentIcon
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.formatCost
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.max

private val METRIC_ITEMS = listOf(
    "dur" to "时长",
    "ttft" to "首字耗时",
    "tok" to "token",
    "cache" to "缓存",
    "speed" to "速度",
    "cost" to "费用",
)

@Composable
fun RequestsHeader(
    model: RequestsModel,
    replaying: Boolean,
    onReplay: () -> Unit,
    onStopReplay: () -> Unit,
    metrics: Set<String>,
    onMetrics: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    var metricsOpen by remember { mutableStateOf(false) }
    val canReplay = model.rows.any { !it.live }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "请求",
                color = c.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )

            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { metricsOpen = true }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("指标", color = c.fg2, fontSize = 13.sp)
                    Spacer(Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Outlined.ExpandMore,
                        contentDescription = "显示指标",
                        tint = c.fg2,
                        modifier = Modifier.size(15.dp),
                    )
                }
                MagpiePopupMenu(
                    expanded = metricsOpen,
                    onDismissRequest = { metricsOpen = false },
                    actions = METRIC_ITEMS.map { (key, label) ->
                        val on = key in metrics
                        MagpieMenuAction(
                            label = label,
                            icon = if (on) Icons.Outlined.Check else Icons.Outlined.CheckBoxOutlineBlank,
                            onClick = {
                                val next = if (on) metrics - key else metrics + key
                                onMetrics(next)
                            },
                        )
                    },
                )
            }

            Spacer(Modifier.width(6.dp))

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = replaying || canReplay) {
                        if (replaying) onStopReplay() else onReplay()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (replaying) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = if (replaying) "停止重放" else "全部重放",
                    tint = if (replaying) c.red else if (canReplay) c.fg2 else c.faint,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = if (replaying) "停止" else "全部重放",
                    color = if (replaying) c.red else if (canReplay) c.fg2 else c.faint,
                    fontSize = 13.sp,
                )
            }
        }

        val sub = when (model.filter) {
            ReqFilter.Live -> "网关保留的最近 ${model.keptCount} 个"
            ReqFilter.Today -> "今天 ${model.todayCount} 个" + if (model.cut) " · 已截断" else ""
            ReqFilter.Day -> (model.day ?: "") + if (model.cut) " · 已截断" else ""
        }
        Text(text = sub, color = c.muted, fontSize = 12.sp)
    }
}

@Composable
fun RequestsFilters(
    model: RequestsModel,
    onFilter: (ReqFilter, String?) -> Unit,
    onBySession: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    var dayMenuOpen by remember { mutableStateOf(false) }
    val todayStr = remember { LocalDate.now().toString() }
    val earlierDays = remember(model.days, todayStr) {
        model.days.filter { it != todayStr }.sortedDescending()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterPill(
                label = "实时",
                selected = model.filter == ReqFilter.Live,
                onClick = { onFilter(ReqFilter.Live, null) },
            )
            FilterPill(
                label = if (model.todayCount > 0) "今天 ${model.todayCount}" else "今天",
                selected = model.filter == ReqFilter.Today,
                onClick = { onFilter(ReqFilter.Today, null) },
            )
            Box {
                val dayLabel = if (model.filter == ReqFilter.Day && !model.day.isNullOrBlank()) {
                    formatDayLabelZh(model.day)
                } else {
                    "更早的日期"
                }
                FilterPill(
                    label = dayLabel,
                    selected = model.filter == ReqFilter.Day,
                    trailingDropdown = true,
                    enabled = earlierDays.isNotEmpty(),
                    onClick = { if (earlierDays.isNotEmpty()) dayMenuOpen = true },
                )
                MagpiePopupMenu(
                    expanded = dayMenuOpen,
                    onDismissRequest = { dayMenuOpen = false },
                    actions = earlierDays.take(14).map { d ->
                        MagpieMenuAction(
                            label = formatDayLabelZh(d),
                            icon = Icons.Outlined.CalendarToday,
                            onClick = {
                                dayMenuOpen = false
                                onFilter(ReqFilter.Day, d)
                            },
                        )
                    },
                )
            }
        }

        // Row 2 right-aligned: 按请求 | 按会话
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterPill(
                label = "按请求",
                selected = !model.bySession,
                onClick = { onBySession(false) },
            )
            Spacer(Modifier.width(6.dp))
            FilterPill(
                label = "按会话",
                selected = model.bySession,
                onClick = { onBySession(true) },
            )
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    trailingDropdown: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) c.card else Color.Transparent)
            .then(if (selected) Modifier.border(0.6.dp, c.line, shape) else Modifier)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> c.faint
                selected -> c.fg
                else -> c.fg2
            },
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
        if (trailingDropdown) {
            Spacer(Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = if (!enabled) c.faint else c.fg2,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
fun SessionGroupHeader(
    title: String,
    count: Int,
    expanded: Boolean,
    shape: Shape,
    showDivider: Boolean,
    onToggle: () -> Unit,
) {
    val c = MagpieTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card2)
            .clickable(onClick = onToggle),
    ) {
        if (showDivider) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = c.fg,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text("$count 个请求", color = c.muted, fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起" else "展开",
                tint = c.muted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RequestRowItem(
    row: RequestRow,
    shape: Shape,
    showDivider: Boolean,
    tickSeconds: State<Long>,
    skewMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val hue = agentHueForIndex(row.hueIdx, c.isDark)
    val agentSpec = remember(row.agentKey) {
        MobileAgentCatalog.all.firstOrNull { it.id == row.agentKey || row.agentKey.contains(it.id) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .clickable(onClick = onClick),
    ) {
        if (showDivider) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Line 1: time (70dp) + hue dot + agent icon + asked model
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.time,
                    color = c.muted,
                    fontSize = 12.sp,
                    fontFamily = MagpieMono,
                    modifier = Modifier.width(70.dp),
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(hue),
                )
                Spacer(Modifier.width(6.dp))
                if (agentSpec != null) {
                    MobileAgentIcon(
                        iconRes = agentSpec.iconRes,
                        installedPackage = null,
                        accent = Color(agentSpec.accentHex),
                        size = 16.dp,
                    )
                } else {
                    Image(
                        painter = painterResource(R.drawable.ic_stat_magpie),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(c.fg),
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = row.modelAsked,
                    color = c.fg,
                    fontSize = 13.sp,
                    fontFamily = MagpieMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            // Line 2 (indent 70dp): status dot + provider icon + provider · model (+ 正在… · effort)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 70.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusDot(kind = row.dot, size = 7.dp)
                Spacer(Modifier.width(6.dp))
                MagpieIcon(icon = row.providerIcon, size = 16.dp)
                Spacer(Modifier.width(6.dp))
                MaskedSpan(
                    text = row.line2,
                    style = TextStyle(fontSize = 13.sp),
                    color = c.fg2,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (row.live) {
                    Text(" 正在…", color = c.fg2, fontSize = 12.5.sp)
                }
                if (row.effort.isNotBlank()) {
                    Text(" · ${row.effort}", color = c.muted, fontSize = 12.5.sp)
                }
            }

            // Line 3 (indent 70dp): atomic metric chips in FlowRow so labels like "缓存 87.6%" never wrap mid-phrase
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 70.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (row.canceled) {
                    Text("已取消", color = c.muted, fontSize = 12.sp)
                } else {
                    row.metricsLine1.forEachIndexed { idx, part ->
                        Text(
                            text = if (idx == 0) part else "· $part",
                            color = c.muted,
                            fontSize = 12.sp,
                            maxLines = 1,
                        )
                    }
                    if (row.live && row.contentAtMs > 0L) {
                        val prefix = if (row.metricsLine1.isNotEmpty()) "· " else ""
                        LiveAgoText(
                            prefix = prefix,
                            contentAtMs = row.contentAtMs,
                            tickSeconds = tickSeconds,
                            skewMs = skewMs,
                        )
                    }
                    row.speedText?.let { spd ->
                        val prefix = if (row.metricsLine1.isNotEmpty()) "· " else ""
                        Text("$prefix$spd", color = c.muted, fontSize = 12.sp)
                    }
                    row.costText?.let { cost ->
                        Text(cost, color = c.fg2, fontSize = 12.sp, fontFamily = MagpieMono)
                    }
                    row.saveText?.let { save ->
                        Text(save, color = c.muted, fontSize = 11.5.sp)
                    }
                    row.errorText?.let { err ->
                        Text(err, color = c.red, fontSize = 12.sp)
                    }
                    row.rerouteText?.let { rr ->
                        Text(rr, color = c.amber, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Isolated leaf Text reading [tickSeconds] so 1s live updates never recompose parent rows. */
@Composable
private fun LiveAgoText(
    prefix: String,
    contentAtMs: Long,
    tickSeconds: State<Long>,
    skewMs: Long,
) {
    val nowMs = tickSeconds.value * 1000L
    val ago = (nowMs + skewMs - contentAtMs).coerceAtLeast(0L)
    Text(
        text = "$prefix${formatRelativeAgo(ago)}",
        color = MagpieTheme.colors.muted,
        fontSize = 12.sp,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RouteDetailSheet(
    route: RouteItem,
    masker: AccountMasker,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    val cacheStr = remember(route) { cacheRate(route) }
    val speed = remember(route) { tokPerSec(route) }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "路由决策 #${route.id}",
                    color = c.fg,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = formatLocalHms(route.time),
                    color = c.muted,
                    fontSize = 12.sp,
                    fontFamily = MagpieMono,
                )
            }

            PillBadge(
                text = masker.inText("${route.provider} · ${route.served.ifBlank { route.model }}").shown,
                bg = c.accentSoft,
                fg = c.accent,
                mono = true,
            )

            // Metrics summary grid
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (route.ms > 0L) DetailChip("时长", fmtDuration(route.ms))
                if (route.ttft > 0L) DetailChip("首字", fmtDuration(route.ttft))
                if (route.tokens > 0) DetailChip("输入", fmtTok(route.tokens))
                if (route.out > 0) DetailChip("输出", fmtTok(route.out))
                if (cacheStr != null) DetailChip("缓存", cacheStr)
                if (speed != null) DetailChip("速度", "$speed tok/s")
                if (route.priced) DetailChip("费用", formatCost(route.cost))
                if (route.effort.isNotBlank()) DetailChip("思考", route.effort)
            }

            // Mini stacked context window bar when prompt metadata is present
            route.prompt?.let { p ->
                val used = max(p.tokens, p.parts.sumOf { it.tokens })
                val win = max(p.window, used).coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("上下文构成", color = c.muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Text("${fmtK(used)} / ${fmtK(win)}", color = c.fg2, fontSize = 12.sp, fontFamily = MagpieMono)
                    }
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.5.dp)),
                    ) {
                        drawRect(color = c.pill)
                        val byKind = p.parts.associateBy { it.kind }
                        var x = 0f
                        for (k in ContextTreemap.PART_ORDER) {
                            val tok = byKind[k]?.tokens ?: 0
                            if (tok <= 0) continue
                            val w = (tok.toFloat() / win.toFloat()) * size.width
                            drawRect(
                                color = palette.forKind(k).key,
                                topLeft = Offset(x, 0f),
                                size = Size(w.coerceAtMost(size.width - x), size.height),
                            )
                            x += w
                        }
                    }
                }
            }

            if (route.error.isNotBlank()) {
                Text(route.error, color = c.red, fontSize = 12.sp, fontFamily = MagpieMono)
            }

            // Candidate seats (order)
            if (route.order.isNotEmpty()) {
                SectionHeaderText("候选账号 / 密钥 (${route.order.size})")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    route.order.forEach { w ->
                        val seatLabel = if (w.kind == "key" && w.who.isNotBlank()) {
                            masker.key(formatKeyWho(w.who, "key"))
                        } else {
                            masker.name(w.who.ifBlank { w.name.ifBlank { w.provider } })
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.card2)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MagpieIcon(icon = w.icon.ifBlank { w.provider }, size = 16.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                MaskedSpan(
                                    text = seatLabel,
                                    style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                                    color = c.fg,
                                )
                                Text(seatLine2(w, route.order.size), color = c.muted, fontSize = 11.5.sp)
                            }
                            if (w.model.isNotBlank()) {
                                Text(w.model, color = c.fg2, fontSize = 11.5.sp, fontFamily = MagpieMono)
                            }
                        }
                    }
                }
            }

            // Actual tries
            if (route.tries.isNotEmpty()) {
                SectionHeaderText("实际尝试 (${route.tries.size})")
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    route.tries.forEach { tr ->
                        val ok = isTryOk(tr)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(c.card2)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                StatusDot(
                                    kind = if (!tr.done) com.magpie.mobile.ui.components.DotKind.LIVE
                                    else if (ok) com.magpie.mobile.ui.components.DotKind.OK
                                    else com.magpie.mobile.ui.components.DotKind.ERROR,
                                    size = 7.dp,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = tr.served.ifBlank { tr.model.ifBlank { tr.id } },
                                    color = c.fg,
                                    fontSize = 12.5.sp,
                                    fontFamily = MagpieMono,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val meta = buildString {
                                    if (tr.status > 0) append(tr.status)
                                    if (tr.ms > 0L) {
                                        if (isNotEmpty()) append(" · ")
                                        append(fmtDuration(tr.ms))
                                    }
                                    if (tr.ttft > 0L) append(" (首字 ${fmtDuration(tr.ttft)})")
                                }
                                Text(meta, color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
                            }
                            val netSummary = formatTryNetSummary(tr)
                            if (netSummary.isNotBlank()) {
                                Text(
                                    text = netSummary,
                                    color = c.muted,
                                    fontSize = 11.sp,
                                    fontFamily = MagpieMono,
                                )
                            }
                            if (tr.error.isNotBlank() || tr.fail.isNotBlank()) {
                                Text(
                                    text = tr.error.ifBlank { failWordZh(tr.fail, tr.status) },
                                    color = c.red,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailChip(label: String, value: String) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.card2)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = c.muted, fontSize = 11.5.sp)
        Text(value, color = c.fg, fontSize = 12.sp, fontFamily = MagpieMono, fontWeight = FontWeight.Medium)
    }
}

private fun formatDayLabelZh(ymd: String): String {
    val date = runCatching { LocalDate.parse(ymd) }.getOrNull() ?: return ymd
    val dow = when (date.dayOfWeek) {
        DayOfWeek.MONDAY -> "周一"
        DayOfWeek.TUESDAY -> "周二"
        DayOfWeek.WEDNESDAY -> "周三"
        DayOfWeek.THURSDAY -> "周四"
        DayOfWeek.FRIDAY -> "周五"
        DayOfWeek.SATURDAY -> "周六"
        DayOfWeek.SUNDAY -> "周日"
    }
    return "${date.monthValue}月${date.dayOfMonth}日 $dow"
}

internal fun formatTryNetSummary(tr: RouteTry): String {
    val net = tr.net
    if (net == null) {
        return when (tr.sentBy) {
            "plugin" -> "插件直连 · 首字含网络与厂商推理耗时"
            "claude" -> "Claude CLI · 首字含客户端与厂商耗时"
            else -> ""
        }
    }
    fun fmtMs(ms: Double): String = if (ms >= 1000.0) String.format("%.2fs", ms / 1000.0) else "${ms.toInt()}ms"
    val parts = mutableListOf<String>()
    if (net.own >= 0.5) parts.add("网关 ${fmtMs(net.own)}")
    if (net.reused) {
        parts.add("连接复用")
    } else {
        if (net.dns >= 0.5) parts.add("DNS ${fmtMs(net.dns)}")
        if (net.connect >= 0.5) parts.add("TCP ${fmtMs(net.connect)}")
        if (net.tls >= 0.5) parts.add("TLS ${fmtMs(net.tls)}")
    }
    if (net.send >= 0.5) parts.add("发送 ${fmtMs(net.send)}")
    if (net.wait >= 0.5) parts.add("厂商等待 ${fmtMs(net.wait)}")
    return parts.joinToString(" · ")
}

/** Grouped-card segment corner radius helper so adjacent LazyColumn items form one crisp card. */
fun groupedSegmentShape(index: Int, count: Int, radiusDp: Int = 20): Shape {
    val r = radiusDp.dp
    return when {
        count <= 1 -> RoundedCornerShape(r)
        index == 0 -> RoundedCornerShape(topStart = r, topEnd = r)
        index == count - 1 -> RoundedCornerShape(bottomStart = r, bottomEnd = r)
        else -> RoundedCornerShape(0.dp)
    }
}
