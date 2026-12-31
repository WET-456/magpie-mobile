package com.magpie.mobile.ui.routing

import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RoutingGroupItem
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * Full desktop-parity portrait `我的模型 / 路由` screen designed by Opus 5.5:
 * 0. Header (`路由` + `账号打码` eye toggle + Refresh + `+`) & Live sub-row (`路由组 N ›`)
 * 1. Portrait Live Routing Stage (idle pure 56dp app-icon hub; live two-zone dotted-rail stage + `全部重放`)
 * 2. Context Window Treemap / 20x10 Grid, `内容` breakdown, `本会话` scrubber, active-session bars
 * 3. Requests (`请求`: `实时` / `今天 N` / `更早的日期 ⌄`, `按请求` / `按会话`, `指标 ⌄`, `全部重放`)
 * 4. Accounts & Keys (`账号与密钥`: today's provider & key tries/ok/balance/rest health)
 * 5. Failover Routing Groups (`容灾路由组`: full CRUD preserved)
 */
@Composable
fun RoutingScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: (() -> Unit)? = null,
) {
    val c = MagpieTheme.colors
    val palette = routingPalette()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: RoutingViewModel = viewModel(factory = RoutingViewModel.factory(app))

    LifecycleStartEffect(vm) {
        vm.setVisible(true)
        onStopOrDispose { vm.setVisible(false) }
    }

    val stage by vm.stage.collectAsStateWithLifecycle()
    val requests by vm.requests.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val ctxView by vm.context.collectAsStateWithLifecycle()
    val groupsState by vm.groups.collectAsStateWithLifecycle()
    val masker by vm.masker.collectAsStateWithLifecycle()
    val traceMine by vm.traceMine.collectAsStateWithLifecycle()
    val skewMs by vm.skewMs.collectAsStateWithLifecycle()
    val collapsedProviders by vm.collapsedProviders.collectAsStateWithLifecycle()
    val replaying by vm.director.replaying.collectAsStateWithLifecycle()

    val maskOn by app.prefs.maskAccounts.collectAsStateWithLifecycle()
    val ctxLookRaw by app.prefs.ctxLook.collectAsStateWithLifecycle()
    val requestMetrics by app.prefs.requestMetrics.collectAsStateWithLifecycle()
    val ctxLook = if (ctxLookRaw == "grid") CtxLook.Grid else CtxLook.Map

    val reducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val listState = rememberLazyListState()
    var detailRoute by remember { mutableStateOf<RouteItem?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }
    var editingGroup by remember { mutableStateOf<RoutingGroupItem?>(null) }

    // Context local UI interactions
    var selectedTileKey by remember(ctxView.selectedKey, ctxView.selectedIndex) { mutableStateOf<String?>(null) }
    var ctxFilterKind by remember(ctxView.selectedKey) { mutableStateOf<String?>(null) }
    var showAllSessions by remember { mutableStateOf(false) }
    var expandedRequestSessions by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAllRequests by remember(requests.filter, requests.day, requests.bySession) { mutableStateOf(false) }

    // Track whether any ctx-* item is on screen so /api/context only polls when relevant
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.any { info ->
                val k = info.key as? String
                k != null && (k.startsWith("ctx-") || k == "stage")
            }
        }.distinctUntilChanged().collect { vis ->
            vm.setContextVisible(vis)
        }
    }

    // Isolated 1-second clock ONLY when at least one visible request row is live
    val anyLiveRow = requests.rows.any { it.live }
    val tickSeconds = produceState(initialValue = System.currentTimeMillis() / 1000L, anyLiveRow) {
        if (!anyLiveRow) return@produceState
        while (true) {
            value = System.currentTimeMillis() / 1000L
            delay(1000L)
        }
    }

    val gatewayRunning = status.phase == DaemonPhase.RUNNING

    CompositionLocalProvider(
        LocalRoutingPalette provides palette,
        LocalAccountMasker provides masker,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.canvas),
        ) {
            ScreenHeader(
                title = "路由",
                leading = onBack?.let { back ->
                    {
                        IconButton(onClick = back, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "返回",
                                tint = c.fg,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { app.prefs.setMaskAccounts(!maskOn) },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = if (maskOn) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                            contentDescription = "账号打码",
                            tint = if (maskOn) c.fg else c.fg2,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { vm.refreshAll() },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "刷新",
                            tint = c.fg2,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { showCreateGroup = true },
                        modifier = Modifier.size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = "新建路由组",
                            tint = c.fg,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                },
            )

            // Precompute flat session-grouped request entries if `按会话` is active
            val displayedRequests = remember(requests.rows, showAllRequests) {
                if (showAllRequests) requests.rows else requests.rows.take(20)
            }
            val sessionGroups = remember(requests.rows, requests.bySession) {
                if (!requests.bySession) emptyList()
                else {
                    val map = LinkedHashMap<String, MutableList<RequestRow>>()
                    for (r in requests.rows) {
                        val k = r.sessionKey.ifBlank { "__none__" }
                        map.getOrPut(k) { mutableListOf() }.add(r)
                    }
                    map.entries.map { (k, list) ->
                        val title = list.firstOrNull { it.sessionTitle.isNotBlank() }?.sessionTitle
                            ?: if (k == "__none__") "无会话 ID" else k.take(12)
                        Triple(k, title, list)
                    }
                }
            }

            // Compute approximate index of `grp-head` for `路由组 N ›` jump
            val visibleSessions = if (showAllSessions) ctxView.sessions else ctxView.sessions.take(4)

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            ) {
                // 0. Live sub-row
                item(key = "live-row", contentType = "live-row") {
                    val dot = when {
                        !gatewayRunning -> DotKind.IDLE
                        stage.inFlight > 0 -> DotKind.LIVE
                        else -> DotKind.OK
                    }
                    val statusLabel = when {
                        !gatewayRunning -> "本机网关未启动"
                        !traceMine -> "未连接网关 · 显示今天的记录"
                        else -> "实时 · 网关正在做的决定"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusDot(kind = dot, size = 7.dp)
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = statusLabel,
                            color = c.muted,
                            fontSize = 12.5.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    scope.launch {
                                        val idx = listState.layoutInfo.totalItemsCount - 1 -
                                            groupsState.groups.size.coerceAtLeast(1)
                                        listState.animateScrollToItem(idx.coerceAtLeast(0))
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "路由组 ${groupsState.groups.size}",
                                color = c.fg2,
                                fontSize = 12.5.sp,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                contentDescription = null,
                                tint = c.fg2,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }

                // 1. Portrait Live Routing Stage
                item(key = "stage", contentType = "stage") {
                    PortraitRoutingStage(
                        model = stage,
                        director = vm.director,
                        collapsedProviders = collapsedProviders,
                        onToggleProvider = vm::toggleProvider,
                        modifier = Modifier.padding(bottom = 14.dp),
                    )
                }

                // 2. Unified Context Card (treemap/grid + 内容 + 本会话 + active sessions connected by inset hairlines)
                if (ctxView.sessions.isNotEmpty() || ctxView.prompt != null) {
                    val hasItems = ctxView.prompt != null && ctxView.prompt!!.parts.any { it.tokens > 0 }
                    val hasScrub = ctxView.points.size >= 2 || ctxView.breadcrumb.isNotBlank()
                    val hasMoreSess = ctxView.sessions.size > 4
                    val ctxTotalSegs = 1 +
                        (if (hasItems) 1 else 0) +
                        (if (hasScrub) 1 else 0) +
                        visibleSessions.size +
                        (if (hasMoreSess) 1 else 0)
                    var ctxIdx = 0

                    val cardIdx = ctxIdx++
                    item(key = "ctx-card", contentType = "ctx-card") {
                        ContextWindowCard(
                            view = ctxView,
                            look = ctxLook,
                            onLook = { look -> app.prefs.setCtxLook(if (look == CtxLook.Grid) "grid" else "map") },
                            selectedTile = selectedTileKey,
                            filterKind = ctxFilterKind,
                            onTile = { tile ->
                                if (tile == null || selectedTileKey == tile.key) {
                                    selectedTileKey = null
                                    ctxFilterKind = null
                                } else {
                                    selectedTileKey = tile.key
                                    ctxFilterKind = tile.kind
                                }
                            },
                            onSelectSession = { k -> vm.selectSession(k) },
                            reducedMotion = reducedMotion,
                            shape = groupedSegmentShape(cardIdx, ctxTotalSegs),
                        )
                    }

                    if (hasItems) {
                        val p = ctxView.prompt!!
                        val itemsIdx = ctxIdx++
                        item(key = "ctx-items", contentType = "ctx-items") {
                            ContextItemsList(
                                prompt = p,
                                filterKind = ctxFilterKind,
                                onFilter = { k ->
                                    ctxFilterKind = k
                                    selectedTileKey = null
                                },
                                highlightKey = selectedTileKey,
                                onItem = { kind, itemKey ->
                                    if (selectedTileKey == itemKey) {
                                        selectedTileKey = null
                                    } else {
                                        selectedTileKey = itemKey
                                        ctxFilterKind = kind
                                    }
                                },
                                shape = groupedSegmentShape(itemsIdx, ctxTotalSegs),
                                showTopDivider = true,
                            )
                        }
                    }

                    if (hasScrub) {
                        val scrubIdx = ctxIdx++
                        item(key = "ctx-scrub", contentType = "ctx-scrub") {
                            SessionScrubber(
                                view = ctxView,
                                onSelectIndex = vm::selectPoint,
                                shape = groupedSegmentShape(scrubIdx, ctxTotalSegs),
                                showTopDivider = true,
                            )
                        }
                    }

                    val sessStartIdx = ctxIdx
                    ctxIdx += visibleSessions.size
                    itemsIndexed(
                        items = visibleSessions,
                        key = { _, bar -> "ctx-sess-${bar.key}" },
                        contentType = { _, _ -> "ctx-sess" },
                    ) { idx, bar ->
                        SessionBarRow(
                            bar = bar,
                            selected = bar.key == ctxView.selectedKey,
                            shape = groupedSegmentShape(sessStartIdx + idx, ctxTotalSegs),
                            showDivider = true,
                            onClick = { vm.selectSession(bar.key) },
                        )
                    }

                    if (hasMoreSess) {
                        val moreIdx = ctxIdx++
                        item(key = "ctx-sess-more", contentType = "ctx-sess-more") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(groupedSegmentShape(moreIdx, ctxTotalSegs))
                                    .background(c.card)
                                    .clickable { showAllSessions = !showAllSessions },
                            ) {
                                MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                                Text(
                                    text = if (showAllSessions) "收起会话列表" else "显示全部 ${ctxView.sessions.size} 个会话",
                                    color = c.fg2,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }

                    item(key = "ctx-spacer", contentType = "spacer") {
                        Spacer(Modifier.height(16.dp))
                    }
                }

                // 3. Requests (`请求`) — rows seamlessly connected inside one rounded card with inset hairlines
                item(key = "req-head", contentType = "req-head") {
                    RequestsHeader(
                        model = requests,
                        replaying = replaying,
                        onReplay = {
                            vm.replayListed()
                            scope.launch { listState.animateScrollToItem(1) }
                        },
                        onStopReplay = vm::stopReplay,
                        metrics = requestMetrics,
                        onMetrics = { app.prefs.setRequestMetrics(it) },
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }

                item(key = "req-filters", contentType = "req-filters") {
                    RequestsFilters(
                        model = requests,
                        onFilter = { f, d -> vm.setFilter(f, d) },
                        onBySession = vm::setBySession,
                        modifier = Modifier.padding(bottom = 10.dp),
                    )
                }

                if (requests.rows.isEmpty()) {
                    item(key = "req-empty", contentType = "req-empty") {
                        MagpieCard(cornerRadius = 20.dp) {
                            Text(
                                text = "暂无路由记录，手机端 Agent 发起请求后将实时显示。",
                                color = c.muted,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(18.dp),
                            )
                        }
                    }
                } else if (!requests.bySession) {
                    val hasMoreReqs = requests.rows.size > 20
                    val totalSegs = displayedRequests.size + (if (hasMoreReqs) 1 else 0)
                    itemsIndexed(
                        items = displayedRequests,
                        key = { _, row -> "req-${row.id}" },
                        contentType = { _, _ -> "req-row" },
                    ) { idx, row ->
                        RequestRowItem(
                            row = row,
                            shape = groupedSegmentShape(idx, totalSegs),
                            showDivider = idx > 0,
                            tickSeconds = tickSeconds,
                            skewMs = skewMs,
                            onClick = { detailRoute = row.route },
                        )
                    }
                    if (hasMoreReqs) {
                        item(key = "req-more", contentType = "req-more") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(groupedSegmentShape(totalSegs - 1, totalSegs))
                                    .background(c.card)
                                    .clickable { showAllRequests = !showAllRequests },
                            ) {
                                MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                                Text(
                                    text = if (showAllRequests) "收起" else "显示全部 ${requests.rows.size} 条请求",
                                    color = c.fg2,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                )
                            }
                        }
                    }
                } else {
                    val totalSessionSegs = sessionGroups.sumOf { (sessKey, _, rowsInSession) ->
                        1 + (if (sessKey in expandedRequestSessions) rowsInSession.size else rowsInSession.take(1).size)
                    }
                    var runningIdx = 0
                    sessionGroups.forEach { (sessKey, title, rowsInSession) ->
                        val isExp = sessKey in expandedRequestSessions
                        val visibleInGroup = if (isExp) rowsInSession else rowsInSession.take(1)
                        val headIdx = runningIdx++
                        item(key = "reqs-head-$sessKey", contentType = "reqs-head") {
                            SessionGroupHeader(
                                title = title,
                                count = rowsInSession.size,
                                expanded = isExp,
                                shape = groupedSegmentShape(headIdx, totalSessionSegs),
                                showDivider = headIdx > 0,
                                onToggle = {
                                    expandedRequestSessions = if (isExp) {
                                        expandedRequestSessions - sessKey
                                    } else {
                                        expandedRequestSessions + sessKey
                                    }
                                },
                            )
                        }
                        val rowStart = runningIdx
                        runningIdx += visibleInGroup.size
                        itemsIndexed(
                            items = visibleInGroup,
                            key = { _, row -> "reqs-$sessKey-${row.id}" },
                            contentType = { _, _ -> "req-row" },
                        ) { idx, row ->
                            RequestRowItem(
                                row = row,
                                shape = groupedSegmentShape(rowStart + idx, totalSessionSegs),
                                showDivider = true,
                                tickSeconds = tickSeconds,
                                skewMs = skewMs,
                                onClick = { detailRoute = row.route },
                            )
                        }
                    }
                }

                // 4. Accounts & Keys (`账号与密钥`) — providers seamlessly connected with inset hairlines
                if (accounts.isNotEmpty()) {
                    item(key = "acct-head", contentType = "acct-head") {
                        AccountsHeader(
                            onRefresh = vm::reloadHistory,
                            modifier = Modifier.padding(top = 18.dp, bottom = 8.dp),
                        )
                    }
                    itemsIndexed(
                        items = accounts,
                        key = { _, card -> "acct-${card.id}" },
                        contentType = { _, _ -> "acct-card" },
                    ) { idx, card ->
                        AccountProviderCardView(
                            card = card,
                            shape = groupedSegmentShape(idx, accounts.size),
                            showTopDivider = idx > 0,
                        )
                    }
                }

                // 5. Failover Routing Groups (`容灾路由组`) — groups seamlessly connected with inset hairlines
                item(key = "grp-head", contentType = "grp-head") {
                    SectionHeaderText(
                        text = "容灾路由组 (${groupsState.groups.size})",
                        modifier = Modifier.padding(top = 18.dp, bottom = 6.dp),
                    )
                }
                if (groupsState.groups.isEmpty()) {
                    item(key = "grp-empty", contentType = "grp-empty") {
                        MagpieCard(cornerRadius = 20.dp) {
                            Text(
                                text = "尚未创建路由组。点击右上角 + 把多个供应商或账号合并为一个模型 ID 自动容灾。",
                                color = c.muted,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                modifier = Modifier.padding(18.dp),
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = groupsState.groups,
                        key = { _, g -> "grp-${g.id}" },
                        contentType = { _, _ -> "grp-row" },
                    ) { idx, g ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(groupedSegmentShape(idx, groupsState.groups.size))
                                .background(c.card),
                        ) {
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                            RoutingGroupRow(
                                g = g,
                                onToggle = { on ->
                                    vm.switchGroup(g.id, on) { err ->
                                        Toast.makeText(context, err.message ?: "切换失败", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onEdit = { editingGroup = g },
                                onDelete = {
                                    vm.deleteGroup(g.id) { res ->
                                        res.onSuccess {
                                            Toast.makeText(context, "已删除路由组", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "删除失败: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        detailRoute?.let { r ->
            RouteDetailSheet(
                route = r,
                masker = masker,
                onDismiss = { detailRoute = null },
            )
        }

        if (showCreateGroup || editingGroup != null) {
            EditGroupSheet(
                initial = editingGroup,
                availableModels = groupsState.availableModels,
                onSave = { payload ->
                    vm.saveGroup(payload) { res ->
                        res.onSuccess {
                            showCreateGroup = false
                            editingGroup = null
                            Toast.makeText(context, "已保存路由组", Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "保存失败: ${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onDismiss = {
                    showCreateGroup = false
                    editingGroup = null
                },
            )
        }
    }
}
