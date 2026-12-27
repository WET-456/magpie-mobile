package com.magpie.mobile.ui.routing

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.GroupModelRef
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RoutingGroupItem
import com.magpie.mobile.data.TraceTotals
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
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var routes by remember { mutableStateOf<List<RouteItem>>(emptyList()) }
    var totals by remember { mutableStateOf(TraceTotals()) }
    var groups by remember { mutableStateOf<List<RoutingGroupItem>>(emptyList()) }
    var availableModels by remember { mutableStateOf<List<GroupModelRef>>(emptyList()) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var detailRoute by remember { mutableStateOf<RouteItem?>(null) }
    var editingGroup by remember { mutableStateOf<RoutingGroupItem?>(null) }
    var showCreateGroup by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    // Load groups
    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        runCatching { app.api.getGroups() }.onSuccess { resp ->
            groups = resp.groups
            availableModels = resp.models
        }
    }

    // Live polling loop for routing trace (every 2.5s while visible)
    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        while (true) {
            runCatching { app.api.getTrace(after = 0) }
                .onSuccess { resp ->
                    totals = resp.totals
                    if (resp.routes.isNotEmpty()) {
                        routes = resp.routes.sortedByDescending { it.id }.take(30)
                    } else {
                        val hist = runCatching { app.api.getRouteHistory() }.getOrNull()
                        if (hist != null) {
                            routes = hist.routes.sortedByDescending { it.id }.take(30)
                        }
                    }
                }
            delay(2500)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "路由",
                        color = c.fg,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                    )
                    Text(
                        text = "实时调度轨迹与多账号容灾路由组",
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(19.dp))
                }
            }
        }

        // Live stage KPI card
        item {
            MagpieCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(kind = if (gatewayReady) DotKind.LIVE else DotKind.IDLE, size = 8.dp)
                        Spacer(Modifier.width(7.dp))
                        Text("实时路由舞台", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        PillBadge("2.5s 轮询", mono = true)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StageCounter(label = "请求", value = totals.requests.toString(), color = c.fg, modifier = Modifier.weight(1f))
                        StageCounter(label = "改道", value = totals.rerouted.toString(), color = c.amber, modifier = Modifier.weight(1f))
                        StageCounter(label = "错误", value = totals.errors.toString(), color = if (totals.errors > 0) c.red else c.muted, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // Recent routes
        item {
            Text(
                text = "最近请求决策 (${routes.size})",
                color = c.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 2.dp),
            )
        }

        if (routes.isEmpty()) {
            item {
                MagpieCard {
                    Text(
                        text = "暂无路由记录。手机端 Agent 或客户端发起一次请求后，将在此实时显示调度过程。",
                        color = c.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            item {
                MagpieCard {
                    routes.take(15).forEachIndexed { idx, r ->
                        if (idx > 0) MagpieCardDivider()
                        RouteRow(r = r, onClick = { detailRoute = r })
                    }
                }
            }
        }

        // Routing groups
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "路由组 (${groups.size})",
                    color = c.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = { showCreateGroup = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                    modifier = Modifier.height(30.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("新建组", fontSize = 12.sp)
                }
            }
        }

        if (groups.isEmpty()) {
            item {
                MagpieCard {
                    Text(
                        text = "暂无路由组。创建路由组后可把多个供应商/账号合并成一个模型 ID，自动容灾切换。",
                        color = c.muted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(groups, key = { it.id }) { g ->
                RoutingGroupCard(
                    g = g,
                    onToggle = { on ->
                        scope.launch {
                            runCatching { app.api.switchGroup(g.id, on) }
                                .onSuccess { groups = it.groups }
                                .onFailure { Toast.makeText(context, "切换失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                        }
                    },
                    onEdit = { editingGroup = g },
                    onDelete = {
                        scope.launch {
                            runCatching { app.api.deleteGroup(g.id) }
                                .onSuccess { groups = it.groups }
                                .onFailure { Toast.makeText(context, "删除失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                        }
                    },
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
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
                    runCatching { app.api.saveGroup(payload) }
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
            .clip(RoundedCornerShape(10.dp))
            .background(c.card2)
            .border(0.6.dp, c.line2, RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp, horizontal = 12.dp),
    ) {
        Text(value, color = color, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, fontFamily = MagpieMono)
        Text(label, color = c.muted, fontSize = 11.sp)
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(kind = dot, size = 7.dp)
            Spacer(Modifier.width(7.dp))
            Text(
                text = r.callerKeyName.ifBlank { r.agent.ifBlank { r.clientName.ifBlank { "client" } } },
                color = c.fg,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(5.dp))
            Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, tint = c.muted, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = r.served.ifBlank { r.model },
                color = c.fg2,
                fontSize = 12.sp,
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
            if (r.provider.isNotBlank()) Text(r.provider, color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
            if (r.ms > 0) Text("${r.ms}ms", color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
            if (r.ttft > 0) Text("TTFT ${r.ttft}ms", color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
            if (r.tokens + r.out > 0) Text(formatTokens((r.tokens + r.out).toLong()), color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
            if (r.priced) Text(formatCost(r.cost), color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutingGroupCard(
    g: RoutingGroupItem,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = MagpieTheme.colors
    val strategyLabel = when (g.routing) {
        "smart" -> "智能 smart"
        "order" -> "顺序 order"
        "rotate" -> "轮询 rotate"
        "usage" -> "用量 usage"
        "pace" -> "配速 pace"
        else -> g.routing
    }
    MagpieCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(g.name, color = if (g.disabled) c.muted else c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(g.ref.ifBlank { "group/${g.id}" }, color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
                }
                Switch(
                    checked = !g.disabled,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(checkedThumbColor = c.accentFg, checkedTrackColor = c.accent),
                )
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                PillBadge(strategyLabel, bg = c.accentSoft, fg = c.accent)
                PillBadge("成员 ${g.members.size}")
                g.members.take(4).forEach { m ->
                    PillBadge(m.substringAfterLast('/'), mono = true)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onEdit, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("编辑", fontSize = 12.sp)
                }
                TextButton(onClick = onDelete, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("删除", color = c.red, fontSize = 12.sp)
                }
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("路由决策详情 #${r.id}", color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            PillBadge("${r.provider} · ${r.served.ifBlank { r.model }}", bg = c.accentSoft, fg = c.accent, mono = true)
            if (r.masked != null && r.masked.n > 0) {
                PillBadge("隐私已脱敏 ${r.masked.n} 处", bg = c.greenSoft, fg = c.green)
            }
            if (r.error.isNotBlank()) {
                Text(r.error, color = c.red, fontSize = 12.sp, fontFamily = MagpieMono)
            }
            if (r.order.isNotEmpty()) {
                Text("候选排序 (${r.order.size})", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                r.order.forEachIndexed { idx, w ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.card2)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${idx + 1}.", color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono)
                        Spacer(Modifier.width(6.dp))
                        Text("${w.name.ifBlank { w.provider }} / ${w.model}", color = c.fg, fontSize = 12.sp, fontFamily = MagpieMono, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${(w.used * 100).toInt()}%", color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
                    }
                }
            }
            if (r.tries.isNotEmpty()) {
                Text("实际尝试 (${r.tries.size})", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                r.tries.forEach { tr ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.card2)
                            .padding(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(if (tr.status in 200..299) DotKind.OK else DotKind.ERROR, size = 7.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(tr.model.ifBlank { tr.id }, color = c.fg, fontSize = 12.sp, fontFamily = MagpieMono, modifier = Modifier.weight(1f))
                            Text("${tr.status} · ${tr.ms}ms", color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
                        }
                        if (tr.error.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(tr.error, color = c.red, fontSize = 11.sp)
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
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 580.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(if (initial == null) "新建路由组" else "编辑路由组", color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("组名", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            SegmentedControl(
                options = listOf("smart" to "智能", "order" to "顺序", "rotate" to "轮询", "usage" to "用量"),
                selected = routing,
                onSelect = { routing = it },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("选择成员模型 (${picked.size})", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            LazyColumn(modifier = Modifier.weight(1f, fill = false).heightIn(max = 260.dp)) {
                items(availableModels, key = { it.id }) { m ->
                    val checked = m.id in picked
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                picked = if (checked) picked - m.id else picked + m.id
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                picked = if (checked) picked - m.id else picked + m.id
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(m.name.ifBlank { m.id }, color = c.fg, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(m.id, color = c.muted, fontSize = 10.5.sp, fontFamily = MagpieMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
            ) {
                Text("保存路由组")
            }
        }
    }
}
