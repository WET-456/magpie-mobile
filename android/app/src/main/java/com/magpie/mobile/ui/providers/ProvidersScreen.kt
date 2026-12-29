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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.data.PresetItem
import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.ui.auth.SignInTarget
import com.magpie.mobile.ui.auth.UnifiedSignInSheet
import com.magpie.mobile.ui.components.DotKind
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
import com.magpie.mobile.ui.theme.MagpieMono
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
    var groupCount by remember { mutableIntStateOf(cache.groupCount) }
    var hasLoaded by remember { mutableStateOf(cache.providersLoaded) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(ProviderFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }

    var showAddSheet by remember { mutableStateOf(false) }
    var activeDetail by remember { mutableStateOf<ProviderItem?>(null) }
    var signInTarget by remember { mutableStateOf<SignInTarget?>(null) }
    var busyProviderId by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<ProviderItem?>(null) }
    var testBadges by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }
    var balanceBadges by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        loading = true
        errorMsg = null
        runCatching { app.api.getProviders() }
            .onSuccess { resp ->
                providers = resp.providers
                presets = resp.presets
                pluginSubs = resp.plugins
                hasLoaded = true
                cache.providers = resp.providers
                cache.presets = resp.presets
                cache.pluginSubs = resp.plugins
                cache.providersLoaded = true
            }
            .onFailure {
                errorMsg = it.message ?: "读取供应商失败"
                hasLoaded = true
            }
        runCatching { app.api.getGroups() }
            .onSuccess {
                groupCount = it.groups.size
                cache.groupCount = it.groups.size
            }
        loading = false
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        ScreenHeader(
            title = "供应商",
            actions = {
                IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(38.dp)) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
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
                                text = "支持内置订阅、反代插件订阅与 80+ API Key 预设。",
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
                            CleanProviderRow(
                                p = p,
                                testBadge = testBadges[p.id],
                                balanceText = balanceBadges[p.id].orEmpty(),
                                busy = busyProviderId == p.id,
                                onToggle = { on ->
                                    scope.launch {
                                        busyProviderId = p.id
                                        runCatching { app.api.toggleProvider(p.id, on) }
                                            .onSuccess {
                                                providers = it.providers
                                                cache.providers = it.providers
                                            }
                                            .onFailure { Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                        busyProviderId = null
                                    }
                                },
                                onClick = { activeDetail = p },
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
                            Text("社区反代订阅插件", color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text("Kiro · Qoder · WorkBuddy · Cursor · Zed · Factory 等", color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }

    // Provider Detail & Actions Bottom Sheet (keeps main list super clean!)
    activeDetail?.let { p ->
        val latest = providers.firstOrNull { it.id == p.id } ?: p
        ProviderDetailSheet(
            p = latest,
            testBadge = testBadges[latest.id],
            balanceText = balanceBadges[latest.id].orEmpty(),
            busy = busyProviderId == latest.id,
            onTest = {
                scope.launch {
                    busyProviderId = latest.id
                    runCatching { app.api.testProvider(latest.id) }
                        .onSuccess { r ->
                            val first = r.results.firstOrNull()
                            val ok = first?.ok == true
                            val text = if (ok) "${first?.ms ?: 0}ms" else (first?.error?.take(40) ?: "失败")
                            testBadges = testBadges + (latest.id to (ok to text))
                        }
                        .onFailure {
                            testBadges = testBadges + (latest.id to (false to (it.message?.take(40) ?: "失败")))
                        }
                    busyProviderId = null
                }
            },
            onRefreshModels = {
                scope.launch {
                    busyProviderId = latest.id
                    runCatching { app.api.refreshProviderModels(latest.id) }
                        .onSuccess { r ->
                            Toast.makeText(context, "已同步 ${r.count} 个模型", Toast.LENGTH_SHORT).show()
                            refreshTick++
                        }
                        .onFailure { Toast.makeText(context, "刷新失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                    busyProviderId = null
                }
            },
            onBalance = {
                scope.launch {
                    busyProviderId = latest.id
                    runCatching { app.api.checkProviderBalance(latest.id) }
                        .onSuccess { r ->
                            if (r.ok && r.amount.isNotBlank()) {
                                balanceBadges = balanceBadges + (latest.id to r.amount)
                            } else {
                                Toast.makeText(context, r.error.ifBlank { "无余额信息" }, Toast.LENGTH_SHORT).show()
                            }
                        }
                        .onFailure { Toast.makeText(context, "查询失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                    busyProviderId = null
                }
            },
            onDelete = {
                activeDetail = null
                deleteTarget = latest
            },
            onDismiss = { activeDetail = null },
        )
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
                providers = resp.providers
                presets = resp.presets
                pluginSubs = resp.plugins
                hasLoaded = true
                cache.providers = resp.providers
                cache.presets = resp.presets
                cache.pluginSubs = resp.plugins
                cache.providersLoaded = true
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

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = c.card,
            title = { Text("删除供应商", color = c.fg) },
            text = { Text("确定要删除「${target.label}」吗？相关配置将从网关移除。", color = c.fg2, fontSize = 13.5.sp) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        runCatching { app.api.deleteProvider(target.id) }
                            .onSuccess {
                                providers = it.providers
                                cache.providers = it.providers
                            }
                            .onFailure { Toast.makeText(context, "删除失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                    }
                }) {
                    Text("删除", color = c.red, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) {
                    Text("取消", color = c.muted)
                }
            },
        )
    }
}

@Composable
private fun CleanProviderRow(
    p: ProviderItem,
    testBadge: Pair<Boolean, String>?,
    balanceText: String,
    busy: Boolean,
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
    val modelCount = if (p.exposed > 0) p.exposed else p.models.count { it.on }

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
                )
            }
            Spacer(Modifier.height(2.dp))
            val subtitle = buildString {
                if (p.account != null) {
                    append(p.account.user.ifBlank { p.account.plan.ifBlank { "订阅账号" } })
                } else {
                    append(p.host.ifBlank { p.preset.ifBlank { p.id } })
                }
                append(" · ").append(modelCount).append(" 模型")
                if (balanceText.isNotBlank()) append(" · ").append(balanceText)
                testBadge?.let { (_, label) -> append(" · ").append(label) }
            }
            Text(
                text = subtitle,
                color = if (testBadge?.first == false || p.listError.isNotBlank()) c.red else c.muted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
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
private fun ProviderDetailSheet(
    p: ProviderItem,
    testBadge: Pair<Boolean, String>?,
    balanceText: String,
    busy: Boolean,
    onTest: () -> Unit,
    onRefreshModels: () -> Unit,
    onBalance: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val modelCount = if (p.exposed > 0) p.exposed else p.models.count { it.on }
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MagpieLogoTile(icon = p.icon, size = 52.dp, monogram = p.label.take(2))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(p.label, color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = p.account?.user?.ifBlank { p.host } ?: p.host.ifBlank { p.id },
                        color = c.muted,
                        fontSize = 12.sp,
                        fontFamily = MagpieMono,
                    )
                }
                if (busy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(18.dp))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillBadge(if (p.isSubscription) "订阅账号" else "API Key")
                PillBadge("模型 $modelCount")
                if (p.key.set && p.key.masked.isNotBlank()) PillBadge(p.key.masked, mono = true)
                if (balanceText.isNotBlank()) PillBadge(balanceText, bg = c.greenSoft, fg = c.green, mono = true)
            }

            testBadge?.let { (ok, label) ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (ok) c.greenSoft else c.redSoft)
                        .padding(12.dp),
                ) {
                    Text(
                        text = if (ok) "连通测试成功 · $label" else "测试失败：$label",
                        color = if (ok) c.green else c.red,
                        fontSize = 12.5.sp,
                        fontFamily = MagpieMono,
                    )
                }
            }

            if (p.listError.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.redSoft)
                        .padding(12.dp),
                ) {
                    Text(p.listError, color = c.red, fontSize = 12.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onTest,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("测速", fontSize = 12.5.sp)
                }
                OutlinedButton(
                    onClick = onRefreshModels,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("刷新模型", fontSize = 12.5.sp)
                }
                OutlinedButton(
                    onClick = onBalance,
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("查余额", fontSize = 12.5.sp)
                }
            }

            TextButton(
                onClick = onDelete,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("删除此供应商", color = c.red, fontSize = 13.5.sp)
            }
        }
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
                SectionHeaderText("已安装的反代订阅插件")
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
                        Text("安装更多反代订阅插件", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Kiro · Qoder · WorkBuddy · Cursor · Zed · Factory · MiMo", color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                                    .clickable { selectedPreset = preset },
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
                    runCatching { app.api.saveProvider(payload) }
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
                    runCatching { app.api.saveProvider(payload) }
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
