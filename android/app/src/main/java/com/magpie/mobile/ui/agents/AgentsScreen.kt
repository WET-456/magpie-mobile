package com.magpie.mobile.ui.agents

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NetworkCheck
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.agents.AgentConfigSnippet
import com.magpie.mobile.agents.AgentProtocol
import com.magpie.mobile.agents.DetectedMobileAgent
import com.magpie.mobile.agents.MobileAgentCatalog
import com.magpie.mobile.agents.MobileAgentConfigBuilder
import com.magpie.mobile.agents.MobileAgentSpec
import com.magpie.mobile.agents.TermuxSubAgent
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.GatewayProbeResult
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MobileAgentIcon
import com.magpie.mobile.ui.components.ModelPickOption
import com.magpie.mobile.ui.components.ModelPickerSheet
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.QrCodeDialog
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.components.saveQrCodeToGallery
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Minimalist Home screen modeled on Desktop Magpie + Orca Mobile:
 * - Authentic app icons for every mobile Agent (installed system launcher icon or bundled official artwork).
 * - Hydrates immediately from [MagpieApplication.uiCache] for zero flicker when switching tabs.
 * - Full working model connection sheet: protocol switcher, 1-tap per-field copy, real `/v1/models`
 *   connectivity probe, real `ai-provider:v1` RikkaHub QR + gallery save, `chatbox://` deep-link import,
 *   `dshgo://open/models` direct jump, and BotDrop `openclaw.json` / Termux CLI generators.
 */
@Composable
fun AgentsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onOpenQr: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = app.uiCache

    val pinnedIds by app.prefs.pinnedAgentIds.collectAsState()
    val disabledIds by app.prefs.disabledAgentIds.collectAsState()

    var detected by remember {
        mutableStateOf(
            cache.detectedAgents.ifEmpty {
                MobileAgentCatalog.detect(context).also { cache.detectedAgents = it }
            }
        )
    }
    var modelOptions by remember { mutableStateOf(cache.modelOptions) }
    var servedModels by remember { mutableIntStateOf(cache.servedModels) }
    var recentAgents by remember { mutableStateOf(cache.recentAgents) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var showOtherExpanded by remember { mutableStateOf(false) }
    var showManageSheet by remember { mutableStateOf(false) }
    var activeWireAgent by remember { mutableStateOf<DetectedMobileAgent?>(null) }
    var modelPickerTarget by remember { mutableStateOf<MobileAgentSpec?>(null) }

    var selectedModels by remember {
        mutableStateOf(
            MobileAgentCatalog.all.associate { it.id to app.prefs.agentSelectedModel(it.id) }
        )
    }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady, refreshTick) {
        val freshDetected = MobileAgentCatalog.detect(context)
        detected = freshDetected
        cache.detectedAgents = freshDetected
        if (!gatewayReady) return@LaunchedEffect
        runCatching {
            coroutineScope {
                val groupsDef = async { runCatching { app.api.getGroups() }.getOrNull() }
                val provDef = async { runCatching { app.api.getProviders() }.getOrNull() }
                val traceDef = async { runCatching { app.api.getTrace(0) }.getOrNull() }
                val groupsResp = groupsDef.await()
                val provResp = provDef.await()
                val trace = traceDef.await()

                val opts = mutableListOf<ModelPickOption>()
                groupsResp?.groups?.filter { !it.disabled }?.forEach { g ->
                    opts += ModelPickOption(
                        id = g.ref.ifBlank { "group/${g.id}" },
                        label = g.name,
                        group = "路由组",
                        note = g.routing,
                    )
                }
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
                val finalCount = provResp?.gateway?.models?.takeIf { it > 0 } ?: count
                val recent = trace?.routes?.mapNotNull { r ->
                    val hint = (r.callerKeyName + " " + r.agent + " " + r.clientName).lowercase()
                    MobileAgentCatalog.all.firstOrNull { spec -> hint.contains(spec.id) }?.id
                }?.toSet().orEmpty()

                servedModels = finalCount
                modelOptions = opts
                recentAgents = recent
                cache.servedModels = finalCount
                cache.modelOptions = opts
                cache.recentAgents = recent
                cache.agentsLoaded = true
            }
        }
    }

    // Active on Home = (installed AND not explicitly switched off) OR manually pinned
    val activeHomeAgents = remember(detected, pinnedIds, disabledIds) {
        detected.filter { item ->
            val id = item.spec.id
            (item.isInstalled && id !in disabledIds) || (id in pinnedIds)
        }
    }
    val inactiveAgents = remember(detected, activeHomeAgents) {
        val activeIds = activeHomeAgents.map { it.spec.id }.toSet()
        detected.filter { it.spec.id !in activeIds }
    }

    val dotKind = when (status.phase) {
        DaemonPhase.RUNNING -> DotKind.LIVE
        DaemonPhase.STARTING -> DotKind.WARN
        DaemonPhase.ERROR -> DotKind.ERROR
        DaemonPhase.STOPPED -> DotKind.IDLE
    }
    val shortAddr = status.gatewayUrl.removePrefix("http://").removePrefix("https://")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        ScreenHeader(
            title = "Agent",
            actions = {
                Surface(
                    shape = CircleShape,
                    color = c.card,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            copyToClipboard(context, "Gateway URL", "${status.gatewayUrl.trimEnd('/')}/v1", "已复制网关地址")
                        },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusDot(kind = dotKind, size = 7.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (status.phase == DaemonPhase.STARTING) "启动中" else shortAddr.take(16),
                            color = c.fg2,
                            fontSize = 11.5.sp,
                            fontFamily = MagpieMono,
                            maxLines = 1,
                        )
                    }
                }
                IconButton(onClick = onOpenQr, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = "网关二维码", tint = c.fg2, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { showManageSheet = true }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "管理 Agent", tint = c.fg, modifier = Modifier.size(22.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!status.error.isNullOrBlank()) {
                item {
                    MagpieCard(backgroundColor = c.redSoft, cornerRadius = 16.dp) {
                        Text(
                            text = status.error,
                            color = c.red,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            }

            if (activeHomeAgents.isNotEmpty()) {
                item {
                    MagpieCard(cornerRadius = 22.dp) {
                        activeHomeAgents.forEachIndexed { idx, item ->
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp)
                            MinimalActiveAgentRow(
                                item = item,
                                isLive = item.spec.id in recentAgents,
                                selectedModel = selectedModels[item.spec.id].orEmpty(),
                                onPickModel = { modelPickerTarget = item.spec },
                                onDetail = { activeWireAgent = item },
                                onToggleOff = { app.prefs.setAgentHomeActive(item.spec.id, false) },
                            )
                        }
                        if (inactiveAgents.isNotEmpty()) {
                            MagpieCardDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showOtherExpanded = !showOtherExpanded }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    Text(
                                        text = if (showOtherExpanded) "收起其余 ${inactiveAgents.size} 个" else "显示其余 ${inactiveAgents.size} 个",
                                        color = c.muted,
                                        fontSize = 13.sp,
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Icon(
                                        imageVector = if (showOtherExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        tint = c.muted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { showManageSheet = true }
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.Tune, contentDescription = null, tint = c.muted, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("管理", color = c.muted, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    MagpieCard(cornerRadius = 22.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 22.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "主页仅展示已启用的 Agent",
                                color = c.fg,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (servedModels > 0) "本机网关已就绪（$servedModels 个模型），启用你正在用的手机端 Agent 即可一键接入。" else "本机网关已就绪，点击下方启用你正在用的手机端 Agent。",
                                color = c.muted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = { showManageSheet = true },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("启用手机端 Agent", fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            if (inactiveAgents.isNotEmpty() && activeHomeAgents.isEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showOtherExpanded = !showOtherExpanded }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "其他手机端 Agent (${inactiveAgents.size})",
                            color = c.muted,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = if (showOtherExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = c.muted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (inactiveAgents.isNotEmpty() && showOtherExpanded) {
                item {
                    MagpieCard(cornerRadius = 20.dp) {
                        inactiveAgents.forEachIndexed { idx, item ->
                            if (idx > 0) MagpieCardDivider(indentStart = 60.dp)
                            CompactInactiveAgentRow(
                                item = item,
                                onEnable = { app.prefs.setAgentHomeActive(item.spec.id, true) },
                                onPreview = { activeWireAgent = item },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showManageSheet) {
        ManageAgentsSheet(
            detected = detected,
            activeIds = activeHomeAgents.map { it.spec.id }.toSet(),
            onToggle = { id, on -> app.prefs.setAgentHomeActive(id, on) },
            onRefresh = { refreshTick++ },
            onDismiss = { showManageSheet = false },
        )
    }

    activeWireAgent?.let { target ->
        AgentWireSheet(
            app = app,
            status = status,
            detected = target,
            boundModel = selectedModels[target.spec.id].orEmpty(),
            onBindModel = { picked ->
                app.prefs.setAgentSelectedModel(target.spec.id, picked)
                selectedModels = selectedModels.toMutableMap().apply { put(target.spec.id, picked) }
                if (gatewayReady) {
                    scope.launch {
                        runCatching {
                            val (keyId, _) = app.api.ensureCallerKeyForAgent(target.spec.id, target.spec.name)
                            if (keyId.isNotBlank()) app.api.setCallerKeyAlias(keyId, "default", picked)
                        }
                    }
                }
            },
            onDismiss = { activeWireAgent = null },
        )
    }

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
                            Toast.makeText(context, "已绑定 $picked（alias: default）", Toast.LENGTH_SHORT).show()
                        }.onFailure {
                            Toast.makeText(context, "已本地记录，网关绑定失败: ${it.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    Toast.makeText(context, "已选择 $picked（网关就绪后同步）", Toast.LENGTH_SHORT).show()
                }
            },
            onDismiss = { modelPickerTarget = null },
        )
    }
}

@Composable
private fun MinimalActiveAgentRow(
    item: DetectedMobileAgent,
    isLive: Boolean,
    selectedModel: String,
    onPickModel: () -> Unit,
    onDetail: () -> Unit,
    onToggleOff: () -> Unit,
) {
    val c = MagpieTheme.colors
    val spec = item.spec
    val accent = Color(spec.accentHex)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onDetail)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MobileAgentIcon(
                iconRes = spec.iconRes,
                installedPackage = item.installedPackage,
                accent = accent,
                size = 40.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.name,
                    color = c.fg,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(
                        kind = when {
                            isLive -> DotKind.LIVE
                            item.isInstalled -> DotKind.OK
                            else -> DotKind.IDLE
                        },
                        size = 6.dp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = when {
                            isLive -> "已接入本机网关"
                            item.isInstalled -> "已安装 · 点击一键接入模型"
                            else -> "点击配置协议与模型接入"
                        },
                        color = c.muted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            TextButton(
                onClick = onDetail,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text("接入", color = c.accent, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
            }

            Switch(
                checked = true,
                onCheckedChange = { checked -> if (!checked) onToggleOff() },
                colors = magpieSwitchColors(),
            )
        }

        Spacer(Modifier.height(11.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(c.card2)
                .clickable(onClick = onPickModel)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = if (selectedModel.isBlank()) c.muted else c.accent,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = selectedModel.ifBlank { "选择默认模型…" },
                color = if (selectedModel.isBlank()) c.muted else c.fg,
                fontSize = 13.sp,
                fontFamily = if (selectedModel.isNotBlank()) MagpieMono else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun CompactInactiveAgentRow(
    item: DetectedMobileAgent,
    onEnable: () -> Unit,
    onPreview: () -> Unit,
) {
    val c = MagpieTheme.colors
    val spec = item.spec
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPreview)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MobileAgentIcon(
            iconRes = spec.iconRes,
            installedPackage = item.installedPackage,
            accent = Color(spec.accentHex),
            size = 36.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(spec.name, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Text(
                text = if (item.isInstalled) "已安装在本机 · ${spec.protocols.take(3).joinToString(" / ")}" else "${spec.category.labelZh} · ${spec.protocols.take(3).joinToString(" / ")}",
                color = c.muted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(onClick = onEnable) {
            Text("启用", color = c.accent, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageAgentsSheet(
    detected: List<DetectedMobileAgent>,
    activeIds: Set<String>,
    onToggle: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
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
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("管理主页 Agent", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text("仅开启你实际使用的移动端 Agent，保持主页简洁", color = c.muted, fontSize = 12.5.sp)
                }
                IconButton(onClick = onRefresh, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "重新检测", tint = c.fg2, modifier = Modifier.size(19.dp))
                }
            }
            Spacer(Modifier.height(14.dp))
            MagpieCard(backgroundColor = c.card2, cornerRadius = 18.dp) {
                detected.forEachIndexed { idx, item ->
                    if (idx > 0) MagpieCardDivider(indentStart = 60.dp)
                    val checked = item.spec.id in activeIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggle(item.spec.id, !checked) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MobileAgentIcon(
                            iconRes = item.spec.iconRes,
                            installedPackage = item.installedPackage,
                            accent = Color(item.spec.accentHex),
                            size = 36.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.spec.name, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = if (item.isInstalled) "已安装 · ${item.spec.category.labelZh}" else item.spec.category.labelZh,
                                color = if (item.isInstalled) c.green else c.muted,
                                fontSize = 12.sp,
                            )
                        }
                        Switch(
                            checked = checked,
                            onCheckedChange = { onToggle(item.spec.id, it) },
                            colors = magpieSwitchColors(),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AgentWireSheet(
    app: MagpieApplication,
    status: DaemonStatus,
    detected: DetectedMobileAgent,
    boundModel: String,
    onBindModel: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val spec = detected.spec

    val supportedProtos = remember(spec.id) { MobileAgentConfigBuilder.supportedProtocols(spec.id) }
    var protocol by remember(spec.id) { mutableStateOf(supportedProtos.first()) }
    var callerKey by remember(spec.id) { mutableStateOf(app.prefs.agentCallerKeySecret(spec.id)) }
    var keyLoading by remember { mutableStateOf(false) }
    var termuxSub by remember { mutableStateOf(TermuxSubAgent.CLAUDE) }
    var generatedSnippets by remember { mutableStateOf<List<AgentConfigSnippet>?>(null) }
    var generating by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }

    var probeResult by remember(spec.id) { mutableStateOf<GatewayProbeResult?>(null) }
    var probing by remember { mutableStateOf(false) }

    suspend fun runProbe(keyToUse: String) {
        if (status.phase != DaemonPhase.RUNNING) return
        probing = true
        probeResult = app.api.probeGatewayModels(status.gatewayUrl, keyToUse)
        probing = false
    }

    LaunchedEffect(spec.id, status.phase) {
        var k = callerKey
        if (k.isBlank() && status.phase == DaemonPhase.RUNNING) {
            keyLoading = true
            runCatching {
                app.api.ensureCallerKeyForAgent(spec.id, spec.name)
            }.onSuccess { (_, secret) ->
                if (secret.isNotBlank()) {
                    callerKey = secret
                    k = secret
                }
            }
            keyLoading = false
        }
        if (status.phase == DaemonPhase.RUNNING) {
            runProbe(k.ifBlank { "magpie" })
        }
    }

    val effectiveKey = callerKey.ifBlank { "magpie" }
    val effectiveModel = boundModel.ifBlank { probeResult?.models?.firstOrNull().orEmpty() }
    val quickFields = remember(spec.id, status.gatewayUrl, effectiveKey, effectiveModel, protocol) {
        MobileAgentConfigBuilder.buildQuickFields(
            agentId = spec.id,
            gatewayUrl = status.gatewayUrl,
            apiKey = effectiveKey,
            model = effectiveModel,
            protocol = protocol,
        )
    }
    val deepLinks = remember(spec.id, status.gatewayUrl, effectiveKey, effectiveModel, protocol) {
        MobileAgentConfigBuilder.deepLinksFor(
            agentId = spec.id,
            gatewayUrl = status.gatewayUrl,
            apiKey = effectiveKey,
            model = effectiveModel,
            protocol = protocol,
        )
    }
    val baseSnippets = remember(spec.id, status.gatewayUrl, effectiveKey, effectiveModel, termuxSub, protocol) {
        MobileAgentConfigBuilder.buildSnippets(
            agentId = spec.id,
            gatewayUrl = status.gatewayUrl,
            apiKey = effectiveKey,
            model = effectiveModel,
            termuxSub = termuxSub,
            protocol = protocol,
        )
    }
    val allSnippets = generatedSnippets ?: baseSnippets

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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MobileAgentIcon(
                    iconRes = spec.iconRes,
                    installedPackage = detected.installedPackage,
                    accent = Color(spec.accentHex),
                    size = 44.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(spec.name, color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(spec.subtitleZh, color = c.muted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (spec.supportsQr) {
                    IconButton(onClick = { showQr = true }) {
                        Icon(Icons.Outlined.QrCode2, contentDescription = "导入二维码", tint = c.fg2)
                    }
                }
            }

            // Live /v1/models connectivity probe card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = when {
                    probeResult?.ok == true -> c.greenSoft
                    probeResult?.ok == false -> c.redSoft
                    else -> c.card2
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when {
                            probing -> CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                            probeResult?.ok == true -> Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.green, modifier = Modifier.size(17.dp))
                            probeResult?.ok == false -> Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(17.dp))
                            else -> Icon(Icons.Outlined.NetworkCheck, contentDescription = null, tint = c.muted, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val pr = probeResult
                            Text(
                                text = when {
                                    probing -> "正在自检 /v1/models 连通性…"
                                    pr == null -> "等待本机网关就绪"
                                    pr.ok && pr.models.isNotEmpty() -> "网关连通正常 · ${pr.models.size} 个可用模型 · ${pr.latencyMs}ms"
                                    pr.ok -> "网关连通正常（${pr.latencyMs}ms），但暂无已启用模型"
                                    else -> "连通失败：${pr.error}"
                                },
                                color = when {
                                    pr?.ok == true -> c.green
                                    pr?.ok == false -> c.red
                                    else -> c.fg2
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            if (pr?.ok == true && pr.models.isEmpty()) {
                                Text(
                                    text = "请先在「供应商」添加账号或 API Key，模型会自动出现在 /v1/models",
                                    color = c.muted,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                        IconButton(
                            onClick = { scope.launch { runProbe(effectiveKey) } },
                            enabled = !probing && status.phase == DaemonPhase.RUNNING,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "重新自检", tint = c.fg2, modifier = Modifier.size(16.dp))
                        }
                    }

                    // Tappable real exposed model IDs directly from GET /v1/models
                    val liveModels = probeResult?.models.orEmpty()
                    if (liveModels.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            liveModels.take(8).forEach { modelId ->
                                val isBound = modelId == boundModel
                                PillBadge(
                                    text = if (isBound) "✓ $modelId" else modelId,
                                    bg = if (isBound) c.accent else c.card,
                                    fg = if (isBound) c.accentFg else c.fg,
                                    mono = true,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable {
                                            onBindModel(modelId)
                                            copyToClipboard(context, "Model ID", modelId, "已绑定并复制模型 ID：$modelId")
                                        },
                                )
                            }
                        }
                    }
                }
            }

            // Primary one-tap actions: RikkaHub Gallery QR Import / Deep Links / Launch App
            if (spec.id == "rikkahub") {
                val rikkaPayload = remember(status.gatewayUrl, effectiveKey, protocol) {
                    MobileAgentConfigBuilder.buildRikkaHubSharePayload(status.gatewayUrl, effectiveKey, protocol)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val ok = saveQrCodeToGallery(context, rikkaPayload, "magpie_rikkahub_${protocol.id}")
                            Toast.makeText(
                                context,
                                if (ok) "导入码已存至相册：打开 RikkaHub → 服务商 → 导入 → 从相册选择" else "保存失败，请点击右侧二维码截屏或复制",
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("存导入码到相册（单机导入）", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                    }
                    OutlinedButton(
                        onClick = { showQr = true },
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
            }

            deepLinks.forEach { dl ->
                Button(
                    onClick = {
                        if (!MobileAgentCatalog.openDeepLink(context, dl.uri)) {
                            Toast.makeText(context, "未检测到可响应 ${spec.name} 链接的应用，请先安装或手动复制下方参数", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Launch, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(dl.label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }

            if (detected.isInstalled && !detected.installedPackage.isNullOrBlank()) {
                OutlinedButton(
                    onClick = {
                        if (!MobileAgentCatalog.launchApp(context, detected.installedPackage)) {
                            Toast.makeText(context, "无法启动 ${spec.name}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("启动 ${spec.name}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }

            // Protocol switcher (when agent supports multiple LLM wire protocols)
            if (supportedProtos.size > 1 && spec.id != "termux") {
                SegmentedControl(
                    options = supportedProtos.map { it to it.label },
                    selected = protocol,
                    onSelect = { protocol = it },
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // Exact per-field 1-tap copy table (so users can paste field by field into the target app)
            if (spec.id != "termux") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card2,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        quickFields.forEachIndexed { idx, field ->
                            if (idx > 0) MagpieCardDivider(indentStart = 14.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        copyToClipboard(context, field.label, field.value, "已复制 ${field.label}")
                                    }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(field.label, color = c.muted, fontSize = 11.sp)
                                    Text(
                                        text = if (field.label.contains("Key") && keyLoading) "正在自动签发…" else field.value,
                                        color = c.fg,
                                        fontSize = 12.5.sp,
                                        fontFamily = MagpieMono,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (field.hint.isNotBlank()) {
                                        Text(field.hint, color = c.muted, fontSize = 10.5.sp, lineHeight = 14.sp)
                                    }
                                }
                                IconButton(
                                    onClick = { copyToClipboard(context, field.label, field.value, "已复制 ${field.label}") },
                                    modifier = Modifier.size(30.dp),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                    }
                }
            } else {
                // Dedicated caller key row for Termux
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card2,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Key, contentDescription = null, tint = c.accent, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("专属网关密钥 (mobile-${spec.id})", color = c.muted, fontSize = 11.5.sp)
                            Text(
                                text = when {
                                    keyLoading -> "正在自动签发…"
                                    callerKey.isNotBlank() -> callerKey
                                    else -> "magpie（网关就绪后自动签发）"
                                },
                                color = c.fg,
                                fontSize = 12.5.sp,
                                fontFamily = MagpieMono,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { copyToClipboard(context, "API Key", effectiveKey, "已复制密钥") },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(15.dp))
                        }
                    }
                }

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
                                        model = effectiveModel,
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
                                        Toast.makeText(context, "已生成 ${resp.files.size} 个配置文件", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "网关未返回文件，已保留预设脚本", Toast.LENGTH_SHORT).show()
                                    }
                                }.onFailure {
                                    Toast.makeText(context, "暂不支持自动生成：${it.message}", Toast.LENGTH_SHORT).show()
                                }
                                generating = false
                            }
                        },
                        enabled = !generating && status.phase == DaemonPhase.RUNNING,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        if (generating) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                        } else {
                            Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(5.dp))
                        Text("网关生成", fontSize = 12.5.sp)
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
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                    ) {
                        Icon(Icons.Outlined.Terminal, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Termux 执行", fontSize = 12.5.sp)
                    }
                }
            }

            // Full config snippets & scripts
            allSnippets.forEach { snippet ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card2,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = snippet.title,
                                color = c.fg,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            IconButton(
                                onClick = { copyToClipboard(context, snippet.title, snippet.content) },
                                modifier = Modifier.size(30.dp),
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
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = "分享", tint = c.fg2, modifier = Modifier.size(15.dp))
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.bg)
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp),
                        ) {
                            Text(
                                text = snippet.content,
                                color = c.fg,
                                fontSize = 11.5.sp,
                                fontFamily = MagpieMono,
                                lineHeight = 17.sp,
                            )
                        }
                        if (snippet.note.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(snippet.note, color = c.muted, fontSize = 11.5.sp, lineHeight = 16.sp)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (spec.githubUrl().isNotBlank()) {
                    TextButton(onClick = { MobileAgentCatalog.openExternalUrl(context, spec.githubUrl()) }) {
                        Text("GitHub 主页", color = c.accent, fontSize = 12.5.sp)
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                TextButton(onClick = onDismiss) {
                    Text("完成", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }

    if (showQr) {
        val qrPayload = remember(spec.id, status.gatewayUrl, effectiveKey, effectiveModel, protocol) {
            MobileAgentConfigBuilder.buildQrPayload(spec.id, status.gatewayUrl, effectiveKey, effectiveModel, protocol)
        }
        QrCodeDialog(
            title = "${spec.name} · ${protocol.label} 导入码",
            payload = qrPayload,
            subtitle = if (spec.id == "rikkahub") "ai-provider:v1 · 可存相册在 RikkaHub 直接导入" else "${status.gatewayUrl.trimEnd('/')}/v1",
            filePrefix = "magpie_${spec.id}_${protocol.id}",
            onDismiss = { showQr = false },
        )
    }
}
