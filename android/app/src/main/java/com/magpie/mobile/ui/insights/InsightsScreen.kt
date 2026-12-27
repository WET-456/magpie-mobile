package com.magpie.mobile.ui.insights

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.MaskingSummaryResponse
import com.magpie.mobile.data.SessionItem
import com.magpie.mobile.data.SettingsSummary
import com.magpie.mobile.data.SubscriptionQuotaItem
import com.magpie.mobile.data.UsageGroupItem
import com.magpie.mobile.data.UsageRequestRow
import com.magpie.mobile.data.UsageResponse
import com.magpie.mobile.data.UsageSeriesPoint
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.formatCost
import com.magpie.mobile.ui.components.formatTokens
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.max
import kotlin.math.roundToInt

private enum class InsightsTab { USAGE, REQUESTS, SESSIONS, MASKING }
private enum class UsageRankKind { MODELS, PROVIDERS, AGENTS }
private enum class ChartMetric { TOKENS, COST, CALLS }

private val PERIOD_OPTIONS = listOf(
    "today" to "今天",
    "7d" to "7天",
    "30d" to "30天",
    "all" to "全部",
)

@Composable
fun InsightsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onOpenConsole: (String) -> Unit,
) {
    val c = MagpieTheme.colors
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(InsightsTab.USAGE) }
    var period by remember { mutableStateOf("7d") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var currency by remember { mutableStateOf("usd") }

    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Usage state
    var usage by remember { mutableStateOf<UsageResponse?>(null) }
    var quotas by remember { mutableStateOf<List<SubscriptionQuotaItem>>(emptyList()) }
    var refreshingQuotaKey by remember { mutableStateOf<String?>(null) }

    // Requests state
    var requestRows by remember { mutableStateOf<List<UsageRequestRow>>(emptyList()) }
    var requestsTotal by remember { mutableIntStateOf(0) }
    var loadingMoreRequests by remember { mutableStateOf(false) }
    var selectedRequest by remember { mutableStateOf<UsageRequestRow?>(null) }

    // Sessions state
    var sessions by remember { mutableStateOf<List<SessionItem>>(emptyList()) }

    // Masking state
    var masking by remember { mutableStateOf<MaskingSummaryResponse?>(null) }
    var settings by remember { mutableStateOf<SettingsSummary?>(null) }
    var updatingRedact by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady, tab, period, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        loading = true
        errorMsg = null
        try {
            when (tab) {
                InsightsTab.USAGE -> {
                    val s = runCatching { app.api.getSettings() }.getOrNull()
                    if (s != null) {
                        settings = s
                        currency = s.currency.ifBlank { "usd" }
                    }
                    usage = app.api.getUsage(period)
                    quotas = runCatching { app.api.getQuotas() }.getOrDefault(quotas)
                }
                InsightsTab.REQUESTS -> {
                    val resp = app.api.getUsageRequests(period, offset = 0, limit = 50)
                    requestRows = resp.rows
                    requestsTotal = resp.total
                }
                InsightsTab.SESSIONS -> {
                    sessions = app.api.getSessions(100).sessions
                }
                InsightsTab.MASKING -> {
                    masking = app.api.getMaskingSummary(7)
                    settings = app.api.getSettings()
                }
            }
        } catch (e: Exception) {
            errorMsg = e.message ?: "加载数据失败"
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "观测",
                    color = c.fg,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.3).sp,
                )
                Text(
                    text = "用量统计、请求明细、会话与隐私脱敏",
                    color = c.muted,
                    fontSize = 12.sp,
                )
            }
            IconButton(
                onClick = { refreshTick++ },
                enabled = gatewayReady && !loading,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = c.accent,
                    )
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        SegmentedControl(
            options = listOf(
                InsightsTab.USAGE to "用量",
                InsightsTab.REQUESTS to "明细",
                InsightsTab.SESSIONS to "会话",
                InsightsTab.MASKING to "脱敏",
            ),
            selected = tab,
            onSelect = { tab = it },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))

        if (!gatewayReady) {
            StatusPlaceholderCard(
                title = if (status.phase == DaemonPhase.STARTING) "网关启动中…" else "网关未运行",
                subtitle = "启动本机网关或连接远程看板后即可查看观测数据。",
            )
            return@Column
        }

        errorMsg?.let { err ->
            ErrorBanner(
                message = err,
                onRetry = { refreshTick++ },
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }

        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "insights_tab",
        ) { currentTab ->
            when (currentTab) {
                InsightsTab.USAGE -> UsageTabContent(
                    period = period,
                    onPeriodChange = { period = it },
                    usage = usage,
                    quotas = quotas,
                    currency = currency,
                    loading = loading && usage == null,
                    refreshingQuotaKey = refreshingQuotaKey,
                    onRefreshQuota = { item ->
                        val key = "${item.provider}:${item.user}"
                        refreshingQuotaKey = key
                        scope.launch {
                            runCatching {
                                quotas = app.api.refreshQuota(item.provider, item.user.ifBlank { null })
                            }.onFailure {
                                errorMsg = it.message ?: "刷新配额失败"
                            }
                            refreshingQuotaKey = null
                        }
                    },
                )
                InsightsTab.REQUESTS -> RequestsTabContent(
                    period = period,
                    onPeriodChange = { period = it },
                    rows = requestRows,
                    total = requestsTotal,
                    currency = currency,
                    loading = loading && requestRows.isEmpty(),
                    loadingMore = loadingMoreRequests,
                    onLoadMore = {
                        if (loadingMoreRequests || requestRows.size >= requestsTotal) return@RequestsTabContent
                        loadingMoreRequests = true
                        scope.launch {
                            runCatching {
                                val next = app.api.getUsageRequests(period, offset = requestRows.size, limit = 50)
                                requestRows = requestRows + next.rows
                                requestsTotal = next.total
                            }.onFailure {
                                errorMsg = it.message ?: "加载更多失败"
                            }
                            loadingMoreRequests = false
                        }
                    },
                    onSelectRow = { selectedRequest = it },
                )
                InsightsTab.SESSIONS -> SessionsTabContent(
                    sessions = sessions,
                    currency = currency,
                    loading = loading && sessions.isEmpty(),
                )
                InsightsTab.MASKING -> MaskingTabContent(
                    summary = masking,
                    settings = settings,
                    loading = loading && masking == null,
                    updatingRedact = updatingRedact,
                    onToggleRedact = { enabled ->
                        updatingRedact = true
                        scope.launch {
                            runCatching {
                                settings = app.api.updateSettings(mapOf("redact" to JsonPrimitive(enabled)))
                            }.onFailure {
                                errorMsg = it.message ?: "更新脱敏设置失败"
                            }
                            updatingRedact = false
                        }
                    },
                    onOpenMaskingConsole = { onOpenConsole("masking") },
                )
            }
        }
    }

    selectedRequest?.let { row ->
        RequestDetailSheet(
            row = row,
            currency = currency,
            onDismiss = { selectedRequest = null },
        )
    }
}

@Composable
private fun UsageTabContent(
    period: String,
    onPeriodChange: (String) -> Unit,
    usage: UsageResponse?,
    quotas: List<SubscriptionQuotaItem>,
    currency: String,
    loading: Boolean,
    refreshingQuotaKey: String?,
    onRefreshQuota: (SubscriptionQuotaItem) -> Unit,
) {
    val c = MagpieTheme.colors
    var rankKind by remember { mutableStateOf(UsageRankKind.MODELS) }
    var chartMetric by remember { mutableStateOf(ChartMetric.TOKENS) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        item {
            SegmentedControl(
                options = PERIOD_OPTIONS,
                selected = period,
                onSelect = onPeriodChange,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (loading) {
            item { LoadingCard("正在加载用量统计…") }
            return@LazyColumn
        }

        // Quotas & Balance cards
        if (quotas.isNotEmpty()) {
            item {
                SectionLabel("订阅配额与余额")
            }
            items(quotas, key = { "${it.provider}:${it.user}" }) { q ->
                val itemKey = "${q.provider}:${q.user}"
                QuotaCard(
                    item = q,
                    refreshing = refreshingQuotaKey == itemKey,
                    onRefresh = { onRefreshQuota(q) },
                )
            }
        }

        val u = usage
        if (u == null) {
            item {
                StatusPlaceholderCard(
                    title = "暂无用量数据",
                    subtitle = "发出请求后，这里会汇总 Token、缓存命中和费用。",
                )
            }
            return@LazyColumn
        }

        val totalTokens = u.input + u.output + u.cacheRead
        val hitRateText = u.cacheHitRate?.let { "%.1f%%".format(it * 100.0) } ?: "—"

        // 2x2 KPI grid
        item {
            SectionLabel("核心指标")
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard(
                        title = "总 Token",
                        value = formatTokens(totalTokens),
                        subtitle = "输入 ${formatTokens(u.input)} · 输出 ${formatTokens(u.output)}",
                        accent = c.accent,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        title = "缓存命中",
                        value = hitRateText,
                        subtitle = "命中读取 ${formatTokens(u.cacheRead)}",
                        accent = c.green,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiCard(
                        title = "预估花费",
                        value = formatCost(u.cost, currency),
                        subtitle = if (u.unpriced > 0) "${u.unpriced} 次未定价" else "均已按价表估算",
                        accent = c.amber,
                        modifier = Modifier.weight(1f),
                    )
                    KpiCard(
                        title = "调用次数",
                        value = u.calls.toString(),
                        subtitle = buildString {
                            append("错误 ").append(u.errors)
                            if (u.ttftMs > 0) append(" · TTFT ${u.ttftMs}ms")
                        },
                        accent = if (u.errors > 0) c.red else c.fg2,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Rounded Vertical Bar Chart (chartBar + chartBarTop)
        item {
            UsageBarChartCard(
                series = u.series,
                metric = chartMetric,
                onMetricChange = { chartMetric = it },
                currency = currency,
            )
        }

        // Ranked usage breakdown
        val rankedItems: List<UsageGroupItem> = when (rankKind) {
            UsageRankKind.MODELS -> u.models
            UsageRankKind.PROVIDERS -> u.providers
            UsageRankKind.AGENTS -> u.agents
        }
        item {
            MagpieCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "消耗排行",
                            color = c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        SegmentedControl(
                            options = listOf(
                                UsageRankKind.MODELS to "模型",
                                UsageRankKind.PROVIDERS to "供应商",
                                UsageRankKind.AGENTS to "Agent",
                            ),
                            selected = rankKind,
                            onSelect = { rankKind = it },
                            modifier = Modifier.width(196.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    if (rankedItems.isEmpty()) {
                        Text("当前时间范围内没有记录", color = c.muted, fontSize = 12.5.sp)
                    } else {
                        val maxTokens = max(1L, rankedItems.maxOf { it.input + it.output + it.cacheRead })
                        rankedItems.take(10).forEachIndexed { idx, row ->
                            if (idx > 0) Spacer(Modifier.height(10.dp))
                            RankedBarRow(
                                rank = idx + 1,
                                item = row,
                                maxTokens = maxTokens,
                                currency = currency,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotaCard(
    item: SubscriptionQuotaItem,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val c = MagpieTheme.colors
    MagpieCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = item.name.ifBlank { item.provider },
                            color = c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.plan.isNotBlank()) {
                            PillBadge(item.plan, bg = c.accentSoft, fg = c.accent)
                        }
                        if (item.off) {
                            PillBadge("已停用", bg = c.pill, fg = c.muted)
                        }
                    }
                    val sub = listOf(item.user, item.balance).filter { it.isNotBlank() }.joinToString(" · ")
                    if (sub.isNotBlank()) {
                        Text(
                            text = sub,
                            color = c.muted,
                            fontSize = 11.5.sp,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !refreshing,
                    modifier = Modifier.size(32.dp),
                ) {
                    if (refreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = c.accent)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新配额", tint = c.fg2, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (item.error.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(item.error, color = c.red, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            if (item.windows.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.windows.forEach { w ->
                        val fraction = w.used.toFloat().coerceIn(0f, 1f)
                        val barColor = when {
                            w.unlimited -> c.green
                            fraction >= 0.92f -> c.red
                            fraction >= 0.75f -> c.amber
                            else -> c.chartBarTop
                        }
                        val rightText = when {
                            w.balanceText.isNotBlank() -> w.balanceText
                            w.display.isNotBlank() -> w.display
                            w.unlimited -> "不限量"
                            w.limit > 0 -> "${formatCompact(w.amount)} / ${formatCompact(w.limit)} ${w.unit}".trim()
                            else -> "${(fraction * 100f).roundToInt()}%"
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = w.name.ifBlank { "窗口" },
                                    color = c.fg2,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = rightText,
                                    color = c.fg,
                                    fontSize = 11.5.sp,
                                    fontFamily = MagpieMono,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                            if (!w.unlimited) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(c.pill),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(fraction)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(barColor),
                                    )
                                }
                            }
                            if (w.resetsAt.isNotBlank() || w.resetSecs > 0) {
                                val resetNote = if (w.resetSecs > 0) formatDuration(w.resetSecs) + "后重置" else w.resetsAt.take(16)
                                Text(resetNote, color = c.faint, fontSize = 10.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    MagpieCard(modifier = modifier) {
        Column(modifier = Modifier.padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(accent),
                )
                Text(title, color = c.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = value,
                color = c.fg,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = c.faint,
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun UsageBarChartCard(
    series: List<UsageSeriesPoint>,
    metric: ChartMetric,
    onMetricChange: (ChartMetric) -> Unit,
    currency: String,
) {
    val c = MagpieTheme.colors
    var selectedIdx by remember(series, metric) { mutableStateOf<Int?>(null) }

    val values = remember(series, metric) {
        series.map { p ->
            when (metric) {
                ChartMetric.TOKENS -> (p.input + p.output + p.cacheRead).toDouble()
                ChartMetric.COST -> p.cost
                ChartMetric.CALLS -> p.calls.toDouble()
            }
        }
    }
    val maxVal = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    val formatValue: (Double) -> String = { v ->
        when (metric) {
            ChartMetric.TOKENS -> formatTokens(v.toLong())
            ChartMetric.COST -> formatCost(v, currency)
            ChartMetric.CALLS -> v.toInt().toString()
        }
    }

    MagpieCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.BarChart, contentDescription = null, tint = c.accent, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "趋势分布",
                    color = c.fg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                SegmentedControl(
                    options = listOf(
                        ChartMetric.TOKENS to "Token",
                        ChartMetric.COST to "费用",
                        ChartMetric.CALLS to "次数",
                    ),
                    selected = metric,
                    onSelect = onMetricChange,
                    modifier = Modifier.width(164.dp),
                )
            }

            Spacer(Modifier.height(10.dp))

            val selPoint = selectedIdx?.let { series.getOrNull(it) }
            if (selPoint != null && selectedIdx != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.accentSoft)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = selPoint.label.ifBlank { selPoint.time.take(16) },
                        color = c.accent,
                        fontSize = 11.5.sp,
                        fontFamily = MagpieMono,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${formatValue(values[selectedIdx!!])} · ${selPoint.calls} 次",
                        color = c.fg,
                        fontSize = 11.5.sp,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            if (series.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("暂无趋势数据", color = c.muted, fontSize = 12.5.sp)
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "峰值 ${formatValue(maxVal)}",
                        color = c.faint,
                        fontSize = 10.5.sp,
                        fontFamily = MagpieMono,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        text = "点击柱体查看明细",
                        color = c.faint,
                        fontSize = 10.5.sp,
                    )
                }
                Spacer(Modifier.height(6.dp))

                val barColor = c.chartBar
                val barTopColor = c.chartBarTop
                val gridColor = c.line2
                val highlightColor = c.accent

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                        .pointerInput(values) {
                            detectTapGestures { offset ->
                                if (values.isNotEmpty()) {
                                    val slot = size.width.toFloat() / values.size.toFloat()
                                    val idx = (offset.x / slot).toInt().coerceIn(0, values.lastIndex)
                                    selectedIdx = if (selectedIdx == idx) null else idx
                                }
                            }
                        },
                ) {
                    val h = size.height
                    val w = size.width
                    val strokePx = 0.8.dp.toPx()

                    // Hairline guide lines (0%, 50%, 100%)
                    drawLine(gridColor, Offset(0f, 0f), Offset(w, 0f), strokePx)
                    drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokePx)
                    drawLine(gridColor, Offset(0f, h), Offset(w, h), strokePx)

                    val count = values.size
                    val slotW = w / count
                    val gap = (slotW * 0.28f).coerceIn(2.dp.toPx(), 8.dp.toPx())
                    val barW = (slotW - gap).coerceAtLeast(3.dp.toPx())
                    val radiusPx = (barW * 0.32f).coerceIn(2.dp.toPx(), 6.dp.toPx())
                    val capHeightPx = 4.dp.toPx()

                    values.forEachIndexed { idx, v ->
                        val ratio = (v / maxVal).toFloat().coerceIn(0f, 1f)
                        if (ratio <= 0f) return@forEachIndexed
                        val barH = (ratio * (h - 2.dp.toPx())).coerceAtLeast(3.dp.toPx())
                        val left = idx * slotW + (slotW - barW) / 2f
                        val top = h - barH

                        val clipPath = Path().apply {
                            addRoundRect(
                                androidx.compose.ui.geometry.RoundRect(
                                    left = left,
                                    top = top,
                                    right = left + barW,
                                    bottom = h,
                                    topLeftCornerRadius = CornerRadius(radiusPx, radiusPx),
                                    topRightCornerRadius = CornerRadius(radiusPx, radiusPx),
                                    bottomLeftCornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                                    bottomRightCornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                                )
                            )
                        }
                        clipPath(clipPath) {
                            drawRect(
                                color = if (selectedIdx == idx) barTopColor.copy(alpha = 0.85f) else barColor,
                                topLeft = Offset(left, top),
                                size = Size(barW, barH),
                            )
                            val topBand = capHeightPx.coerceAtMost(barH)
                            drawRect(
                                color = if (selectedIdx == idx) highlightColor else barTopColor,
                                topLeft = Offset(left, top),
                                size = Size(barW, topBand),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                val first = series.first().label.ifBlank { series.first().time.take(10) }
                val mid = series[series.size / 2].label.ifBlank { series[series.size / 2].time.take(10) }
                val last = series.last().label.ifBlank { series.last().time.take(10) }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(first, color = c.faint, fontSize = 10.sp, fontFamily = MagpieMono)
                    if (series.size >= 3) {
                        Text(mid, color = c.faint, fontSize = 10.sp, fontFamily = MagpieMono)
                    }
                    if (series.size >= 2) {
                        Text(last, color = c.faint, fontSize = 10.sp, fontFamily = MagpieMono)
                    }
                }
            }
        }
    }
}

@Composable
private fun RankedBarRow(
    rank: Int,
    item: UsageGroupItem,
    maxTokens: Long,
    currency: String,
) {
    val c = MagpieTheme.colors
    val tokens = item.input + item.output + item.cacheRead
    val frac = (tokens.toFloat() / maxTokens.toFloat()).coerceIn(0.03f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$rank",
                color = c.faint,
                fontSize = 11.sp,
                fontFamily = MagpieMono,
                modifier = Modifier.width(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name.ifBlank { item.id },
                    color = c.fg,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = listOf(item.sub, item.provider).filter { it.isNotBlank() }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(meta, color = c.faint, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatTokens(tokens),
                    color = c.fg,
                    fontSize = 12.sp,
                    fontFamily = MagpieMono,
                    fontWeight = FontWeight.SemiBold,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = "${formatCost(item.cost, currency)} · ${item.calls}次",
                    color = c.muted,
                    fontSize = 10.5.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp)
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(c.pill),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(c.chartBarTop),
            )
        }
    }
}

@Composable
private fun RequestsTabContent(
    period: String,
    onPeriodChange: (String) -> Unit,
    rows: List<UsageRequestRow>,
    total: Int,
    currency: String,
    loading: Boolean,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    onSelectRow: (UsageRequestRow) -> Unit,
) {
    val c = MagpieTheme.colors

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        item {
            SegmentedControl(
                options = PERIOD_OPTIONS,
                selected = period,
                onSelect = onPeriodChange,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (loading) {
            item { LoadingCard("正在加载请求明细…") }
            return@LazyColumn
        }

        if (rows.isEmpty()) {
            item {
                StatusPlaceholderCard(
                    title = "暂无请求明细",
                    subtitle = "当前时间范围内没有记录到模型调用。",
                )
            }
            return@LazyColumn
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("共 $total 条记录")
                Text("点击行查看详情", color = c.faint, fontSize = 11.sp)
            }
        }

        item {
            MagpieCard {
                rows.forEachIndexed { idx, row ->
                    if (idx > 0) MagpieCardDivider()
                    RequestRowItem(
                        row = row,
                        currency = currency,
                        onClick = { onSelectRow(row) },
                    )
                }
            }
        }

        if (rows.size < total) {
            item {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onLoadMore, enabled = !loadingMore) {
                        if (loadingMore) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = c.accent)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("加载更多（已显示 ${rows.size} / $total）", color = c.accent)
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestRowItem(
    row: UsageRequestRow,
    currency: String,
    onClick: () -> Unit,
) {
    val c = MagpieTheme.colors
    val dotKind = when {
        row.err.isNotBlank() || row.status >= 500 -> DotKind.ERROR
        row.status >= 400 || row.status == 0 -> DotKind.WARN
        else -> DotKind.OK
    }
    val tokens = row.inputTokens + row.outputTokens + row.cacheRead
    val agentLabel = row.agentName.ifBlank { row.agent.ifBlank { "client" } }
    val providerLabel = row.providerName.ifBlank { row.provider }
    val modelLabel = row.modelName.ifBlank { row.served.ifBlank { row.model } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(kind = dotKind, size = 8.dp)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "$agentLabel → ${if (providerLabel.isNotBlank()) "$providerLabel/" else ""}$modelLabel",
                color = c.fg,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatShortTime(row.t),
                    color = c.faint,
                    fontSize = 11.sp,
                    fontFamily = MagpieMono,
                )
                Text(
                    text = "${row.ms}ms" + if (row.ttftMs > 0) " (TTFT ${row.ttftMs}ms)" else "",
                    color = c.muted,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = formatTokens(tokens),
                color = c.fg,
                fontSize = 12.sp,
                fontFamily = MagpieMono,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = if (row.priced) formatCost(row.cost, currency) else "未定价",
                color = c.muted,
                fontSize = 11.sp,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RequestDetailSheet(
    row: UsageRequestRow,
    currency: String,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        contentColor = c.fg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Outlined.ReceiptLong, contentDescription = null, tint = c.accent, modifier = Modifier.size(19.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "请求详情",
                    color = c.fg,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                val statusColor = if (row.err.isNotBlank() || row.status >= 400) c.red else c.green
                val statusBg = if (row.err.isNotBlank() || row.status >= 400) c.redSoft else c.greenSoft
                PillBadge("HTTP ${row.status}", bg = statusBg, fg = statusColor, mono = true)
            }

            if (row.err.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.redSoft)
                        .padding(10.dp),
                ) {
                    Text(row.err, color = c.red, fontSize = 12.sp, fontFamily = MagpieMono)
                }
            }

            MagpieCard(backgroundColor = c.card2) {
                DetailRow("时间", row.t.ifBlank { "—" }, mono = true)
                MagpieCardDivider()
                DetailRow("Route ID", if (row.routeId > 0) "#${row.routeId}" else "—", mono = true)
                MagpieCardDivider()
                DetailRow("Agent", row.agentName.ifBlank { row.agent.ifBlank { "—" } })
                MagpieCardDivider()
                DetailRow("供应商", row.providerName.ifBlank { row.provider.ifBlank { "—" } })
                MagpieCardDivider()
                DetailRow("请求模型", row.model.ifBlank { "—" }, mono = true)
                if (row.served.isNotBlank() && row.served != row.model) {
                    MagpieCardDivider()
                    DetailRow("实际响应", row.served, mono = true)
                }
            }

            MagpieCard(backgroundColor = c.card2) {
                DetailRow("输入 / 输出", "${formatTokens(row.inputTokens)} / ${formatTokens(row.outputTokens)}", mono = true)
                MagpieCardDivider()
                DetailRow("缓存读取", formatTokens(row.cacheRead), mono = true)
                MagpieCardDivider()
                DetailRow("推理 Token", formatTokens(row.reasoning), mono = true)
                MagpieCardDivider()
                DetailRow("耗时 / TTFT", "${row.ms} ms / ${if (row.ttftMs > 0) "${row.ttftMs} ms" else "—"}", mono = true)
                MagpieCardDivider()
                DetailRow("预估花费", if (row.priced) formatCost(row.cost, currency) else "未定价", mono = true)
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, mono: Boolean = false) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = c.muted, fontSize = 12.sp, modifier = Modifier.width(88.dp))
        Text(
            text = value,
            color = c.fg,
            fontSize = 12.sp,
            fontFamily = if (mono) MagpieMono else null,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SessionsTabContent(
    sessions: List<SessionItem>,
    currency: String,
    loading: Boolean,
) {
    val c = MagpieTheme.colors

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        if (loading) {
            item { LoadingCard("正在加载会话记录…") }
            return@LazyColumn
        }

        if (sessions.isEmpty()) {
            item {
                StatusPlaceholderCard(
                    title = "暂无会话记录",
                    subtitle = "通过网关转发或本地采集到的会话会出现在这里。",
                )
            }
            return@LazyColumn
        }

        item { SectionLabel("最近会话（${sessions.size}）") }

        items(sessions, key = { "${it.agent}:${it.id}" }) { s ->
            val total = s.input + s.output + s.cacheRead
            MagpieCard {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Forum, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                        Text(
                            text = s.title.ifBlank { s.id.take(18).ifBlank { "未命名会话" } },
                            color = c.fg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        PillBadge(s.name.ifBlank { s.agent.ifBlank { "agent" } }, bg = c.accentSoft, fg = c.accent)
                        if (s.gateway) {
                            PillBadge("网关", bg = c.greenSoft, fg = c.green)
                        }
                    }

                    if (s.models.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            s.models.take(5).forEach { m ->
                                PillBadge(m.model, mono = true)
                            }
                            if (s.models.size > 5) {
                                PillBadge("+${s.models.size - 5}")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = formatShortTime(s.last.ifBlank { s.start }),
                            color = c.faint,
                            fontSize = 11.sp,
                            fontFamily = MagpieMono,
                        )
                        Text(
                            text = "${formatTokens(total)} tok · ${formatCost(s.cost, currency)}",
                            color = c.fg2,
                            fontSize = 12.sp,
                            fontFamily = MagpieMono,
                            fontWeight = FontWeight.Medium,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaskingTabContent(
    summary: MaskingSummaryResponse?,
    settings: SettingsSummary?,
    loading: Boolean,
    updatingRedact: Boolean,
    onToggleRedact: (Boolean) -> Unit,
    onOpenMaskingConsole: () -> Unit,
) {
    val c = MagpieTheme.colors

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 20.dp),
    ) {
        if (loading) {
            item { LoadingCard("正在加载脱敏统计…") }
            return@LazyColumn
        }

        val s = summary ?: MaskingSummaryResponse()

        // Hero card
        item {
            MagpieCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.greenSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = c.green, modifier = Modifier.size(19.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("7 天已脱敏次数", color = c.muted, fontSize = 12.sp)
                            Text(
                                text = s.n.toString(),
                                color = c.fg,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.SemiBold,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }
                        PillBadge(
                            text = if (settings?.redact == true) "已开启" else "未开启",
                            bg = if (settings?.redact == true) c.greenSoft else c.amberSoft,
                            fg = if (settings?.redact == true) c.green else c.amber,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    MagpieCardDivider()
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        HeroMiniStat("不同值", s.distinct.toString(), Modifier.weight(1f))
                        HeroMiniStat("请求数", s.requests.toString(), Modifier.weight(1f))
                        HeroMiniStat("已回填", s.putBack.toString(), Modifier.weight(1f))
                        HeroMiniStat("拦截/告警", "${s.blocked}/${s.warned}", Modifier.weight(1f))
                    }
                }
            }
        }

        // Master Privacy Masking switch
        item {
            MagpieCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.PrivacyTip, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("隐私脱敏总开关", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (settings?.maskingOff == true) {
                                "全局脱敏模块已停用（可在 Web 控制台开启）"
                            } else {
                                "转发上游前自动将密钥、隐私字段替换为占位符"
                            },
                            color = if (settings?.maskingOff == true) c.amber else c.muted,
                            fontSize = 11.5.sp,
                        )
                    }
                    Switch(
                        checked = settings?.redact == true,
                        onCheckedChange = onToggleRedact,
                        enabled = settings != null && !updatingRedact,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = c.accentFg,
                            checkedTrackColor = c.accent,
                        ),
                    )
                }
            }
        }

        // Kinds pills
        if (s.kinds.isNotEmpty()) {
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("脱敏类型分布", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            s.kinds.forEach { k ->
                                val tint = maskingKindColor(k.name, c.accent, c.amber, c.red, c.green)
                                PillBadge(
                                    text = "${k.name} · ${k.n}",
                                    bg = tint.copy(alpha = 0.14f),
                                    fg = tint,
                                    mono = true,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top masked values
        item {
            MagpieCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("高频脱敏值（已遮蔽预览）", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    if (s.values.isEmpty()) {
                        Text("近 7 天暂无脱敏记录", color = c.muted, fontSize = 12.5.sp)
                    } else {
                        s.values.take(20).forEachIndexed { idx, v ->
                            if (idx > 0) MagpieCardDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        val tint = maskingKindColor(v.kind, c.accent, c.amber, c.red, c.green)
                                        PillBadge(v.kind.ifBlank { "MASK" }, bg = tint.copy(alpha = 0.14f), fg = tint, mono = true)
                                        if (v.by.isNotBlank()) {
                                            Text(v.by, color = c.faint, fontSize = 10.5.sp)
                                        }
                                    }
                                    Text(
                                        text = v.head.ifBlank { v.p.ifBlank { "***" } },
                                        color = c.fg2,
                                        fontSize = 12.sp,
                                        fontFamily = MagpieMono,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${v.n} 次",
                                        color = c.fg,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                    Text(
                                        text = "${v.requests} 请求",
                                        color = c.muted,
                                        fontSize = 10.5.sp,
                                        style = TextStyle(fontFeatureSettings = "tnum"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Open Web Console Masking Demo button
        item {
            Button(
                onClick = onOpenMaskingConsole,
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.accent,
                    contentColor = c.accentFg,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("在 Web 控制台打开脱敏演示", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun HeroMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    val c = MagpieTheme.colors
    Column(modifier = modifier) {
        Text(
            text = value,
            color = c.fg,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(label, color = c.muted, fontSize = 11.sp)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = MagpieTheme.colors.muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 2.dp),
    )
}

@Composable
private fun LoadingCard(message: String) {
    val c = MagpieTheme.colors
    MagpieCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth(0.6f)
                    .clip(RoundedCornerShape(2.dp)),
                color = c.accent,
                trackColor = c.pill,
            )
            Text(message, color = c.muted, fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun StatusPlaceholderCard(title: String, subtitle: String) {
    val c = MagpieTheme.colors
    MagpieCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(title, color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.muted, fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.redSoft)
            .border(0.8.dp, c.red.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(message, color = c.red, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        TextButton(onClick = onRetry) {
            Text("重试", color = c.red, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun maskingKindColor(kind: String, accent: Color, amber: Color, red: Color, green: Color): Color {
    val k = kind.uppercase()
    return when {
        k.contains("KEY") || k.contains("SECRET") || k.contains("TOKEN") || k.contains("PASS") -> red
        k.contains("CARD") || k.contains("ID") || k.contains("SSN") -> amber
        k.contains("MAIL") || k.contains("PHONE") || k.contains("IP") -> accent
        else -> green
    }
}

private fun formatCompact(v: Double): String = when {
    v >= 1_000_000 -> "%.1fM".format(v / 1_000_000.0)
    v >= 1_000 -> "%.1fK".format(v / 1_000.0)
    v == v.toLong().toDouble() -> v.toLong().toString()
    else -> "%.1f".format(v)
}

private fun formatDuration(secs: Long): String {
    val h = secs / 3600
    val m = (secs % 3600) / 60
    return when {
        h >= 24 -> "${h / 24}天${h % 24}小时"
        h > 0 -> "${h}小时${m}分"
        m > 0 -> "${m}分钟"
        else -> "${secs}秒"
    }
}

private fun formatShortTime(raw: String): String {
    if (raw.isBlank()) return "—"
    return raw.replace('T', ' ').removeSuffix("Z").take(16)
}
