package com.magpie.mobile.ui.agents

import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.outlined.Launch
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.DisposableEffect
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.agents.AgentConfigSnippet
import com.magpie.mobile.agents.AgentProtocol
import com.magpie.mobile.agents.DshBridgePackager
import com.magpie.mobile.agents.DshExportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.magpie.mobile.agents.AutoConnectOutcome
import com.magpie.mobile.agents.DetectedMobileAgent
import com.magpie.mobile.agents.MobileAgentAutoConnector
import com.magpie.mobile.agents.MobileAgentCatalog
import com.magpie.mobile.agents.MobileAgentConfigBuilder
import com.magpie.mobile.agents.MobileAgentSpec
import com.magpie.mobile.agents.TermuxSubAgent
import com.magpie.mobile.core.CatalogReconcileMath
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.KeepAliveHelper
import com.magpie.mobile.core.safeSuspendCatching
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
    var connectingAgentId by remember { mutableStateOf<String?>(null) }
    var pendingSafAgent by remember { mutableStateOf<DetectedMobileAgent?>(null) }
    var autoConnectAlert by remember { mutableStateOf<Pair<DetectedMobileAgent, AutoConnectOutcome>?>(null) }
    var syncVersion by remember { mutableIntStateOf(0) }

    var selectedModels by remember {
        mutableStateOf(
            MobileAgentCatalog.all.associate { it.id to app.prefs.agentSelectedModel(it.id) }
        )
    }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val catalogVersion by app.catalogSync.catalogVersion.collectAsState()
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L) {
            if (cache.detectedAgents.isNotEmpty()) detected = cache.detectedAgents
            modelOptions = cache.modelOptions
            servedModels = cache.servedModels
            recentAgents = cache.recentAgents
            selectedModels = MobileAgentCatalog.all.associate { it.id to app.prefs.agentSelectedModel(it.id) }
        }
    }

    LaunchedEffect(catalogVersion) {
        if (catalogVersion > 0L) {
            modelOptions = cache.modelOptions
            servedModels = cache.servedModels
            selectedModels = MobileAgentCatalog.all.associate { it.id to app.prefs.agentSelectedModel(it.id) }
            syncVersion++
        }
    }

    fun enableAndAutoConnect(item: DetectedMobileAgent) {
        app.prefs.setAgentHomeActive(item.spec.id, true)
        if (!gatewayReady) {
            autoConnectAlert = item to AutoConnectOutcome(
                ok = false,
                needsManual = true,
                headline = "本机网关尚未就绪",
                detail = "已将「${item.spec.name}」加入主页，待网关启动完成后可一键同步或手动接入。",
            )
            return
        }
        scope.launch {
            connectingAgentId = item.spec.id
            val exposed = modelOptions.map { it.id }.filterNot { it.startsWith("group/") }
            val res = MobileAgentAutoConnector.autoConnectOnEnable(
                context = context,
                app = app,
                agent = item,
                gatewayUrl = status.gatewayUrl,
                selectedModel = selectedModels[item.spec.id].orEmpty(),
                exposedModels = exposed,
            )
            connectingAgentId = null
            if (res.ok) {
                syncVersion++
                Toast.makeText(context, "${item.spec.name}：${res.headline}", Toast.LENGTH_SHORT).show()
            } else {
                autoConnectAlert = item to res
            }
        }
    }

    fun launchOneTapFromHome(item: DetectedMobileAgent, safLauncher: (Intent) -> Unit) {
        if (!gatewayReady) {
            Toast.makeText(context, "本机网关尚未就绪，请稍候", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            connectingAgentId = item.spec.id
            val exposed = modelOptions.map { it.id }.filterNot { it.startsWith("group/") }
            val res = MobileAgentAutoConnector.oneTapConnect(
                context = context,
                app = app,
                agent = item,
                gatewayUrl = status.gatewayUrl,
                selectedModel = selectedModels[item.spec.id].orEmpty(),
                exposedModels = exposed,
            )
            connectingAgentId = null
            if (res.needsSafGrant) {
                pendingSafAgent = item
                Toast.makeText(context, res.safHint.ifBlank { res.detail }, Toast.LENGTH_LONG).show()
                runCatching { safLauncher(MobileAgentAutoConnector.buildSafPickerIntent(item.spec.id)) }
                    .onFailure { activeWireAgent = item }
            } else {
                syncVersion++
                Toast.makeText(context, "${res.headline}：${res.detail}", Toast.LENGTH_LONG).show()
                if (!res.ok) activeWireAgent = item
            }
        }
    }

    val homeSafLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val agent = pendingSafAgent
        pendingSafAgent = null
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null && agent != null) {
            MobileAgentAutoConnector.persistSafGrant(context, app, agent.spec.id, uri)
            scope.launch {
                connectingAgentId = agent.spec.id
                val exposed = modelOptions.map { it.id }.filterNot { it.startsWith("group/") }
                val res = MobileAgentAutoConnector.oneTapConnect(
                    context = context,
                    app = app,
                    agent = agent,
                    gatewayUrl = status.gatewayUrl,
                    selectedModel = selectedModels[agent.spec.id].orEmpty(),
                    exposedModels = exposed,
                )
                connectingAgentId = null
                syncVersion++
                Toast.makeText(context, "${res.headline}：${res.detail}", Toast.LENGTH_LONG).show()
            }
        } else if (agent != null) {
            activeWireAgent = agent
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    var keepAlive by remember { mutableStateOf(KeepAliveHelper.check(context)) }
    var keepAliveDismissed by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                keepAlive = KeepAliveHelper.check(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(gatewayReady, refreshTick) {
        if (refreshTick == 0 && cache.agentsLoaded && app.preloader.isFresh()) {
            if (cache.detectedAgents.isNotEmpty()) detected = cache.detectedAgents
            modelOptions = cache.modelOptions
            servedModels = cache.servedModels
            recentAgents = cache.recentAgents
            return@LaunchedEffect
        }
        val freshDetected = MobileAgentCatalog.detect(context)
        detected = freshDetected
        cache.detectedAgents = freshDetected
        if (!gatewayReady) return@LaunchedEffect
        safeSuspendCatching {
            coroutineScope {
                val groupsDef = async { safeSuspendCatching { app.api.getGroups() }.getOrNull() }
                val provDef = async { safeSuspendCatching { app.api.getProviders() }.getOrNull() }
                val traceDef = async { safeSuspendCatching { app.api.getTrace(0) }.getOrNull() }
                val groupsResp = groupsDef.await()
                val provResp = provDef.await()
                val trace = traceDef.await()

                val snap = CatalogReconcileMath.buildCatalog(
                    providers = provResp?.providers.orEmpty(),
                    groups = groupsResp?.groups.orEmpty(),
                    gatewayModelCount = provResp?.gateway?.models,
                )
                if (provResp != null) {
                    app.catalogSync.applyProvidersSnapshot(provResp, groupsResp?.groups)
                }
                val recent = trace?.routes?.mapNotNull { r ->
                    val hint = (r.callerKeyName + " " + r.agent + " " + r.clientName).lowercase()
                    MobileAgentCatalog.all.firstOrNull { spec -> hint.contains(spec.id) }?.id
                }?.toSet().orEmpty()

                servedModels = snap.servedCount
                modelOptions = snap.options
                selectedModels = MobileAgentCatalog.all.associate { it.id to app.prefs.agentSelectedModel(it.id) }
                recentAgents = recent
                cache.servedModels = snap.servedCount
                cache.modelOptions = snap.options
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
            .background(c.canvas),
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

            if (!status.isRemote && !keepAlive.fullyProtected && !keepAliveDismissed) {
                item(key = "keepalive-banner") {
                    MagpieCard(
                        modifier = Modifier.animateItem(),
                        backgroundColor = c.amberSoft,
                        cornerRadius = 18.dp,
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.amber.copy(alpha = if (c.isDark) 0.20f else 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        Icons.Outlined.BatteryAlert,
                                        contentDescription = null,
                                        tint = c.amber,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    text = "后台保活未完全放行",
                                    color = c.fg,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "稍后",
                                    color = c.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable { keepAliveDismissed = true }
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                            Text(
                                text = "切换到 dsh-go 等客户端时，若系统冻结 Magpie 后台会导致 127.0.0.1:3425 连接超时。请关闭电池优化、允许常驻通知并放行后台运行权限。",
                                color = c.fg2,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (!keepAlive.batteryOptimizedOut) {
                                    Button(
                                        onClick = { KeepAliveHelper.openBatteryExemption(context) },
                                        shape = CircleShape,
                                        colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                        modifier = Modifier.height(34.dp),
                                    ) {
                                        Text("关闭电池优化", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                if (!keepAlive.notificationsEnabled) {
                                    Surface(
                                        shape = CircleShape,
                                        color = c.sheet,
                                        modifier = Modifier
                                            .height(34.dp)
                                            .clip(CircleShape)
                                            .clickable { KeepAliveHelper.openNotificationSettings(context) },
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(horizontal = 14.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text("允许常驻通知", color = c.fg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = c.sheet,
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(CircleShape)
                                        .clickable { KeepAliveHelper.openOemAutoStartSettings(context) },
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text("后台权限", color = c.fg, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (activeHomeAgents.isNotEmpty()) {
                item {
                    MagpieCard(cornerRadius = 22.dp) {
                        activeHomeAgents.forEachIndexed { idx, item ->
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp)
                            val synced = remember(item.spec.id, syncVersion) {
                                app.prefs.agentLastSyncedAt(item.spec.id) > 0L
                            }
                            val safBound = remember(item.spec.id, syncVersion) {
                                MobileAgentAutoConnector.hasPersistedSafGrant(
                                    context,
                                    app.prefs.agentSafTreeUri(item.spec.id),
                                )
                            }
                            MinimalActiveAgentRow(
                                item = item,
                                isLive = item.spec.id in recentAgents,
                                isSynced = synced,
                                isSafBound = safBound,
                                connecting = connectingAgentId == item.spec.id,
                                selectedModel = selectedModels[item.spec.id].orEmpty(),
                                onOneTapConnect = { launchOneTapFromHome(item) { homeSafLauncher.launch(it) } },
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
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(c.accentSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.SmartToy,
                                    contentDescription = null,
                                    tint = c.accent,
                                    modifier = Modifier.size(25.dp),
                                )
                            }
                            Spacer(Modifier.height(14.dp))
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
                                lineHeight = 19.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = { showManageSheet = true },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("启用手机端 Agent", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            if (inactiveAgents.isNotEmpty() && activeHomeAgents.isEmpty()) {
                item {
                    MagpieCard(
                        cornerRadius = 16.dp,
                        onClick = { showOtherExpanded = !showOtherExpanded },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "其他手机端 Agent (${inactiveAgents.size})",
                                color = c.fg2,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = if (showOtherExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = null,
                                tint = c.muted,
                                modifier = Modifier.size(19.dp),
                            )
                        }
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
                                onEnable = { enableAndAutoConnect(item) },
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
            onToggle = { id, on ->
                if (on) {
                    val target = detected.firstOrNull { it.spec.id == id }
                    if (target != null) enableAndAutoConnect(target)
                    else app.prefs.setAgentHomeActive(id, true)
                } else {
                    app.prefs.setAgentHomeActive(id, false)
                }
            },
            onRefresh = { refreshTick++ },
            onDismiss = { showManageSheet = false },
        )
    }

    autoConnectAlert?.let { (agent, outcome) ->
        AlertDialog(
            onDismissRequest = { autoConnectAlert = null },
            containerColor = c.sheet,
            title = {
                Text(
                    text = outcome.headline.ifBlank { "「${agent.spec.name}」自动接入失败" },
                    color = c.fg,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            },
            text = {
                Text(
                    text = outcome.detail,
                    color = c.muted,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (outcome.needsSafGrant) {
                        TextButton(
                            onClick = {
                                autoConnectAlert = null
                                pendingSafAgent = agent
                                runCatching {
                                    homeSafLauncher.launch(MobileAgentAutoConnector.buildSafPickerIntent(agent.spec.id))
                                }.onFailure { activeWireAgent = agent }
                            },
                        ) {
                            Text("授权通道", color = c.fg, fontWeight = FontWeight.Medium)
                        }
                    }
                    TextButton(
                        onClick = {
                            autoConnectAlert = null
                            activeWireAgent = agent
                        },
                    ) {
                        Text("手动接入", color = c.accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { autoConnectAlert = null }) {
                    Text("稍后", color = c.muted)
                }
            },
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
                        safeSuspendCatching {
                            app.catalogSync.runMutation {
                                val (keyId, _) = app.api.ensureCallerKeyForAgent(target.spec.id, target.spec.name)
                                if (keyId.isNotBlank()) app.api.setCallerKeyAlias(keyId, "default", picked)
                            }
                        }
                    }
                }
            },
            onDismiss = {
                syncVersion++
                activeWireAgent = null
            },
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
                        safeSuspendCatching {
                            app.catalogSync.runMutation {
                                val (keyId, _) = app.api.ensureCallerKeyForAgent(spec.id, spec.name)
                                if (keyId.isNotBlank()) {
                                    app.api.setCallerKeyAlias(keyId, "default", picked)
                                }
                            }
                            if (spec.id == "botdrop" || spec.id == "termux") {
                                val exposed = modelOptions.map { it.id }.filterNot { it.startsWith("group/") }
                                MobileAgentAutoConnector.silentResyncSafAgent(
                                    context = context,
                                    app = app,
                                    agentId = spec.id,
                                    gatewayUrl = status.gatewayUrl,
                                    selectedModel = picked,
                                    exposedModels = exposed,
                                )
                            }
                        }.onSuccess {
                            Toast.makeText(context, "已设为 ${spec.name} 默认模型：$picked", Toast.LENGTH_SHORT).show()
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
    isSynced: Boolean,
    isSafBound: Boolean,
    connecting: Boolean,
    selectedModel: String,
    onOneTapConnect: () -> Unit,
    onPickModel: () -> Unit,
    onDetail: () -> Unit,
    onToggleOff: () -> Unit,
) {
    val c = MagpieTheme.colors
    val spec = item.spec
    val accent = Color(spec.accentHex)
    val autoMode = remember(spec.id) { MobileAgentAutoConnector.modeFor(spec.id) }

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
                size = 38.dp,
            )
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = spec.name,
                    color = c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(
                        kind = when {
                            isLive -> DotKind.LIVE
                            isSynced || isSafBound || item.isInstalled -> DotKind.OK
                            else -> DotKind.IDLE
                        },
                        size = 6.dp,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = when {
                            isLive -> "已连通本机网关"
                            isSafBound -> "已授权直写 · ${autoMode.badge}"
                            isSynced && spec.id == "dsh-go" -> "已导出插件 · 插件接入"
                            isSynced -> "已接入 · ${autoMode.badge}"
                            item.isInstalled -> "已安装 · ${autoMode.badge}"
                            else -> autoMode.badge
                        },
                        color = if (isLive || isSynced || isSafBound) c.green else c.muted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val isWired = isLive || isSynced || isSafBound
            Surface(
                shape = CircleShape,
                color = if (isWired) c.pill else c.accentSoft,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !connecting) {
                        if (isWired) onDetail() else onOneTapConnect()
                    },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (connecting) {
                        CircularProgressIndicator(strokeWidth = 1.8.dp, color = c.accent, modifier = Modifier.size(12.dp))
                    } else {
                        Icon(
                            imageVector = when {
                                isWired -> Icons.Outlined.Tune
                                spec.id == "dsh-go" -> Icons.Outlined.Download
                                else -> Icons.Outlined.Bolt
                            },
                            contentDescription = null,
                            tint = if (isWired) c.fg2 else c.accent,
                            modifier = Modifier.size(13.5.dp),
                        )
                    }
                    Text(
                        text = when {
                            isWired -> "配置"
                            spec.id == "dsh-go" -> "导出插件"
                            else -> "一键接入"
                        },
                        color = if (isWired) c.fg2 else c.accent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.width(6.dp))

            Switch(
                checked = true,
                onCheckedChange = { checked -> if (!checked) onToggleOff() },
                colors = magpieSwitchColors(),
            )
        }

        Spacer(Modifier.height(10.dp))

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
                modifier = Modifier.size(14.5.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = selectedModel.ifBlank { "选择默认模型…" },
                color = if (selectedModel.isBlank()) c.muted else c.fg,
                fontSize = 12.5.sp,
                fontFamily = if (selectedModel.isNotBlank()) MagpieMono else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(17.dp),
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
    var kelivoAllProtocols by remember(spec.id) { mutableStateOf(true) }
    var generatedSnippets by remember { mutableStateOf<List<AgentConfigSnippet>?>(null) }
    var generating by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var showManualAdvanced by remember(spec.id) { mutableStateOf(false) }

    var autoConnecting by remember { mutableStateOf(false) }
    var lastOutcome by remember(spec.id) { mutableStateOf<AutoConnectOutcome?>(null) }
    var safBound by remember(spec.id) {
        mutableStateOf(
            MobileAgentAutoConnector.hasPersistedSafGrant(context, app.prefs.agentSafTreeUri(spec.id)),
        )
    }

    var probeResult by remember(spec.id) { mutableStateOf<GatewayProbeResult?>(null) }
    var probing by remember { mutableStateOf(false) }

    suspend fun runProbe(keyToUse: String) {
        if (status.phase != DaemonPhase.RUNNING) return
        probing = true
        probeResult = app.api.probeGatewayModels(status.gatewayUrl, keyToUse)
        probing = false
    }

    val effectiveKey = callerKey.ifBlank { "magpie" }
    val effectiveModel = boundModel.ifBlank { probeResult?.models?.firstOrNull().orEmpty() }
    val autoMode = remember(spec.id) { MobileAgentAutoConnector.modeFor(spec.id) }
    val supportsSaf = remember(spec.id) { MobileAgentAutoConnector.supportsSafWrite(spec.id) }

    suspend fun executeAutoConnect() {
        autoConnecting = true
        val res = MobileAgentAutoConnector.oneTapConnect(
            context = context,
            app = app,
            agent = detected,
            gatewayUrl = status.gatewayUrl,
            protocol = protocol,
            termuxSub = termuxSub,
            selectedModel = effectiveModel,
            exposedModels = probeResult?.models.orEmpty(),
            kelivoAllProtocols = kelivoAllProtocols,
        )
        callerKey = app.prefs.agentCallerKeySecret(spec.id).ifBlank { callerKey }
        safBound = MobileAgentAutoConnector.hasPersistedSafGrant(context, app.prefs.agentSafTreeUri(spec.id))
        lastOutcome = res
        autoConnecting = false
    }

    val sheetSafLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data
        if (result.resultCode == Activity.RESULT_OK && uri != null) {
            MobileAgentAutoConnector.persistSafGrant(context, app, spec.id, uri)
            safBound = true
            scope.launch { executeAutoConnect() }
        }
    }

    var dshExporting by remember(spec.id) { mutableStateOf(false) }
    var dshExportResult by remember(spec.id) { mutableStateOf<DshExportResult?>(null) }
    var pendingDshBytes by remember(spec.id) { mutableStateOf<ByteArray?>(null) }

    val dshCreateDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val bytes = pendingDshBytes
        pendingDshBytes = null
        if (uri != null && bytes != null) {
            scope.launch {
                dshExporting = true
                val out = withContext(Dispatchers.IO) {
                    DshBridgePackager.writeToSafUri(context, uri, bytes)
                }
                if (out is DshExportResult.Saved) {
                    app.prefs.setAgentLastSyncedAt(spec.id)
                }
                dshExportResult = out
                dshExporting = false
            }
        }
    }

    fun exportDshBridgePlugin() {
        if (dshExporting) return
        scope.launch {
            dshExporting = true
            dshExportResult = null
            var key = callerKey
            if (key.isBlank() && status.phase == DaemonPhase.RUNNING) {
                runCatching { app.api.ensureCallerKeyForAgent(spec.id, spec.name) }
                    .onSuccess { (_, secret) ->
                        if (secret.isNotBlank()) {
                            callerKey = secret
                            key = secret
                        }
                    }
            }
            val res = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = DshBridgePackager.buildTgz(
                        context = context,
                        gatewayUrl = status.gatewayUrl,
                        apiKey = key.ifBlank { "magpie" },
                        defaultModel = effectiveModel,
                    )
                    bytes to DshBridgePackager.exportToDownloads(context, bytes)
                }
            }
            res.onSuccess { (bytes, out) ->
                if (out is DshExportResult.NeedsSaf) {
                    pendingDshBytes = bytes
                    dshCreateDocLauncher.launch(DshBridgePackager.FILE_NAME)
                } else {
                    if (out is DshExportResult.Saved) {
                        app.prefs.setAgentLastSyncedAt(spec.id)
                    }
                    dshExportResult = out
                }
            }.onFailure { err ->
                dshExportResult = DshExportResult.Failed(err.message ?: "打包插件失败")
            }
            dshExporting = false
        }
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
                MobileAgentIcon(
                    iconRes = spec.iconRes,
                    installedPackage = detected.installedPackage,
                    accent = Color(spec.accentHex),
                    size = 42.dp,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(spec.name, color = c.fg, fontSize = 17.5.sp, fontWeight = FontWeight.SemiBold)
                        PillBadge(
                            text = if (safBound) "已授权直写" else autoMode.badge,
                            bg = if (safBound) c.greenSoft else c.accentSoft,
                            fg = if (safBound) c.green else c.accent,
                        )
                    }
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
                                            copyToClipboard(context, "Model ID", modelId, "已绑定模型：$modelId")
                                        },
                                )
                            }
                        }
                    }
                }
            }

            // Termux sub-agent chips right before 1-tap connect so user picks which CLI to write
            if (spec.id == "termux") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(TermuxSubAgent.entries) { sub ->
                        FilterChip(
                            selected = termuxSub == sub,
                            onClick = {
                                termuxSub = sub
                                generatedSnippets = null
                                lastOutcome = null
                            },
                            label = { Text(sub.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.accentSoft,
                                selectedLabelColor = c.accent,
                            ),
                        )
                    }
                }
            } else if (supportedProtos.size > 1) {
                SegmentedControl(
                    options = supportedProtos.map { it to it.label },
                    selected = protocol,
                    onSelect = { protocol = it },
                    compact = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // ---- One-Tap Automated Connect Hero Card (desktop Magpie-style zero-typing wiring) ----
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = c.card2,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "一键全自动接入",
                            color = c.fg,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = autoMode.badge,
                            color = c.muted,
                            fontSize = 11.5.sp,
                        )
                    }

                    Text(
                        text = when (spec.id) {
                            "chatbox" -> "无需手填：通过 chatbox://provider/import 直接把网关地址、专属密钥与默认模型写入 Chatbox。"
                            "dsh-go" -> "默认通过零依赖 dsh-magpie-bridge 插件接入（完整导入思考强度、上下文与多模态参数，并自动跟随当前默认模型，兼容 Android 17+）。"
                            "botdrop" -> if (safBound) "已授权 BotDrop 目录：点击直接合并写入 ~/.openclaw/openclaw.json（models.mode=merge）。"
                                else "优先通过 app.botdrop.RUN_COMMAND 自动写入 ~/.openclaw/openclaw.json，也支持 SAF 目录直写。"
                            "termux" -> if (safBound) "已授权 Termux 目录：点击调用 Magpie 生成 ${termuxSub.label} 配置并直接落盘。"
                                else "调用 Magpie 原生配置生成，通过 com.termux.RUN_COMMAND 或 SAF 目录一键写入 ${termuxSub.label}。"
                            "rikkahub" -> "一键签发专属密钥、生成含默认模型的 ai-provider:v1 导入串入剪贴板、保存二维码至相册并自动打开 RikkaHub。"
                            "kelivo" -> "一键生成 Kelivo 原生 ai-provider:v1 多协议导入串（一次导入 OpenAI + Claude + Gemini 与默认模型）并打开 Kelivo。"
                            "cherrystudio" -> "一键签发专属密钥入剪贴板并拉起 Cherry Studio，粘贴后自动拉取全部模型。"
                            else -> "一键签发专属密钥并复制接入参数。"
                        },
                        color = c.muted,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )

                    if (spec.id == "kelivo") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "一次导入 OpenAI + Claude + Gemini 三协议",
                                color = c.fg2,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = kelivoAllProtocols,
                                onCheckedChange = { kelivoAllProtocols = it },
                                colors = magpieSwitchColors(),
                            )
                        }
                    }

                    if (spec.id == "dsh-go") {
                        Button(
                            onClick = { exportDshBridgePlugin() },
                            enabled = !dshExporting && status.phase == DaemonPhase.RUNNING,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                        ) {
                            if (dshExporting) {
                                CircularProgressIndicator(strokeWidth = 2.dp, color = c.onPrimaryBtn, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (dshExporting) "正在打包桥接插件…" else "导出 dsh-go 桥接插件包 (.tgz)",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else {
                        Button(
                            onClick = {
                                scope.launch {
                                    executeAutoConnect()
                                    if (lastOutcome?.needsSafGrant == true) {
                                        Toast.makeText(
                                            context,
                                            lastOutcome?.safHint.orEmpty().ifBlank { "请在下一步选择目标应用主目录" },
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        runCatching {
                                            sheetSafLauncher.launch(MobileAgentAutoConnector.buildSafPickerIntent(spec.id))
                                        }
                                    }
                                }
                            },
                            enabled = !autoConnecting && status.phase == DaemonPhase.RUNNING,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                        ) {
                            if (autoConnecting) {
                                CircularProgressIndicator(strokeWidth = 2.dp, color = c.onPrimaryBtn, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Outlined.Bolt, contentDescription = null, modifier = Modifier.size(17.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    autoConnecting -> "正在自动写入…"
                                    spec.id == "termux" -> "一键自动写入 ${termuxSub.label}"
                                    safBound -> "一键静默更新 ${spec.name} 配置"
                                    else -> autoMode.ctaLabel
                                },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    // Secondary actions row (SAF re-bind / Deep links / Launch app)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (supportsSaf) {
                            OutlinedButton(
                                onClick = {
                                    Toast.makeText(context, MobileAgentAutoConnector.safHintFor(spec.id), Toast.LENGTH_LONG).show()
                                    runCatching {
                                        sheetSafLauncher.launch(MobileAgentAutoConnector.buildSafPickerIntent(spec.id))
                                    }.onFailure {
                                        Toast.makeText(context, "无法打开系统文件选择器：${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(if (safBound) "更换授权目录" else "授权目录直写", fontSize = 12.sp, maxLines = 1)
                            }
                        }

                        val primaryDeepLink = deepLinks.firstOrNull()?.takeIf { spec.id != "chatbox" }
                        if (primaryDeepLink != null) {
                            OutlinedButton(
                                onClick = {
                                    if (!MobileAgentCatalog.openDeepLink(context, primaryDeepLink.uri)) {
                                        Toast.makeText(context, "未检测到 ${spec.name} 客户端", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Launch, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (spec.id == "dsh-go") "直达模型渠道" else "打开应用",
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                )
                            }
                        } else if (spec.id == "rikkahub" || spec.id == "kelivo") {
                            OutlinedButton(
                                onClick = { showQr = true },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("查看导入二维码", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                        if (detected.isInstalled && !detected.installedPackage.isNullOrBlank() &&
                            (spec.id == "dsh-go" || (primaryDeepLink == null && spec.id != "rikkahub" && spec.id != "kelivo"))
                        ) {
                            OutlinedButton(
                                onClick = { MobileAgentCatalog.launchApp(context, detected.installedPackage) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("打开 ${spec.name}", fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }

                    dshExportResult?.let { out ->
                        when (out) {
                            is DshExportResult.Saved -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = c.greenSoft,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "已保存：${out.displayPath}",
                                            color = c.green,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "在 dsh-go 打开「插件 → 从文件安装」选择该文件即可，安装后模型自动同步至 Magpie 渠道（密钥仅限本机网关，可随时在网关页轮换）。",
                                            color = c.fg2,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp,
                                        )
                                        if (detected.isInstalled && !detected.installedPackage.isNullOrBlank()) {
                                            OutlinedButton(
                                                onClick = { MobileAgentCatalog.launchApp(context, detected.installedPackage) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                modifier = Modifier.height(32.dp),
                                            ) {
                                                Icon(Icons.AutoMirrored.Outlined.Launch, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("打开 dsh-go", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                            is DshExportResult.Failed -> {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = c.redSoft,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = out.message,
                                        color = c.red,
                                        fontSize = 12.sp,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                            DshExportResult.NeedsSaf -> Unit
                        }
                    }

                    lastOutcome?.let { res ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (res.ok) c.greenSoft else c.redSoft,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = res.headline,
                                    color = if (res.ok) c.green else c.red,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = res.detail,
                                    color = c.fg2,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                )
                            }
                        }
                    }
                }
            }

            // Collapsible manual parameters (clean per-field copy table only — no redundant 方式一/方式二 blocks)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.card2,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showManualAdvanced = !showManualAdvanced },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Code, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (showManualAdvanced) "收起接入参数" else "展开接入参数",
                        color = c.fg2,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showManualAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = null,
                        tint = c.muted,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (showManualAdvanced) {
                // Exact per-field 1-tap copy table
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
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(field.label, color = c.muted, fontSize = 11.sp)
                                        Text(
                                            text = if (field.label.contains("Key") && keyLoading) "正在自动签发…" else field.value,
                                            color = c.fg,
                                            fontSize = 12.sp,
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
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = c.card2,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Key, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("专属网关密钥 (mobile-${spec.id})", color = c.muted, fontSize = 11.sp)
                                Text(
                                    text = when {
                                        keyLoading -> "正在自动签发…"
                                        callerKey.isNotBlank() -> callerKey
                                        else -> "magpie（网关就绪后自动签发）"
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
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(15.dp))
                            }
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
                                        }
                                    }.onFailure {
                                        Toast.makeText(context, "暂不支持自动生成：${it.message}", Toast.LENGTH_SHORT).show()
                                    }
                                    generating = false
                                }
                            },
                            enabled = !generating && status.phase == DaemonPhase.RUNNING,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            if (generating) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                            else Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("预览网关生成文件", fontSize = 12.sp)
                        }
                    }
                    // Only show gateway-generated config previews when explicitly requested for Termux CLI
                    generatedSnippets.orEmpty().forEach { snippet ->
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
                            }
                        }
                    }
                }
            }

            if (spec.id == "rikkahub") {
                val rikkaPayload = remember(status.gatewayUrl, effectiveKey, protocol, effectiveModel) {
                    MobileAgentConfigBuilder.buildRikkaHubSharePayload(status.gatewayUrl, effectiveKey, protocol, effectiveModel)
                }
                TextButton(
                    onClick = {
                        val ok = saveQrCodeToGallery(context, rikkaPayload, "magpie_rikkahub_${protocol.id}")
                        Toast.makeText(
                            context,
                            if (ok) "已保存导入二维码到相册 Pictures/Magpie" else "保存失败，请点击右上角二维码",
                            Toast.LENGTH_SHORT,
                        ).show()
                    },
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("仅存 RikkaHub 导入码到相册", fontSize = 12.sp)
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
