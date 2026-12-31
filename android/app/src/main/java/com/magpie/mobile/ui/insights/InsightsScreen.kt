package com.magpie.mobile.ui.insights

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.safeSuspendCatching
import kotlinx.coroutines.CancellationException
import com.magpie.mobile.data.SubscriptionQuotaItem
import com.magpie.mobile.data.UsageGroupItem
import com.magpie.mobile.data.UsageRequestRow
import com.magpie.mobile.data.UsageResponse
import com.magpie.mobile.data.UsageSeriesPoint
import com.magpie.mobile.plugins.QuotaPaceMath
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.ExpressiveLoadingIndicator
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieLogoTile
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.T3QuotaBarRow
import com.magpie.mobile.ui.components.formatCost
import com.magpie.mobile.ui.components.formatTokens
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch
import kotlin.math.max

private enum class UsageMode(val label: String) {
    COST("费用"),
    TOKEN("token"),
    LIMITS("限制"),
}

private enum class UsageRankKind { MODELS, PROVIDERS, AGENTS }

private val PERIOD_OPTIONS = listOf(
    "today" to "24小时",
    "7d" to "7天",
    "30d" to "30天",
    "all" to "全部",
)

/**
 * Usage screen modeled directly on T3 Code Mobile:
 * - Clean single top header ("用量" + Request Ledger + Refresh)
 * - Full-height rounded-top white sheet container
 * - Pill segmented control: [ 费用 | token | 限制 ]
 * - Secondary pill period control on 费用 / token: [ 24小时 | 7天 | 30天 | 全部 ]
 * - T3 Code subscription quota cards with lavender bar, hatched track & vertical pace tick on 限制
 */
@Composable
fun InsightsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val cache = app.uiCache
    var mode by remember { mutableStateOf(UsageMode.COST) }
    var period by remember { mutableStateOf("30d") }
    var refreshTick by remember { mutableIntStateOf(0) }
    var currency by remember { mutableStateOf(cache.currency) }

    var loading by remember { mutableStateOf(false) }
    var hasLoadedUsage by remember { mutableStateOf(cache.usageLoaded) }
    var hasLoadedQuotas by remember { mutableStateOf(cache.quotasLoaded) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var usage by remember { mutableStateOf<UsageResponse?>(cache.usageByPeriod[period]) }
    var quotas by remember { mutableStateOf(cache.quotas) }
    var refreshingQuotaKey by remember { mutableStateOf<String?>(null) }
    var checkingInKey by remember { mutableStateOf<String?>(null) }
    var checkingInAll by remember { mutableStateOf(false) }

    // Request ledger bottom sheet
    var showLedgerSheet by remember { mutableStateOf(false) }
    var requestRows by remember { mutableStateOf<List<UsageRequestRow>>(emptyList()) }
    var requestsTotal by remember { mutableIntStateOf(0) }
    var loadingLedger by remember { mutableStateOf(false) }
    var selectedRequest by remember { mutableStateOf<UsageRequestRow?>(null) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L) {
            currency = cache.currency
            cache.usageByPeriod[period]?.let {
                usage = it
                hasLoadedUsage = true
            }
            if (cache.quotasLoaded) {
                quotas = cache.quotas
                hasLoadedQuotas = true
            }
        }
    }

    LaunchedEffect(period) {
        cache.usageByPeriod[period]?.let { usage = it }
    }

    LaunchedEffect(gatewayReady, mode, period, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        val alreadyFresh = refreshTick == 0 && app.preloader.isFresh() && (
            (mode == UsageMode.LIMITS && hasLoadedQuotas) ||
                (mode != UsageMode.LIMITS && cache.usageByPeriod[period] != null)
            )
        if (alreadyFresh) {
            if (mode != UsageMode.LIMITS) usage = cache.usageByPeriod[period]
            return@LaunchedEffect
        }
        loading = true
        errorMsg = null
        try {
            if (mode == UsageMode.LIMITS) {
                val q = app.api.getQuotas(asked = false)
                quotas = q
                hasLoadedQuotas = true
                cache.quotas = q
                cache.quotasLoaded = true
            } else {
                val s = safeSuspendCatching { app.api.getSettings() }.getOrNull()
                if (s != null) {
                    val cur = s.currency.ifBlank { "usd" }
                    currency = cur
                    cache.currency = cur
                }
                val u = app.api.getUsage(period)
                usage = u
                hasLoadedUsage = true
                cache.usageByPeriod = cache.usageByPeriod + (period to u)
                cache.usageLoaded = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = e.message ?: "读取用量失败"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(showLedgerSheet, period, gatewayReady) {
        if (!showLedgerSheet || !gatewayReady) return@LaunchedEffect
        loadingLedger = true
        try {
            safeSuspendCatching { app.api.getUsageRequests(period, offset = 0, limit = 50) }
                .onSuccess { resp ->
                    requestRows = resp.rows
                    requestsTotal = resp.total
                }
                .onFailure { errorMsg = it.message }
        } finally {
            loadingLedger = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        ScreenHeader(
            title = "用量",
            actions = {
                IconButton(
                    onClick = { showLedgerSheet = true },
                    enabled = gatewayReady,
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                        contentDescription = "请求明细",
                        tint = c.fg2,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { refreshTick++ },
                    enabled = gatewayReady && !loading,
                    modifier = Modifier.size(38.dp),
                ) {
                    if (loading) {
                        ExpressiveLoadingIndicator(color = c.accent, size = 20.dp)
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(20.dp))
                    }
                }
            },
        )

        // T3 Code rounded-top crisp opaque sheet
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = c.sheet,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                SegmentedControl(
                    options = UsageMode.entries.map { it to it.label },
                    selected = mode,
                    onSelect = { mode = it },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (mode != UsageMode.LIMITS) {
                    Spacer(Modifier.height(12.dp))
                    SegmentedControl(
                        options = PERIOD_OPTIONS,
                        selected = period,
                        onSelect = { period = it },
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(16.dp))

                if (!gatewayReady) {
                    CenteredHint(
                        text = if (status.phase == DaemonPhase.STARTING) "正在启动本机网关…" else "本机网关未运行",
                    )
                    return@Surface
                }

                errorMsg?.let { err ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.redSoft)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(err, color = c.red, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        TextButton(onClick = { refreshTick++ }) {
                            Text("重试", color = c.red, fontSize = 12.sp)
                        }
                    }
                }

                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    modifier = Modifier.weight(1f),
                    label = "usage_mode",
                ) { activeMode ->
                    when (activeMode) {
                        UsageMode.LIMITS -> LimitsTabContent(
                            quotas = quotas,
                            loading = (loading || !hasLoadedQuotas) && quotas.isEmpty(),
                            refreshingQuotaKey = refreshingQuotaKey,
                            checkingInKey = checkingInKey,
                            checkingInAll = checkingInAll,
                            onRefreshQuota = { item ->
                                val key = "${item.provider}:${item.user}"
                                refreshingQuotaKey = key
                                scope.launch {
                                    safeSuspendCatching {
                                        val updated = app.api.refreshQuota(item.provider, item.user.ifBlank { null })
                                        quotas = updated
                                        cache.quotas = updated
                                        cache.quotasLoaded = true
                                    }.onFailure { errorMsg = it.message ?: "刷新配额失败" }
                                    refreshingQuotaKey = null
                                }
                            },
                            onCheckinQuota = { item ->
                                if (item.checkinKey.isBlank()) return@LimitsTabContent
                                checkingInKey = item.checkinKey
                                scope.launch {
                                    safeSuspendCatching { app.api.checkinAccount(item.checkinBy, item.checkinKey) }
                                        .onSuccess { r ->
                                            val label = item.name.ifBlank { item.provider }
                                            val msg = when (r.outcome) {
                                                "claimed", "done" -> "$label 签到成功${if (r.credit.isNotBlank()) " +${r.credit}" else ""}"
                                                else -> r.msg.ifBlank { "$label：${r.outcome.ifBlank { "已完成" }}" }
                                            }
                                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            safeSuspendCatching { app.api.getQuotas(asked = false) }.onSuccess {
                                                quotas = it
                                                cache.quotas = it
                                                cache.quotasLoaded = true
                                            }
                                        }
                                        .onFailure { Toast.makeText(context, "签到失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    checkingInKey = null
                                }
                            },
                            onCheckinAll = {
                                val targets = quotas.filter { it.checkinKey.isNotBlank() && !it.off }
                                if (targets.isEmpty() || checkingInAll) return@LimitsTabContent
                                checkingInAll = true
                                scope.launch {
                                    var ok = 0
                                    targets.forEach { q ->
                                        safeSuspendCatching { app.api.checkinAccount(q.checkinBy, q.checkinKey) }
                                            .onSuccess { r -> if (r.outcome == "claimed" || r.outcome == "done") ok++ }
                                    }
                                    safeSuspendCatching { app.api.getQuotas(asked = false) }.onSuccess {
                                        quotas = it
                                        cache.quotas = it
                                        cache.quotasLoaded = true
                                    }
                                    checkingInAll = false
                                    Toast.makeText(context, "一键全部签到完成（$ok/${targets.size}）", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )

                        UsageMode.COST -> MetricTabContent(
                            usage = usage,
                            isCost = true,
                            currency = currency,
                            loading = (loading || !hasLoadedUsage) && usage == null,
                            onOpenLedger = { showLedgerSheet = true },
                        )

                        UsageMode.TOKEN -> MetricTabContent(
                            usage = usage,
                            isCost = false,
                            currency = currency,
                            loading = (loading || !hasLoadedUsage) && usage == null,
                            onOpenLedger = { showLedgerSheet = true },
                        )
                    }
                }
            }
        }
    }

    if (showLedgerSheet) {
        RequestLedgerSheet(
            rows = requestRows,
            total = requestsTotal,
            currency = currency,
            loading = loadingLedger,
            onLoadMore = {
                if (loadingLedger || requestRows.size >= requestsTotal) return@RequestLedgerSheet
                loadingLedger = true
                scope.launch {
                    safeSuspendCatching {
                        val next = app.api.getUsageRequests(period, offset = requestRows.size, limit = 50)
                        requestRows = requestRows + next.rows
                        requestsTotal = next.total
                    }
                    loadingLedger = false
                }
            },
            onSelectRow = { selectedRequest = it },
            onDismiss = { showLedgerSheet = false },
        )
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
private fun LimitsTabContent(
    quotas: List<SubscriptionQuotaItem>,
    loading: Boolean,
    refreshingQuotaKey: String?,
    checkingInKey: String?,
    checkingInAll: Boolean,
    onRefreshQuota: (SubscriptionQuotaItem) -> Unit,
    onCheckinQuota: (SubscriptionQuotaItem) -> Unit,
    onCheckinAll: () -> Unit,
) {
    val c = MagpieTheme.colors

    if (loading) {
        CenteredHint("正在读取订阅额度…")
        return
    }
    if (quotas.isEmpty()) {
        CenteredHint("暂无订阅限额数据\n在「供应商」登录订阅账号后，这里会展示剩余额度与消耗配速。")
        return
    }

    val checkinCount = remember(quotas) { quotas.count { it.checkinKey.isNotBlank() && !it.off } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        if (checkinCount > 0) {
            item(key = "checkin-all-bar") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card2,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = c.accent, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "每日签到 · $checkinCount 个账号支持",
                            color = c.fg,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Surface(
                            shape = CircleShape,
                            color = c.primaryBtn,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable(enabled = !checkingInAll, onClick = onCheckinAll),
                        ) {
                            Text(
                                text = if (checkingInAll) "签到中…" else "一键全部签到",
                                color = c.onPrimaryBtn,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        items(quotas, key = { "${it.provider}:${it.user}" }) { item ->
            val key = "${item.provider}:${item.user}"
            val refreshing = refreshingQuotaKey == key
            val checking = checkingInKey != null && checkingInKey == item.checkinKey
            val checkedToday = item.checkin?.outcome == "claimed" || item.checkin?.outcome == "done"
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = c.card2,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        MagpieLogoTile(
                            icon = item.icon,
                            size = 36.dp,
                            container = c.card,
                            monogram = item.name.ifBlank { item.provider }.take(2),
                            dimmed = item.off,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = item.name.ifBlank { item.provider },
                                    color = c.fg,
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.plan.isNotBlank()) {
                                    PillBadge(item.plan)
                                }
                            }
                            val sub = listOf(item.user, item.balance).filter { it.isNotBlank() }.joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(sub, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (item.checkinKey.isNotBlank()) {
                            Surface(
                                shape = CircleShape,
                                color = if (checkedToday) c.greenSoft else c.accentSoft,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !checking) { onCheckinQuota(item) },
                            ) {
                                Text(
                                    text = when {
                                        checking -> "签到中"
                                        checkedToday -> "已签到"
                                        else -> "签到"
                                    },
                                    color = if (checkedToday) c.green else c.accent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        IconButton(
                            onClick = { onRefreshQuota(item) },
                            enabled = !refreshing,
                            modifier = Modifier.size(32.dp),
                        ) {
                            if (refreshing) {
                                ExpressiveLoadingIndicator(color = c.quotaFill, size = 18.dp)
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = "刷新额度", tint = c.muted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    if (item.checkin != null && (item.checkin.outcome.isNotBlank() || item.checkin.past.isNotEmpty())) {
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            val ciText = buildString {
                                when (item.checkin.outcome) {
                                    "claimed", "done" -> {
                                        append("今日已签到")
                                        if (item.checkin.credit.isNotBlank()) append(" +${item.checkin.credit}")
                                        if (item.checkin.streak > 0) append(" · 连签 ${item.checkin.streak} 天")
                                    }
                                    "ineligible" -> append("暂不符合签到条件")
                                    "inactive" -> append("暂无签到活动")
                                    "captcha" -> append("需验证码手动签到")
                                    "own-app" -> append("需在官方 App 内签到")
                                    else -> append(item.checkin.msg.ifBlank { "签到状态：${item.checkin.outcome}" })
                                }
                            }
                            Text(
                                text = ciText,
                                color = if (checkedToday) c.green else c.muted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            val past = item.checkin.past.takeLast(6)
                            if (past.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                    past.forEach { d ->
                                        val dc = when (d.outcome) {
                                            "claimed", "done" -> c.green
                                            "action_required" -> c.amber
                                            "inactive", "ineligible", "captcha", "own-app" -> c.faint
                                            else -> c.red
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(dc),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (item.error.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(item.error, color = c.red, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }

                    if (item.windows.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        item.windows.forEach { w ->
                            val meter = remember(w) { QuotaPaceMath.compute(w) }
                            T3QuotaBarRow(
                                title = w.name.ifBlank { "窗口" },
                                meter = meter,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTabContent(
    usage: UsageResponse?,
    isCost: Boolean,
    currency: String,
    loading: Boolean,
    onOpenLedger: () -> Unit,
) {
    val c = MagpieTheme.colors
    var rankKind by remember { mutableStateOf(UsageRankKind.MODELS) }

    if (loading) {
        CenteredHint("正在汇总用量记录…")
        return
    }
    val u = usage
    if (u == null || u.calls == 0) {
        CenteredHint("当前时间范围内暂无调用记录")
        return
    }

    val totalTokens = u.input + u.output + u.cacheRead
    val hitRateText = u.cacheHitRate?.let { "%.0f%%".format(it * 100.0) } ?: "—"
    val rankedItems = when (rankKind) {
        UsageRankKind.MODELS -> u.models
        UsageRankKind.PROVIDERS -> u.providers
        UsageRankKind.AGENTS -> u.agents
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // Hero summary block
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = c.card2,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = if (isCost) "预估总费用" else "总 Token 消耗",
                        color = c.muted,
                        fontSize = 13.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isCost) formatCost(u.cost, currency) else formatTokens(totalTokens),
                        color = c.fg,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (isCost) {
                            MiniMetric("调用", "${u.calls} 次")
                            MiniMetric("缓存命中", hitRateText)
                            if (u.ttftMs > 0) MiniMetric("首字延迟", "${u.ttftMs}ms")
                        } else {
                            MiniMetric("输入", formatTokens(u.input))
                            MiniMetric("输出", formatTokens(u.output))
                            MiniMetric("缓存读", formatTokens(u.cacheRead))
                        }
                    }
                }
            }
        }

        // Minimal bar chart
        if (u.series.isNotEmpty()) {
            item {
                MinimalUsageChart(
                    series = u.series,
                    isCost = isCost,
                    currency = currency,
                )
            }
        }

        // Ranked breakdown
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = c.card2,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "分布",
                            color = c.fg,
                            fontSize = 15.sp,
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
                            compact = true,
                            modifier = Modifier.width(190.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    if (rankedItems.isEmpty()) {
                        Text("暂无明细", color = c.muted, fontSize = 13.sp)
                    } else {
                        val maxVal = max(
                            1.0,
                            rankedItems.maxOf {
                                if (isCost) it.cost else (it.input + it.output + it.cacheRead).toDouble()
                            },
                        )
                        rankedItems.take(8).forEachIndexed { idx, row ->
                            if (idx > 0) Spacer(Modifier.height(12.dp))
                            RankedRow(
                                item = row,
                                isCost = isCost,
                                maxVal = maxVal,
                                currency = currency,
                            )
                        }
                    }
                }
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(onClick = onOpenLedger) {
                    Text("查看全部请求明细 (${u.calls})", color = c.accent, fontSize = 13.5.sp)
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String) {
    val c = MagpieTheme.colors
    Column {
        Text(label, color = c.faint, fontSize = 11.5.sp)
        Text(
            text = value,
            color = c.fg2,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
    }
}

@Composable
private fun MinimalUsageChart(
    series: List<UsageSeriesPoint>,
    isCost: Boolean,
    currency: String,
) {
    val c = MagpieTheme.colors
    var selectedIdx by remember(series, isCost) { mutableStateOf<Int?>(null) }
    val values = remember(series, isCost) {
        series.map { p -> if (isCost) p.cost else (p.input + p.output + p.cacheRead).toDouble() }
    }
    val rawMax = values.maxOrNull() ?: 0.0
    val maxVal = rawMax.coerceAtLeast(1e-6)
    val fmt: (Double) -> String = { v -> if (isCost) formatCost(v, currency) else formatTokens(v.toLong()) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = c.card2,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val sel = selectedIdx?.let { series.getOrNull(it) }
                Text(
                    text = if (sel != null) "${sel.label.ifBlank { sel.time.take(10) }} · ${fmt(values[selectedIdx!!])}" else "趋势",
                    color = if (sel != null) c.accent else c.fg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "峰值 ${fmt(rawMax)}",
                    color = c.faint,
                    fontSize = 11.5.sp,
                    fontFamily = MagpieMono,
                )
            }
            Spacer(Modifier.height(12.dp))
            val barCol = c.chartBar
            val barHi = c.chartBarTop
            val gridCol = c.line2
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(128.dp)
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
                drawLine(gridCol, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), 0.8.dp.toPx())
                drawLine(gridCol, Offset(0f, h), Offset(w, h), 0.8.dp.toPx())
                val count = values.size
                val slotW = w / count
                val gap = (slotW * 0.30f).coerceIn(2.dp.toPx(), 8.dp.toPx())
                val barW = (slotW - gap).coerceAtLeast(3.dp.toPx())
                val rad = (barW * 0.45f).coerceIn(2.dp.toPx(), 7.dp.toPx())
                values.forEachIndexed { idx, v ->
                    val ratio = (v / maxVal).toFloat().coerceIn(0f, 1f)
                    if (ratio <= 0f) return@forEachIndexed
                    val barH = (ratio * (h - 2.dp.toPx())).coerceAtLeast(4.dp.toPx())
                    val left = idx * slotW + (slotW - barW) / 2f
                    val top = h - barH
                    val clipPath = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = left,
                                top = top,
                                right = left + barW,
                                bottom = h,
                                topLeftCornerRadius = CornerRadius(rad, rad),
                                topRightCornerRadius = CornerRadius(rad, rad),
                            )
                        )
                    }
                    clipPath(clipPath) {
                        val isHi = selectedIdx == idx
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = if (isHi) {
                                    listOf(barHi, barHi.copy(alpha = 0.78f))
                                } else {
                                    listOf(barHi.copy(alpha = 0.72f), barCol)
                                },
                                startY = top,
                                endY = h,
                            ),
                            topLeft = Offset(left, top),
                            size = Size(barW, barH),
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(series.first().label.ifBlank { series.first().time.take(10) }, color = c.faint, fontSize = 10.5.sp, fontFamily = MagpieMono)
                if (series.size >= 2) {
                    Text(series.last().label.ifBlank { series.last().time.take(10) }, color = c.faint, fontSize = 10.5.sp, fontFamily = MagpieMono)
                }
            }
        }
    }
}

@Composable
private fun RankedRow(
    item: UsageGroupItem,
    isCost: Boolean,
    maxVal: Double,
    currency: String,
) {
    val c = MagpieTheme.colors
    val tokens = item.input + item.output + item.cacheRead
    val value = if (isCost) item.cost else tokens.toDouble()
    val frac = (value / maxVal).toFloat().coerceIn(0.03f, 1f)

    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.name.ifBlank { item.id },
                color = c.fg,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isCost) formatCost(item.cost, currency) else formatTokens(tokens),
                color = c.fg,
                fontSize = 13.sp,
                fontFamily = MagpieMono,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(c.quotaTrack),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(frac)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(c.quotaFill),
            )
        }
    }
}

@Composable
private fun CenteredHint(text: String) {
    val c = MagpieTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(c.pill),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = null,
                    tint = c.muted,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = text,
                color = c.muted,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RequestLedgerSheet(
    rows: List<UsageRequestRow>,
    total: Int,
    currency: String,
    loading: Boolean,
    onLoadMore: () -> Unit,
    onSelectRow: (UsageRequestRow) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text("请求明细 ($total)", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            if (loading && rows.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    ExpressiveLoadingIndicator(color = c.accent, size = 34.dp)
                }
            } else if (rows.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                    Text("当前时间范围内暂无请求记录", color = c.muted, fontSize = 13.5.sp)
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                    items(rows) { row ->
                        val dotKind = when {
                            row.err.isNotBlank() || row.status >= 500 -> DotKind.ERROR
                            row.status >= 400 || row.status == 0 -> DotKind.WARN
                            else -> DotKind.OK
                        }
                        val tokens = row.inputTokens + row.outputTokens + row.cacheRead
                        val modelLabel = row.modelName.ifBlank { row.served.ifBlank { row.model } }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectRow(row) }
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusDot(kind = dotKind, size = 7.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(modelLabel, color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${row.agentName.ifBlank { row.agent.ifBlank { "client" } }} · ${row.ms}ms",
                                    color = c.muted,
                                    fontSize = 11.5.sp,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(formatTokens(tokens), color = c.fg, fontSize = 12.5.sp, fontFamily = MagpieMono, fontWeight = FontWeight.Medium)
                                Text(if (row.priced) formatCost(row.cost, currency) else "未定价", color = c.muted, fontSize = 11.sp)
                            }
                        }
                        MagpieCardDivider()
                    }
                    if (rows.size < total) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(onClick = onLoadMore) {
                                    Text("加载更多 (${rows.size}/$total)", color = c.accent)
                                }
                            }
                        }
                    }
                }
            }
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
        containerColor = c.sheet,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("请求详情", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                val isErr = row.err.isNotBlank() || row.status >= 400
                PillBadge(
                    text = "HTTP ${row.status}",
                    bg = if (isErr) c.redSoft else c.greenSoft,
                    fg = if (isErr) c.red else c.green,
                    mono = true,
                )
            }
            if (row.err.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.redSoft)
                        .padding(12.dp),
                ) {
                    Text(row.err, color = c.red, fontSize = 12.sp, fontFamily = MagpieMono)
                }
            }
            MagpieCard(backgroundColor = c.card2, cornerRadius = 18.dp) {
                DetailRow("Agent", row.agentName.ifBlank { row.agent.ifBlank { "—" } })
                MagpieCardDivider(indentStart = 14.dp)
                DetailRow("供应商", row.providerName.ifBlank { row.provider.ifBlank { "—" } })
                MagpieCardDivider(indentStart = 14.dp)
                DetailRow("模型", row.served.ifBlank { row.model.ifBlank { "—" } }, mono = true)
                MagpieCardDivider(indentStart = 14.dp)
                DetailRow("输入 / 输出", "${formatTokens(row.inputTokens)} / ${formatTokens(row.outputTokens)}", mono = true)
                MagpieCardDivider(indentStart = 14.dp)
                DetailRow("缓存 / 耗时", "${formatTokens(row.cacheRead)} · ${row.ms}ms", mono = true)
                MagpieCardDivider(indentStart = 14.dp)
                DetailRow("费用", if (row.priced) formatCost(row.cost, currency) else "未定价", mono = true)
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
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = c.muted, fontSize = 13.sp, modifier = Modifier.width(84.dp))
        Text(
            text = value,
            color = c.fg,
            fontSize = 13.sp,
            fontFamily = if (mono) MagpieMono else null,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}
