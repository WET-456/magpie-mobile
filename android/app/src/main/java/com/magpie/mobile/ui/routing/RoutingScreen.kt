package com.magpie.mobile.ui.routing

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.GroupModelRef
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RoutingGroupItem
import com.magpie.mobile.data.TraceTotals
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.formatCost
import com.magpie.mobile.ui.components.formatTokens
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Composable
fun RoutingScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: (() -> Unit)? = null,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = app.uiCache

    var routes by remember { mutableStateOf(cache.routes) }
    var totals by remember { mutableStateOf(cache.traceTotals) }
    var groups by remember { mutableStateOf(cache.routingGroups) }
    var availableModels by remember { mutableStateOf(cache.groupModelRefs) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var detailRoute by remember { mutableStateOf<RouteItem?>(null) }
    var editingGroup by remember { mutableStateOf<RoutingGroupItem?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val catalogVersion by app.catalogSync.catalogVersion.collectAsState()
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L && cache.routingLoaded) {
            routes = cache.routes
            totals = cache.traceTotals
            groups = cache.routingGroups
            availableModels = cache.groupModelRefs
        }
    }

    LaunchedEffect(gatewayReady, refreshTick, catalogVersion) {
        if (!gatewayReady) return@LaunchedEffect
        safeSuspendCatching { app.api.getGroups() }.onSuccess { resp ->
            groups = resp.groups
            availableModels = resp.models
            cache.routingGroups = resp.groups
            cache.groupModelRefs = resp.models
            cache.groupCount = resp.groups.size
            cache.routingLoaded = true
        }
    }

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        while (true) {
            safeSuspendCatching { app.api.getTrace(after = 0) }
                .onSuccess { resp ->
                    totals = resp.totals
                    cache.traceTotals = resp.totals
                    if (resp.routes.isNotEmpty()) {
                        val sorted = resp.routes.sortedByDescending { it.id }.take(30)
                        routes = sorted
                        cache.routes = sorted
                    } else {
                        val hist = safeSuspendCatching { app.api.getRouteHistory() }.getOrNull()
                        if (hist != null) {
                            val sorted = hist.routes.sortedByDescending { it.id }.take(30)
                            routes = sorted
                            cache.routes = sorted
                        }
                    }
                    cache.routingLoaded = true
                }
            delay(2500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        ScreenHeader(
            title = "路由",
            leading = onBack?.let { back ->
                {
                    IconButton(onClick = back, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
                    }
                }
            },
            actions = {
                IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { showCreateGroup = true }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "新建路由组", tint = c.fg, modifier = Modifier.size(24.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Live counters card
            item {
                MagpieCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(kind = if (gatewayReady) DotKind.LIVE else DotKind.IDLE, size = 7.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("实时调度", color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            Text("自动刷新", color = c.faint, fontSize = 11.5.sp)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            StageCounter(label = "请求", value = totals.requests.toString(), color = c.fg, modifier = Modifier.weight(1f))
                            StageCounter(label = "改道", value = totals.rerouted.toString(), color = c.amber, modifier = Modifier.weight(1f))
                            StageCounter(label = "错误", value = totals.errors.toString(), color = if (totals.errors > 0) c.red else c.muted, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // Routing groups
            item {
                SectionHeaderText("容灾路由组 (${groups.size})")
            }

            if (groups.isEmpty()) {
                item {
                    MagpieCard(cornerRadius = 20.dp) {
                        Text(
                            text = "尚未创建路由组。点击右上角 + 把多个供应商或账号合并为一个模型 ID 自动容灾。",
                            color = c.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                item {
                    MagpieCard(cornerRadius = 20.dp) {
                        groups.forEachIndexed { idx, g ->
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp)
                            RoutingGroupRow(
                                g = g,
                                onToggle = { on ->
                                    scope.launch {
                                        safeSuspendCatching {
                                            app.catalogSync.runGroupsMutation { app.api.switchGroup(g.id, on) }
                                        }
                                            .onSuccess { groups = it.groups }
                                            .onFailure { Toast.makeText(context, "切换失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                                onEdit = { editingGroup = g },
                                onDelete = {
                                    scope.launch {
                                        safeSuspendCatching {
                                            app.catalogSync.runGroupsMutation { app.api.deleteGroup(g.id) }
                                        }
                                            .onSuccess { groups = it.groups }
                                            .onFailure { Toast.makeText(context, "删除失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Recent traces
            item {
                SectionHeaderText("最近请求 (${routes.size})")
            }

            if (routes.isEmpty()) {
                item {
                    MagpieCard(cornerRadius = 20.dp) {
                        Text(
                            text = "暂无路由记录，手机端 Agent 发起请求后将实时显示。",
                            color = c.muted,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                item {
                    MagpieCard(cornerRadius = 20.dp) {
                        routes.take(15).forEachIndexed { idx, r ->
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp)
                            RouteRow(r = r, onClick = { detailRoute = r })
                        }
                    }
                }
            }
        }
    }

    detailRoute?.let { r ->
        RouteDetailSheet(r = r, onDismiss = { detailRoute = null })
    }

    if (showCreateGroup || editingGroup != null) {
        EditGroupSheet(
            initial = editingGroup,
            availableModels = availableModels,
            onSave = { payload ->
                scope.launch {
                    safeSuspendCatching {
                        app.catalogSync.runGroupsMutation { app.api.saveGroup(payload) }
                    }
                        .onSuccess {
                            groups = it.groups
                            showCreateGroup = false
                            editingGroup = null
                            Toast.makeText(context, "已保存路由组", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { Toast.makeText(context, "保存失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            },
            onDismiss = {
                showCreateGroup = false
                editingGroup = null
            },
        )
    }
}

@Composable
private fun StageCounter(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val c = MagpieTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(c.card2)
            .padding(vertical = 12.dp, horizontal = 12.dp),
    ) {
        Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = MagpieMono)
        Spacer(Modifier.height(2.dp))
        Text(label, color = c.muted, fontSize = 11.5.sp)
    }
}

@Composable
private fun RouteRow(r: RouteItem, onClick: () -> Unit) {
    val c = MagpieTheme.colors
    val dot = when {
        !r.done -> DotKind.LIVE
        r.error.isNotBlank() || r.status >= 400 -> DotKind.ERROR
        r.tries.size > 1 -> DotKind.WARN
        else -> DotKind.OK
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(kind = dot, size = 7.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = r.callerKeyName.ifBlank { r.agent.ifBlank { r.clientName.ifBlank { "client" } } },
                color = c.fg,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(5.dp))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = c.faint, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = r.served.ifBlank { r.model },
                color = c.fg2,
                fontSize = 12.5.sp,
                fontFamily = MagpieMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (r.status > 0) {
                PillBadge(
                    text = r.status.toString(),
                    bg = if (r.status >= 400) c.redSoft else c.greenSoft,
                    fg = if (r.status >= 400) c.red else c.green,
                    mono = true,
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.provider.isNotBlank()) Text(r.provider, color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
            if (r.ms > 0) Text("${r.ms}ms", color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
            if (r.tokens + r.out > 0) Text(formatTokens((r.tokens + r.out).toLong()), color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
            if (r.priced) Text(formatCost(r.cost), color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
        }
    }
}

@Composable
private fun RoutingGroupRow(
    g: RoutingGroupItem,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = MagpieTheme.colors
    val strategyLabel = when (g.routing) {
        "smart" -> "智能"
        "order" -> "顺序"
        "rotate" -> "轮询"
        "usage" -> "用量"
        "pace" -> "配速"
        else -> g.routing
    }
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(g.name, color = if (g.disabled) c.muted else c.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                Text(
                    text = "$strategyLabel · ${g.members.size} 个成员 · ${g.ref.ifBlank { "group/${g.id}" }}",
                    color = c.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(
                checked = !g.disabled,
                onCheckedChange = onToggle,
                colors = magpieSwitchColors(),
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("编辑", fontSize = 12.5.sp)
            }
            TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("删除", color = c.red, fontSize = 12.5.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteDetailSheet(r: RouteItem, onDismiss: () -> Unit) {
    val c = MagpieTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("路由决策 #${r.id}", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            PillBadge("${r.provider} · ${r.served.ifBlank { r.model }}", bg = c.accentSoft, fg = c.accent, mono = true)
            if (r.error.isNotBlank()) {
                Text(r.error, color = c.red, fontSize = 12.sp, fontFamily = MagpieMono)
            }
            if (r.tries.isNotEmpty()) {
                SectionHeaderText("实际尝试 (${r.tries.size})")
                r.tries.forEach { tr ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.card2)
                            .padding(12.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(if (tr.status in 200..299) DotKind.OK else DotKind.ERROR, size = 7.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(tr.model.ifBlank { tr.id }, color = c.fg, fontSize = 12.5.sp, fontFamily = MagpieMono, modifier = Modifier.weight(1f))
                            Text("${tr.status} · ${tr.ms}ms", color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
                        }
                        if (tr.error.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(tr.error, color = c.red, fontSize = 11.5.sp)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditGroupSheet(
    initial: RoutingGroupItem?,
    availableModels: List<GroupModelRef>,
    onSave: (kotlinx.serialization.json.JsonObject) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var routing by remember { mutableStateOf(initial?.routing ?: "smart") }
    var picked by remember { mutableStateOf(initial?.members?.toSet().orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(if (initial == null) "新建路由组" else "编辑路由组", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("组名", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            SegmentedControl(
                options = listOf("smart" to "智能", "order" to "顺序", "rotate" to "轮询", "usage" to "用量"),
                selected = routing,
                onSelect = { routing = it },
                compact = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("选择成员模型 (${picked.size})", color = c.muted, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = 260.dp)) {
                items(availableModels, key = { it.id }) { m ->
                    val checked = m.id in picked
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { picked = if (checked) picked - m.id else picked + m.id }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { picked = if (checked) picked - m.id else picked + m.id },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name.ifBlank { m.id }, color = c.fg, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(m.id, color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val slug = initial?.id ?: name.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "group-${System.currentTimeMillis() % 10000}" }
                    val payload = buildJsonObject {
                        put("id", slug)
                        put("name", name.trim().ifBlank { slug })
                        put("routing", routing)
                        put("members", buildJsonArray { picked.forEach { add(it) } })
                    }
                    onSave(payload)
                },
                enabled = name.isNotBlank() && picked.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
            ) {
                Text("保存路由组")
            }
        }
    }
}
