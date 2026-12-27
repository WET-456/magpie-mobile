package com.magpie.mobile.ui.agents

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.magpie.mobile.agents.AgentConfigSnippet
import com.magpie.mobile.agents.DetectedMobileAgent
import com.magpie.mobile.agents.MobileAgentCatalog
import com.magpie.mobile.agents.MobileAgentConfigBuilder
import com.magpie.mobile.agents.MobileAgentSpec
import com.magpie.mobile.agents.TermuxSubAgent
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.ModelPickOption
import com.magpie.mobile.ui.components.ModelPickerSheet
import com.magpie.mobile.ui.components.MonogramBadge
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.QrCodeDialog
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch

@Composable
fun AgentsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onOpenConsole: (String) -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var detected by remember { mutableStateOf(MobileAgentCatalog.detect(context)) }
    var modelOptions by remember { mutableStateOf<List<ModelPickOption>>(emptyList()) }
    var servedModels by remember { mutableIntStateOf(0) }
    var recentAgents by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showMoreSection by remember { mutableStateOf(true) }

    var activeWireAgent by remember { mutableStateOf<DetectedMobileAgent?>(null) }
    var modelPickerTarget by remember { mutableStateOf<MobileAgentSpec?>(null) }

    // Local mirror of per-agent selected model for instant UI feedback
    var selectedModels by remember {
        mutableStateOf(
            MobileAgentCatalog.all.associate { it.id to app.prefs.agentSelectedModel(it.id) }
        )
    }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady, refreshTick) {
        detected = MobileAgentCatalog.detect(context)
        if (!gatewayReady) return@LaunchedEffect
        loading = true
        runCatching {
            val opts = mutableListOf<ModelPickOption>()
            val groupsResp = runCatching { app.api.getGroups() }.getOrNull()
            groupsResp?.groups?.filter { !it.disabled }?.forEach { g ->
                opts += ModelPickOption(
                    id = g.ref.ifBlank { "group/${g.id}" },
                    label = g.name,
                    group = "路由组",
                    note = g.routing,
                )
            }
            val provResp = runCatching { app.api.getProviders() }.getOrNull()
            var count = 0
            provResp?.providers?.filter { !it.off }?.forEach { p ->
                p.models.filter { it.on && !it.disabled }.forEach { m ->
                    count++
                    opts += ModelPickOption(
                        id = "${p.id}/${m.id}",
                        label = m.name.ifBlank { m.id },
                        group = p.label,
                        isFree = m.free || m.zero,
                    )
                }
            }
            servedModels = provResp?.gateway?.models?.takeIf { it > 0 } ?: count
            modelOptions = opts
            val trace = runCatching { app.api.getTrace(0) }.getOrNull()
            recentAgents = trace?.routes?.mapNotNull { r ->
                val hint = (r.callerKeyName + " " + r.agent + " " + r.clientName).lowercase()
                MobileAgentCatalog.all.firstOrNull { spec -> hint.contains(spec.id) }?.id
            }?.toSet().orEmpty()
        }
        loading = false
    }

    val installedList = remember(detected) { detected.filter { it.isInstalled } }
    val otherList = remember(detected) { detected.filter { !it.isInstalled } }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "手机端 Agent",
                        color = c.fg,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                    )
                    Text(
                        text = "一键把本机网关接入热门移动端 Agent 与 Termux CLI",
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(
                    onClick = { refreshTick++ },
                    modifier = Modifier.size(36.dp),
                ) {
                    if (loading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }

        // Quick-connect live gateway banner (Orca/T3 inbox card style)
        item {
            val endpoint = "${status.gatewayUrl.trimEnd('/')}/v1"
            val dot = when (status.phase) {
                DaemonPhase.RUNNING -> DotKind.LIVE
                DaemonPhase.STARTING -> DotKind.WARN
                DaemonPhase.ERROR -> DotKind.ERROR
                DaemonPhase.STOPPED -> DotKind.IDLE
            }
            MagpieCard {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(kind = dot, size = 8.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when (status.phase) {
                                DaemonPhase.RUNNING -> "网关运行中"
                                DaemonPhase.STARTING -> "正在启动网关…"
                                DaemonPhase.ERROR -> "网关异常"
                                DaemonPhase.STOPPED -> "网关已停止"
                            },
                            color = c.fg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.weight(1f))
                        PillBadge("已装 ${installedList.size}")
                        Spacer(Modifier.width(6.dp))
                        PillBadge("模型 $servedModels", bg = c.accentSoft, fg = c.accent)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(9.dp))
                            .background(c.card2)
                            .border(0.6.dp, c.line, RoundedCornerShape(9.dp))
                            .clickable { copyToClipboard(context, "Base URL", endpoint, "已复制 OpenAI Base URL") }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = endpoint,
                            color = c.fg2,
                            fontSize = 12.sp,
                            fontFamily = MagpieMono,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.muted, modifier = Modifier.size(15.dp))
                    }
                    if (!status.error.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(status.error, color = c.red, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Installed on phone section
        if (installedList.isNotEmpty()) {
            item {
                Text(
                    text = "已安装到本机 (${installedList.size})",
                    color = c.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp),
                )
            }
            item {
                MagpieCard {
                    installedList.forEachIndexed { idx, item ->
                        if (idx > 0) MagpieCardDivider()
                        MobileAgentRow(
                            item = item,
                            isLive = item.spec.id in recentAgents,
                            selectedModel = selectedModels[item.spec.id].orEmpty(),
                            onPickModel = { modelPickerTarget = item.spec },
                            onConfigure = { activeWireAgent = item },
                            onLaunch = {
                                val pkg = item.installedPackage ?: return@MobileAgentRow
                                if (!MobileAgentCatalog.launchApp(context, pkg)) {
                                    Toast.makeText(context, "无法启动 ${item.spec.name}", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }
                }
            }
        }

        // More popular mobile agents section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showMoreSection = !showMoreSection }
                    .padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (installedList.isEmpty()) "热门手机端 Agent（点击预览配置）" else "更多热门手机端 Agent (${otherList.size})",
                    color = c.muted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (showMoreSection) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = c.muted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (showMoreSection) {
            item {
                MagpieCard {
                    otherList.forEachIndexed { idx, item ->
                        if (idx > 0) MagpieCardDivider()
                        MobileAgentRow(
                            item = item,
                            isLive = item.spec.id in recentAgents,
                            selectedModel = selectedModels[item.spec.id].orEmpty(),
                            onPickModel = { modelPickerTarget = item.spec },
                            onConfigure = { activeWireAgent = item },
                            onLaunch = null,
                        )
                    }
                }
            }
        }

        // Shortcut into desktop web console Agents view (for Termux/remote desktop agents)
        item {
            MagpieCard(onClick = { onOpenConsole("agents") }) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("在完整控制台查看全部远程 / 桌面 Agent", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("含 Profile 方案切换与远程设备管理", color = c.muted, fontSize = 11.5.sp)
                    }
                    Icon(Icons.AutoMirrored.Outlined.Launch, contentDescription = null, tint = c.muted, modifier = Modifier.size(15.dp))
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    // Wire Bottom Sheet
    activeWireAgent?.let { target ->
        AgentWireSheet(
            app = app,
            status = status,
            detected = target,
            boundModel = selectedModels[target.spec.id].orEmpty(),
            onDismiss = { activeWireAgent = null },
        )
    }

    // Model picker for binding default alias on the agent's dedicated caller key
    modelPickerTarget?.let { spec ->
        val current = selectedModels[spec.id].orEmpty()
        ModelPickerSheet(
            title = "为 ${spec.name} 选择默认模型",
            options = modelOptions,
            current = current,
            onPick = { picked ->
                app.prefs.setAgentSelectedModel(spec.id, picked)
                selectedModels = selectedModels.toMutableMap().apply { put(spec.id, picked) }
                if (gatewayReady) {
                    scope.launch {
                        runCatching {
                            val (keyId, _) = app.api.ensureCallerKeyForAgent(spec.id, spec.name)
                            if (keyId.isNotBlank()) {
                                app.api.setCallerKeyAlias(keyId, "default", picked)
                            }
                        }.onSuccess {
                            Toast.makeText(context, "已绑定 $picked", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, "已本地记录，网关绑定失败: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Toast.makeText(context, "已选择 $picked（网关启动后同步）", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { modelPickerTarget = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MobileAgentRow(
    item: DetectedMobileAgent,
    isLive: Boolean,
    selectedModel: String,
    onPickModel: () -> Unit,
    onConfigure: () -> Unit,
    onLaunch: (() -> Unit)?,
) {
    val c = MagpieTheme.colors
    val spec = item.spec
    val accent = Color(spec.accentHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onConfigure)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            MonogramBadge(text = spec.shortCode, accent = accent, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = spec.name,
                        color = c.fg,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(6.dp))
                    if (isLive) {
                        StatusDot(kind = DotKind.LIVE, size = 7.dp)
                        Spacer(Modifier.width(4.dp))
                    }
                    if (item.isInstalled) {
                        PillBadge("已安装", bg = c.greenSoft, fg = c.green)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = spec.subtitleZh,
                    color = c.muted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(7.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    PillBadge(spec.category.labelZh)
                    spec.protocols.forEach { proto ->
                        PillBadge(proto, mono = true)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Model picker chip
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.card2)
                    .border(0.6.dp, c.line, RoundedCornerShape(8.dp))
                    .clickable(onClick = onPickModel)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.muted, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = selectedModel.ifBlank { "选择默认模型…" },
                    color = if (selectedModel.isBlank()) c.muted else c.fg,
                    fontSize = 11.5.sp,
                    fontFamily = if (selectedModel.isNotBlank()) MagpieMono else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            OutlinedButton(
                onClick = onConfigure,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(0.8.dp, c.line),
                modifier = Modifier.height(32.dp),
            ) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = c.fg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("配置", color = c.fg, fontSize = 12.sp)
            }

            if (onLaunch != null) {
                Button(
                    onClick = onLaunch,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("启动", fontSize = 12.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AgentWireSheet(
    app: MagpieApplication,
    status: DaemonStatus,
    detected: DetectedMobileAgent,
    boundModel: String,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spec = detected.spec

    var callerKey by remember(spec.id) { mutableStateOf(app.prefs.agentCallerKeySecret(spec.id)) }
    var keyLoading by remember { mutableStateOf(false) }
    var termuxSub by remember { mutableStateOf(TermuxSubAgent.CLAUDE) }
    var generatedSnippets by remember { mutableStateOf<List<AgentConfigSnippet>?>(null) }
    var generating by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }

    LaunchedEffect(spec.id, status.phase) {
        if (callerKey.isBlank() && status.phase == DaemonPhase.RUNNING) {
            keyLoading = true
            runCatching {
                app.api.ensureCallerKeyForAgent(spec.id, spec.name)
            }.onSuccess { (_, secret) ->
                if (secret.isNotBlank()) callerKey = secret
            }
            keyLoading = false
        }
    }

    val effectiveKey = callerKey.ifBlank { "magpie" }
    val baseSnippets = remember(spec.id, status.gatewayUrl, effectiveKey, boundModel, termuxSub) {
        MobileAgentConfigBuilder.buildSnippets(
            agentId = spec.id,
            gatewayUrl = status.gatewayUrl,
            apiKey = effectiveKey,
            model = boundModel,
            termuxSub = termuxSub,
        )
    }
    val allSnippets = generatedSnippets ?: baseSnippets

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
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Sheet Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonogramBadge(spec.shortCode, Color(spec.accentHex), size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(spec.name, color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(spec.subtitleZh, color = c.muted, fontSize = 11.5.sp)
                }
                if (spec.supportsQr) {
                    IconButton(onClick = { showQr = true }) {
                        Icon(Icons.Outlined.QrCode2, contentDescription = "二维码", tint = c.fg2)
                    }
                }
            }

            // Dedicated caller key card
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = c.card2,
                border = BorderStroke(0.6.dp, c.line),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Key, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("专属网关密钥 (mobile-${spec.id})", color = c.muted, fontSize = 11.sp)
                        Text(
                            text = when {
                                keyLoading -> "正在自动签发…"
                                callerKey.isNotBlank() -> callerKey
                                else -> "magpie（网关就绪后自动签发专属 Key）"
                            },
                            color = c.fg,
                            fontSize = 12.sp,
                            fontFamily = MagpieMono,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { copyToClipboard(context, "API Key", effectiveKey, "已复制密钥") },
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(16.dp))
                    }
                }
            }

            // Termux sub-agent selector & native gateway generator
            if (spec.id == "termux") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TermuxSubAgent.entries) { sub ->
                        FilterChip(
                            selected = termuxSub == sub,
                            onClick = {
                                termuxSub = sub
                                generatedSnippets = null
                            },
                            label = { Text(sub.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.accentSoft,
                                selectedLabelColor = c.accent,
                            ),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            generating = true
                            scope.launch {
                                runCatching {
                                    app.api.generateAgentConfig(
                                        agent = termuxSub.id,
                                        gatewayUrl = status.gatewayUrl,
                                        callerKey = effectiveKey,
                                        model = boundModel,
                                    )
                                }.onSuccess { resp ->
                                    if (resp.files.isNotEmpty()) {
                                        generatedSnippets = resp.files.map { f ->
                                            AgentConfigSnippet(
                                                title = f.path,
                                                content = f.content,
                                                note = resp.notes.joinToString(" "),
                                            )
                                        }
                                        Toast.makeText(context, "已通过网关生成 ${resp.files.size} 个配置文件", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "网关未返回文件，已保留预设脚本", Toast.LENGTH_SHORT).show()
                                    }
                                }.onFailure {
                                    Toast.makeText(context, "该 CLI 暂不支持自动生成或密钥受限：${it.message}", Toast.LENGTH_SHORT).show()
                                }
                                generating = false
                            }
                        },
                        enabled = !generating && status.phase == DaemonPhase.RUNNING,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(0.8.dp, c.line),
                    ) {
                        if (generating) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        } else {
                            Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text("通过网关生成", fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            val cmd = allSnippets.firstOrNull()?.content.orEmpty()
                            if (MobileAgentCatalog.runInTermux(context, cmd)) {
                                Toast.makeText(context, "已发送到 Termux 执行", Toast.LENGTH_SHORT).show()
                            } else {
                                copyToClipboard(context, "Termux Command", cmd, "未检测到 Termux 授权，已复制命令")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                    ) {
                        Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("在 Termux 执行", fontSize = 12.sp)
                    }
                }
            }

            // Config snippet cards
            allSnippets.forEach { snippet ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.card2,
                    border = BorderStroke(0.6.dp, c.line),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = snippet.title,
                                color = c.fg,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { copyToClipboard(context, snippet.title, snippet.content) },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(15.dp))
                            }
                            IconButton(
                                onClick = {
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, snippet.content)
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(send, snippet.title)) }
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = "分享", tint = c.fg2, modifier = Modifier.size(15.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bg)
                                .border(0.5.dp, c.line2, RoundedCornerShape(8.dp))
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
                        ) {
                            Text(
                                text = snippet.content,
                                color = c.fg,
                                fontSize = 11.5.sp,
                                fontFamily = MagpieMono,
                                lineHeight = 16.sp,
                            )
                        }
                        if (snippet.note.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(snippet.note, color = c.muted, fontSize = 11.sp, lineHeight = 15.sp)
                        }
                    }
                }
            }

            // Bottom links
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (spec.githubRepo.isNotBlank()) {
                    TextButton(onClick = { MobileAgentCatalog.openExternalUrl(context, spec.githubUrl()) }) {
                        Icon(Icons.AutoMirrored.Outlined.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("GitHub: ${spec.githubRepo}", fontSize = 12.sp)
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                TextButton(onClick = onDismiss) {
                    Text("完成")
                }
            }
        }
    }

    if (showQr) {
        QrCodeDialog(
            title = "${spec.name} 快捷导入",
            payload = MobileAgentConfigBuilder.buildQrPayload(spec.id, status.gatewayUrl, effectiveKey, boundModel),
            subtitle = "${status.gatewayUrl.trimEnd('/')}/v1",
            onDismiss = { showQr = false },
        )
    }
}
