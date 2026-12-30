package com.magpie.mobile.ui.providers

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.data.PresetItem
import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.data.SubscriptionQuotaItem
import com.magpie.mobile.plugins.QuotaPaceMath
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.core.MagpiePeerLink
import com.magpie.mobile.ui.auth.SignInTarget
import com.magpie.mobile.ui.hub.ConnectPeerMagpieDialog
import com.magpie.mobile.ui.auth.UnifiedSignInSheet
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.ExpressiveLoadingIndicator
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieLogoTile
import com.magpie.mobile.ui.icons.MagpieIconResolver
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.PillSearchField
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class ProviderFilter(val label: String) {
    ALL("全部"),
    SUB("订阅"),
    API("API"),
}

private data class BuiltinSubDef(
    val id: String,
    val name: String,
    val note: String,
)

private val BUILTIN_SUBS = listOf(
    BuiltinSubDef("codex", "Codex", "ChatGPT OAuth"),
    BuiltinSubDef("chatgpt-api", "ChatGPT API", "SIWC PKCE"),
    BuiltinSubDef("copilot", "GitHub Copilot", "设备码登录"),
    BuiltinSubDef("gemini", "Gemini CLI", "Google OAuth"),
)

@Composable
fun ProvidersScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    refreshSignal: Int = 0,
    onOpenProvider: (String) -> Unit,
    onNavigateToPlugins: () -> Unit,
    onNavigateToRouting: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = app.uiCache

    var providers by remember { mutableStateOf(cache.providers) }
    var presets by remember { mutableStateOf(cache.presets) }
    var pluginSubs by remember { mutableStateOf(cache.pluginSubs) }
    var quotas by remember { mutableStateOf(cache.quotas) }
    var groupCount by remember { mutableIntStateOf(cache.groupCount) }
    var hasLoaded by remember { mutableStateOf(cache.providersLoaded) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(ProviderFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }

    var showAddSheet by remember { mutableStateOf(false) }
    var signInTarget by remember { mutableStateOf<SignInTarget?>(null) }
    var busyProviderId by remember { mutableStateOf<String?>(null) }
    var checkingInKey by remember { mutableStateOf<String?>(null) }
    var checkingAll by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val catalogVersion by app.catalogSync.catalogVersion.collectAsState()
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L) {
            providers = cache.providers
            if (cache.presets.isNotEmpty()) presets = cache.presets
            pluginSubs = cache.pluginSubs
            groupCount = cache.groupCount
            if (cache.quotasLoaded) quotas = cache.quotas
            if (cache.providersLoaded) hasLoaded = true
        }
    }

    LaunchedEffect(catalogVersion) {
        if (catalogVersion > 0L) {
            providers = cache.providers
            if (cache.presets.isNotEmpty()) presets = cache.presets
            pluginSubs = cache.pluginSubs
            groupCount = cache.groupCount
            if (cache.providersLoaded) hasLoaded = true
        }
    }

    LaunchedEffect(refreshSignal) {
        if (refreshSignal > 0) {
            providers = cache.providers
            presets = cache.presets
            pluginSubs = cache.pluginSubs
            groupCount = cache.groupCount
            refreshTick++
        }
    }

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        if (refreshTick == 0 && hasLoaded && app.preloader.isFresh()) return@LaunchedEffect
        loading = true
        errorMsg = null
        try {
            val groupsResp = safeSuspendCatching { app.api.getGroups() }.getOrNull()
            if (groupsResp != null) {
                groupCount = groupsResp.groups.size
                cache.groupCount = groupsResp.groups.size
                cache.routingGroups = groupsResp.groups
                cache.groupModelRefs = groupsResp.models
            }
            safeSuspendCatching { app.api.getProviders() }
                .onSuccess { resp ->
                    app.catalogSync.applyProvidersSnapshot(resp, groupsResp?.groups)
                    providers = resp.providers
                    presets = resp.presets
                    pluginSubs = resp.plugins
                    hasLoaded = true
                }
                .onFailure {
                    errorMsg = it.message ?: "读取供应商失败"
                    hasLoaded = true
                }
        } finally {
            loading = false
        }
    }

    val filtered = remember(providers, filter, query) {
        providers.filter { p ->
            val matchFilter = when (filter) {
                ProviderFilter.ALL -> true
                ProviderFilter.SUB -> p.isSubscription
                ProviderFilter.API -> !p.isSubscription
            }
            val matchQuery = query.isBlank() ||
                p.label.contains(query, ignoreCase = true) ||
                p.id.contains(query, ignoreCase = true) ||
                p.host.contains(query, ignoreCase = true)
            matchFilter && matchQuery
        }
    }

    val checkinableQuotas = remember(quotas) {
        quotas.filter { it.checkinKey.isNotBlank() && !it.off }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        ScreenHeader(
            title = "供应商",
            actions = {
                if (checkinableQuotas.isNotEmpty()) {
                    Surface(
                        shape = CircleShape,
                        color = c.accentSoft,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = gatewayReady && !checkingAll) {
                                scope.launch {
                                    checkingAll = true
                                    var okCount = 0
                                    checkinableQuotas.forEach { q ->
                                        safeSuspendCatching { app.api.checkinAccount(q.checkinBy, q.checkinKey) }
                                            .onSuccess { r ->
                                                if (r.outcome == "claimed" || r.outcome == "done") okCount++
                                            }
                                    }
                                    safeSuspendCatching { app.api.getQuotas(asked = false) }.onSuccess {
                                        quotas = it
                                        cache.quotas = it
                                        cache.quotasLoaded = true
                                    }
                                    checkingAll = false
                                    Toast.makeText(context, "已完成一键签到（$okCount/${checkinableQuotas.size}）", Toast.LENGTH_SHORT).show()
                                }
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = c.accent, modifier = Modifier.size(14.dp))
                            Text(
                                text = if (checkingAll) "签到中…" else "一键签到",
                                color = c.accent,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                }
                IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(38.dp)) {
                    if (loading) ExpressiveLoadingIndicator(color = c.accent, size = 20.dp)
                    else Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { showAddSheet = true }, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.Outlined.Add, contentDescription = "添加供应商", tint = c.fg, modifier = Modifier.size(24.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (providers.size > 4 || query.isNotBlank()) {
                item {
                    PillSearchField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = "搜索供应商",
                    )
                }
            }

            if (providers.isNotEmpty()) {
                item {
                    SegmentedControl(
                        options = ProviderFilter.entries.map { it to it.label },
                        selected = filter,
                        onSelect = { filter = it },
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                item {
                    MagpieCard(backgroundColor = c.redSoft, cornerRadius = 16.dp) {
                        Text(errorMsg.orEmpty(), color = c.red, fontSize = 12.5.sp, modifier = Modifier.padding(14.dp))
                    }
                }
            }

            if (filtered.isEmpty() && hasLoaded && !loading) {
                item {
                    MagpieCard(cornerRadius = 20.dp) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = if (providers.isEmpty()) "尚未添加供应商" else "没有匹配的供应商",
                                color = c.fg,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "支持内置订阅、插件订阅与 80+ API Key 预设。",
                                color = c.muted,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                            )
                            Spacer(Modifier.height(18.dp))
                            Button(
                                onClick = { showAddSheet = true },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("添加供应商", fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            } else if (filtered.isNotEmpty()) {
                item {
                    MagpieCard(cornerRadius = 22.dp) {
                        filtered.forEachIndexed { idx, p ->
                            if (idx > 0) MagpieCardDivider(indentStart = 64.dp)
                            val matchedQuota = remember(quotas, p.id, p.account?.agent) {
                                val acctAgent = p.account?.agent?.ifBlank { p.id } ?: p.id
                                quotas.firstOrNull { q ->
                                    q.provider.equals(p.id, ignoreCase = true) ||
                                        q.provider.equals(acctAgent, ignoreCase = true)
                                }
                            }
                            CleanProviderRow(
                                p = p,
                                quota = matchedQuota,
                                busy = busyProviderId == p.id,
                                checkingIn = checkingInKey != null && checkingInKey == matchedQuota?.checkinKey,
                                onCheckin = {
                                    val q = matchedQuota ?: return@CleanProviderRow
                                    if (q.checkinKey.isBlank()) return@CleanProviderRow
                                    scope.launch {
                                        checkingInKey = q.checkinKey
                                        safeSuspendCatching { app.api.checkinAccount(q.checkinBy, q.checkinKey) }
                                            .onSuccess { r ->
                                                val msg = when (r.outcome) {
                                                    "claimed", "done" -> "${p.label} 签到成功${if (r.credit.isNotBlank()) " +${r.credit}" else ""}"
                                                    else -> r.msg.ifBlank { "${p.label}：${r.outcome.ifBlank { "已完成" }}" }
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
                                onToggle = { on ->
                                    scope.launch {
                                        busyProviderId = p.id
                                        safeSuspendCatching {
                                            app.catalogSync.runProviderMutation { app.api.toggleProvider(p.id, on) }
                                        }
                                            .onSuccess {
                                                providers = it.providers
                                            }
                                            .onFailure { Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                        busyProviderId = null
                                    }
                                },
                                onClick = { onOpenProvider(p.id) },
                            )
                        }
                    }
                }
            }

            // Clean shortcut rows for Routing Groups & Reverse-Proxy Plugins
            item {
                MagpieCard(cornerRadius = 20.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateToRouting)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.AltRoute, contentDescription = null, tint = c.fg2, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("路由与多账号容灾组", color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text("实时调度轨迹 · 已配置 $groupCount 个路由组", color = c.muted, fontSize = 12.sp)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(18.dp))
                    }
                    MagpieCardDivider(indentStart = 48.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateToPlugins)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Extension, contentDescription = null, tint = c.fg2, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("社区插件", color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text("Kiro · Qoder · WorkBuddy · Cursor · Zed · Factory 等", color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddProviderSheet(
            app = app,
            presets = presets,
            pluginSubs = pluginSubs,
            onStartSignIn = { target ->
                showAddSheet = false
                signInTarget = target
            },
            onNavigateToPlugins = {
                showAddSheet = false
                onNavigateToPlugins()
            },
            onProviderSaved = { resp ->
                app.catalogSync.applyProvidersSnapshot(resp)
                providers = resp.providers
                presets = resp.presets
                pluginSubs = resp.plugins
                hasLoaded = true
                showAddSheet = false
            },
            onDismiss = { showAddSheet = false },
        )
    }

    signInTarget?.let { target ->
        UnifiedSignInSheet(
            app = app,
            target = target,
            onDone = {
                signInTarget = null
                refreshTick++
            },
            onDismiss = { signInTarget = null },
        )
    }
}

@Composable
private fun CleanProviderRow(
    p: ProviderItem,
    quota: SubscriptionQuotaItem?,
    busy: Boolean,
    checkingIn: Boolean,
    onCheckin: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    val c = MagpieTheme.colors
    val dot = when {
        p.off -> DotKind.IDLE
        p.listError.isNotBlank() -> DotKind.ERROR
        p.ready -> DotKind.OK
        else -> DotKind.WARN
    }
    val modelCount = if (p.exposed > 0 || p.noModels) p.exposed else p.models.count { it.on && !it.disabled }
    val primaryMeter = remember(quota?.windows) {
        quota?.windows?.firstOrNull()?.let { QuotaPaceMath.compute(it) }
    }
    val canCheckin = quota != null && quota.checkinKey.isNotBlank() && !p.off
    val checkedToday = quota?.checkin?.outcome == "claimed" || quota?.checkin?.outcome == "done"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MagpieLogoTile(icon = p.icon, size = 38.dp, monogram = p.label.take(2), dimmed = p.off)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            // Line 1: status dot + provider name + inline quota/balance badge (flat single row!)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(kind = dot, size = 6.5.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    text = p.label,
                    color = if (p.off) c.muted else c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (primaryMeter != null && !primaryMeter.isTextOnly) {
                    val pct = primaryMeter.remainingPercent.toInt().coerceIn(0, 100)
                    val qColor = when {
                        pct <= 10 -> c.red
                        pct <= 25 -> c.amber
                        else -> c.quotaFill
                    }
                    Spacer(Modifier.width(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(c.quotaTrack),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth((pct / 100f).coerceIn(0.05f, 1f))
                                    .clip(CircleShape)
                                    .background(qColor),
                            )
                        }
                        Text(
                            text = "$pct%",
                            color = qColor,
                            fontSize = 11.sp,
                            fontFamily = MagpieMono,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                } else if (!quota?.balance.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = quota!!.balance,
                        color = c.green,
                        fontSize = 11.sp,
                        fontFamily = MagpieMono,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            // Line 2: compact single-line account/host + model count + inline check-in pill
            Row(verticalAlignment = Alignment.CenterVertically) {
                val subtitle = buildString {
                    if (p.account != null) {
                        append(p.account.user.ifBlank { p.account.plan.ifBlank { "订阅账号" } })
                    } else {
                        append(p.host.ifBlank { p.preset.ifBlank { p.id } })
                    }
                    append(" · ").append(modelCount).append(" 模型")
                    if (p.listOff) append(" · 手动")
                }
                Text(
                    text = subtitle,
                    color = if (p.listError.isNotBlank()) c.red else c.muted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (canCheckin) {
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = if (checkedToday) c.greenSoft else c.accentSoft,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !checkingIn, onClick = onCheckin),
                    ) {
                        Text(
                            text = when {
                                checkingIn -> "签到中"
                                checkedToday -> "已签到"
                                else -> "签到"
                            },
                            color = if (checkedToday) c.green else c.accent,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = "模型设置",
            tint = c.faint,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(4.dp))
        Switch(
            checked = !p.off,
            onCheckedChange = onToggle,
            enabled = !busy,
            colors = magpieSwitchColors(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddProviderSheet(
    app: MagpieApplication,
    presets: List<PresetItem>,
    pluginSubs: List<PluginSubItem>,
    onStartSignIn: (SignInTarget) -> Unit,
    onNavigateToPlugins: () -> Unit,
    onProviderSaved: (com.magpie.mobile.data.ProvidersResponse) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var presetQuery by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf<PresetItem?>(null) }
    var showCustomDialog by remember { mutableStateOf(false) }
    var showPeerDialog by remember { mutableStateOf(false) }
    var connectingPeer by remember { mutableStateOf(false) }

    val filteredPresets = remember(presets, presetQuery) {
        if (presetQuery.isBlank()) presets
        else presets.filter {
            it.name.contains(presetQuery, ignoreCase = true) ||
                it.id.contains(presetQuery, ignoreCase = true) ||
                it.host.contains(presetQuery, ignoreCase = true)
        }
    }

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
                .heightIn(max = 660.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("添加供应商", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)

            SectionHeaderText("内置订阅（免 Key · 支持桌面 UA 登录）")
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                BUILTIN_SUBS.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { sub ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = c.card2,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onStartSignIn(SignInTarget.Builtin(sub.id, sub.name)) },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MagpieLogoTile(
                                        icon = MagpieIconResolver.builtinSubscriptionIcon(sub.id),
                                        size = 32.dp,
                                        container = c.card,
                                        monogram = sub.name.take(2),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sub.name, color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(sub.note, color = c.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            if (pluginSubs.isNotEmpty()) {
                SectionHeaderText("已安装的订阅插件")
                MagpieCard(backgroundColor = c.card2, cornerRadius = 14.dp) {
                    pluginSubs.forEachIndexed { idx, sub ->
                        if (idx > 0) MagpieCardDivider(indentStart = 54.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onStartSignIn(SignInTarget.Plugin(sub)) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MagpieLogoTile(icon = sub.icon, size = 32.dp, container = c.card, monogram = sub.name.ifBlank { sub.pid }.take(2))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sub.name.ifBlank { sub.pid }, color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = if (sub.signedIn) "已登录 · ${sub.models} 个模型" else "点击登录订阅账号",
                                    color = if (sub.signedIn) c.green else c.muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (sub.signedIn) {
                                PillBadge("已登录", bg = c.greenSoft, fg = c.green)
                                Spacer(Modifier.width(4.dp))
                            }
                            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.pill,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = onNavigateToPlugins),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Extension, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("安装更多社区插件", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Kiro · Qoder · WorkBuddy · Cursor · Zed · Factory · MiMo", color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(17.dp))
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.card2,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showPeerDialog = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Devices, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("连接另一台 Magpie（电脑 / 手机互通）", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("同步对方全部模型、路由组与配额，支持手机连电脑及手机互连", color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(17.dp))
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                SectionHeaderText("API Key 预设 (${presets.size})", modifier = Modifier.weight(1f))
                TextButton(
                    onClick = { showCustomDialog = true },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text("+ 自定义端点", color = c.accent, fontSize = 12.sp)
                }
            }

            PillSearchField(
                value = presetQuery,
                onValueChange = { presetQuery = it },
                placeholder = "搜索 DeepSeek、Anthropic、OpenRouter…",
            )

            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                filteredPresets.take(40).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(13.dp),
                                color = c.card2,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .clickable {
                                        if (preset.id == MagpiePeerLink.REMOTE_MAGPIE_PRESET) {
                                            showPeerDialog = true
                                        } else {
                                            selectedPreset = preset
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MagpieLogoTile(icon = preset.icon, size = 30.dp, container = c.card, monogram = preset.name.take(2))
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(preset.name, color = c.fg, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        val subLabel = preset.host.ifBlank {
                                            when (preset.kind.lowercase()) {
                                                "partner" -> "官方合作"
                                                "vendor" -> "官方接口"
                                                "aggregator" -> "聚合平台"
                                                "cloud" -> "云服务"
                                                "coding" -> "编程专用"
                                                "relay" -> "中转站"
                                                "local" -> "本机服务"
                                                else -> preset.kind.ifBlank { preset.id }
                                            }
                                        }
                                        Text(subLabel, color = c.muted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }

    selectedPreset?.let { preset ->
        AddKeyDialog(
            title = "添加 ${preset.name}",
            defaultId = preset.id,
            defaultName = preset.name,
            defaultBase = preset.chat.ifBlank { preset.responses.ifBlank { preset.anthropic.ifBlank { preset.gemini } } },
            presetId = preset.id,
            isCustom = false,
            onDismiss = { selectedPreset = null },
            onSave = { payload ->
                scope.launch {
                    safeSuspendCatching { app.catalogSync.runProviderMutation { app.api.saveProvider(payload) } }
                        .onSuccess {
                            selectedPreset = null
                            Toast.makeText(context, "已添加 ${preset.name}", Toast.LENGTH_SHORT).show()
                            onProviderSaved(it)
                        }
                        .onFailure { Toast.makeText(context, "保存失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            },
        )
    }

    if (showCustomDialog) {
        AddKeyDialog(
            title = "自定义兼容端点",
            defaultId = "custom",
            defaultName = "Custom API",
            defaultBase = "https://api.example.com/v1",
            presetId = "",
            isCustom = true,
            onDismiss = { showCustomDialog = false },
            onSave = { payload ->
                scope.launch {
                    safeSuspendCatching { app.catalogSync.runProviderMutation { app.api.saveProvider(payload) } }
                        .onSuccess {
                            showCustomDialog = false
                            Toast.makeText(context, "已添加自定义供应商", Toast.LENGTH_SHORT).show()
                            onProviderSaved(it)
                        }
                        .onFailure { Toast.makeText(context, "保存失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            },
        )
    }

    if (showPeerDialog) {
        ConnectPeerMagpieDialog(
            busy = connectingPeer,
            onConnect = { payload ->
                connectingPeer = true
                scope.launch {
                    safeSuspendCatching { app.catalogSync.runProviderMutation { app.api.saveProvider(payload) } }
                        .onSuccess {
                            showPeerDialog = false
                            Toast.makeText(context, "已连接对方 Magpie 并同步模型", Toast.LENGTH_SHORT).show()
                            onProviderSaved(it)
                        }
                        .onFailure { Toast.makeText(context, "连接失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                    connectingPeer = false
                }
            },
            onDismiss = { if (!connectingPeer) showPeerDialog = false },
        )
    }
}

@Composable
private fun AddKeyDialog(
    title: String,
    defaultId: String,
    defaultName: String,
    defaultBase: String,
    presetId: String,
    isCustom: Boolean,
    onDismiss: () -> Unit,
    onSave: (kotlinx.serialization.json.JsonObject) -> Unit,
) {
    val c = MagpieTheme.colors
    var id by remember { mutableStateOf(defaultId) }
    var name by remember { mutableStateOf(defaultName) }
    var apiKey by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf(defaultBase) }
    var revealKey by remember { mutableStateOf(false) }
    var proto by remember { mutableStateOf("chat") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text(title, color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isCustom) {
                    OutlinedTextField(
                        value = id,
                        onValueChange = { id = it.lowercase().replace(Regex("[^a-z0-9_-]"), "") },
                        label = { Text("ID", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("显示名称", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SegmentedControl(
                        options = listOf("chat" to "OpenAI", "anthropic" to "Anthropic", "gemini" to "Gemini"),
                        selected = proto,
                        onSelect = { proto = it },
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = if (revealKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { revealKey = !revealKey }) {
                            Icon(if (revealKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("Base URL（可选覆盖）", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val body = buildJsonObject {
                        put("new", true)
                        put("id", id.ifBlank { defaultId })
                        put("name", name.ifBlank { defaultName })
                        if (presetId.isNotBlank()) put("preset", presetId)
                        if (apiKey.isNotBlank()) put("key", apiKey.trim())
                        if (baseUrl.isNotBlank()) {
                            when (proto) {
                                "anthropic" -> put("anthropic", baseUrl.trim())
                                "gemini" -> put("gemini", baseUrl.trim())
                                else -> put("chat", baseUrl.trim())
                            }
                        }
                    }
                    onSave(body)
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = c.muted)
            }
        },
    )
}
