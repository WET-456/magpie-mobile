package com.magpie.mobile.ui.providers

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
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
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.PresetItem
import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.data.SignInState
import com.magpie.mobile.data.SubscriptionQuotaItem
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MonogramBadge
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class ProviderFilter(val label: String) {
    ALL("全部"),
    SUB("订阅"),
    API("API"),
    OFF("停用"),
}

private data class BuiltinSubDef(
    val id: String,
    val name: String,
    val note: String,
    val color: Long,
)

private val BUILTIN_SUBS = listOf(
    BuiltinSubDef("codex", "ChatGPT / Codex", "OAuth / 设备码 · 纯 Go", 0xFF10A37F),
    BuiltinSubDef("chatgpt-api", "ChatGPT API", "SIWC PKCE · 纯 Go", 0xFF2563EB),
    BuiltinSubDef("copilot", "GitHub Copilot", "设备码登录 · 纯 Go", 0xFF6366F1),
    BuiltinSubDef("gemini", "Gemini CLI", "Google OAuth · Code Assist", 0xFF3B82F6),
)

@Composable
fun ProvidersScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onNavigateToPlugins: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var providers by remember { mutableStateOf<List<ProviderItem>>(emptyList()) }
    var presets by remember { mutableStateOf<List<PresetItem>>(emptyList()) }
    var quotas by remember { mutableStateOf<List<SubscriptionQuotaItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf(ProviderFilter.ALL) }
    var query by remember { mutableStateOf("") }
    var refreshTick by remember { mutableIntStateOf(0) }

    var showAddSheet by remember { mutableStateOf(false) }
    var testBadges by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }
    var balanceBadges by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var busyProviderId by remember { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<ProviderItem?>(null) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        loading = true
        errorMsg = null
        runCatching { app.api.getProviders() }
            .onSuccess { resp ->
                providers = resp.providers
                presets = resp.presets
            }
            .onFailure { errorMsg = it.message ?: "读取供应商失败" }
        runCatching { app.api.getQuotas(asked = false) }
            .onSuccess { quotas = it }
        loading = false
    }

    val filtered = remember(providers, filter, query) {
        providers.filter { p ->
            val matchFilter = when (filter) {
                ProviderFilter.ALL -> true
                ProviderFilter.SUB -> p.isSubscription
                ProviderFilter.API -> !p.isSubscription
                ProviderFilter.OFF -> p.off
            }
            val matchQuery = query.isBlank() ||
                p.label.contains(query, ignoreCase = true) ||
                p.id.contains(query, ignoreCase = true) ||
                p.host.contains(query, ignoreCase = true)
            matchFilter && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "供应商",
                        color = c.fg,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.3).sp,
                    )
                    Text(
                        text = "${providers.size} 个已配置 · 80+ 预设与 4 大纯 Go 订阅",
                        color = c.muted,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = { refreshTick++ }, modifier = Modifier.size(36.dp)) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                    else Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(19.dp))
                }
                Button(
                    onClick = { showAddSheet = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                    modifier = Modifier.height(34.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("添加", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索供应商或域名…", color = c.muted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(11.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.line,
                    focusedContainerColor = c.card,
                    unfocusedContainerColor = c.card,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            SegmentedControl(
                options = ProviderFilter.entries.map { it to it.label },
                selected = filter,
                onSelect = { filter = it },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (!errorMsg.isNullOrBlank()) {
            item {
                MagpieCard(backgroundColor = c.redSoft) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = c.red,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        if (filtered.isEmpty() && !loading) {
            item {
                MagpieCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (providers.isEmpty()) "还没有配置任何供应商" else "没有匹配的供应商",
                            color = c.fg,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "登录 ChatGPT / Copilot / Gemini 订阅，或添加 DeepSeek、OpenRouter、Anthropic 等 API Key。",
                            color = c.muted,
                            fontSize = 12.sp,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = { showAddSheet = true },
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("添加供应商", fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        items(filtered, key = { it.id }) { p ->
            val quota = quotas.firstOrNull { q -> q.provider == p.id || (p.account?.user?.isNotBlank() == true && q.user == p.account.user) }
            val testRes = testBadges[p.id]
            val bal = balanceBadges[p.id] ?: quota?.balance.orEmpty()
            val busy = busyProviderId == p.id

            ProviderRowCard(
                p = p,
                quota = quota,
                testBadge = testRes,
                balanceText = bal,
                busy = busy,
                onToggle = { on ->
                    scope.launch {
                        busyProviderId = p.id
                        runCatching { app.api.toggleProvider(p.id, on) }
                            .onSuccess { providers = it.providers }
                            .onFailure { Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                        busyProviderId = null
                    }
                },
                onTest = {
                    scope.launch {
                        busyProviderId = p.id
                        runCatching { app.api.testProvider(p.id) }
                            .onSuccess { r ->
                                val first = r.results.firstOrNull()
                                val ok = first?.ok == true
                                val text = if (ok) "${first?.ms ?: 0}ms" else (first?.error?.take(28) ?: "失败")
                                testBadges = testBadges + (p.id to (ok to text))
                            }
                            .onFailure {
                                testBadges = testBadges + (p.id to (false to (it.message?.take(28) ?: "失败")))
                            }
                        busyProviderId = null
                    }
                },
                onRefreshModels = {
                    scope.launch {
                        busyProviderId = p.id
                        runCatching { app.api.refreshProviderModels(p.id) }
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
                        busyProviderId = p.id
                        runCatching { app.api.checkProviderBalance(p.id) }
                            .onSuccess { r ->
                                if (r.ok && r.amount.isNotBlank()) {
                                    balanceBadges = balanceBadges + (p.id to r.amount)
                                } else {
                                    Toast.makeText(context, r.error.ifBlank { "无余额信息" }, Toast.LENGTH_SHORT).show()
                                }
                            }
                            .onFailure { Toast.makeText(context, "查询失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                        busyProviderId = null
                    }
                },
                onDelete = { deleteTarget = p },
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
    }

    if (showAddSheet) {
        AddProviderSheet(
            app = app,
            presets = presets,
            onNavigateToPlugins = {
                showAddSheet = false
                onNavigateToPlugins()
            },
            onProviderSaved = { resp ->
                providers = resp.providers
                presets = resp.presets
                showAddSheet = false
            },
            onSignInDone = {
                showAddSheet = false
                refreshTick++
            },
            onDismiss = { showAddSheet = false },
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            containerColor = c.card,
            title = { Text("删除供应商", color = c.fg) },
            text = { Text("确定要删除「${target.label}」吗？相关配置将从网关移除。", color = c.fg2, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    deleteTarget = null
                    scope.launch {
                        runCatching { app.api.deleteProvider(target.id) }
                            .onSuccess { providers = it.providers }
                            .onFailure { Toast.makeText(context, "删除失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                    }
                }) {
                    Text("删除", color = c.red)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderRowCard(
    p: ProviderItem,
    quota: SubscriptionQuotaItem?,
    testBadge: Pair<Boolean, String>?,
    balanceText: String,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onRefreshModels: () -> Unit,
    onBalance: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = MagpieTheme.colors
    val dot = when {
        p.off -> DotKind.IDLE
        p.listError.isNotBlank() -> DotKind.ERROR
        p.ready -> DotKind.OK
        else -> DotKind.WARN
    }
    val accent = if (p.isSubscription) Color(0xFF10A37F) else c.accent

    MagpieCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MonogramBadge(text = p.label.take(2), accent = accent, size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(kind = dot, size = 7.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = p.label,
                            color = if (p.off) c.muted else c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = buildString {
                            if (p.account != null) {
                                append(p.account.user.ifBlank { p.account.agentName.ifBlank { "订阅账号" } })
                                if (p.account.plan.isNotBlank()) append(" · ").append(p.account.plan)
                            } else {
                                append(p.host.ifBlank { p.preset.ifBlank { p.id } })
                            }
                        },
                        color = c.muted,
                        fontSize = 11.5.sp,
                        fontFamily = MagpieMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(
                    checked = !p.off,
                    onCheckedChange = onToggle,
                    enabled = !busy,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = c.accentFg,
                        checkedTrackColor = c.accent,
                    ),
                )
            }

            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PillBadge(if (p.isSubscription) "订阅" else "API Key")
                PillBadge("模型 ${if (p.exposed > 0) p.exposed else p.models.count { it.on }}")
                if (p.key.set && p.key.masked.isNotBlank()) {
                    PillBadge(p.key.masked, mono = true)
                }
                if (balanceText.isNotBlank()) {
                    PillBadge(balanceText, bg = c.greenSoft, fg = c.green, mono = true)
                }
                testBadge?.let { (ok, label) ->
                    PillBadge(
                        text = label,
                        bg = if (ok) c.greenSoft else c.redSoft,
                        fg = if (ok) c.green else c.red,
                        mono = true,
                    )
                }
            }

            // Optional quota progress bar
            quota?.windows?.firstOrNull { !it.unlimited && it.used >= 0.0 }?.let { win ->
                Spacer(Modifier.height(8.dp))
                val pct = (win.used / 100.0).toFloat().coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(win.name.ifBlank { "额度" }, color = c.muted, fontSize = 11.sp, modifier = Modifier.weight(1f))
                    Text("${win.used.toInt()}%", color = c.fg2, fontSize = 11.sp, fontFamily = MagpieMono)
                }
                Spacer(Modifier.height(3.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = when {
                        pct >= 0.9f -> c.red
                        pct >= 0.7f -> c.amber
                        else -> c.accent
                    },
                    trackColor = c.pill,
                )
            }

            if (p.listError.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(p.listError, color = c.red, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onTest, enabled = !busy, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("测试", fontSize = 12.sp)
                }
                TextButton(onClick = onRefreshModels, enabled = !busy, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("刷新模型", fontSize = 12.sp)
                }
                TextButton(onClick = onBalance, enabled = !busy, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Icon(Icons.Outlined.AccountBalanceWallet, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("余额", fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                if (busy) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                } else {
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = c.muted, modifier = Modifier.size(17.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddProviderSheet(
    app: MagpieApplication,
    presets: List<PresetItem>,
    onNavigateToPlugins: () -> Unit,
    onProviderSaved: (com.magpie.mobile.data.ProvidersResponse) -> Unit,
    onSignInDone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var presetQuery by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf<PresetItem?>(null) }
    var showCustomDialog by remember { mutableStateOf(false) }

    // OAuth / Device-code Sign-In state
    var signInState by remember { mutableStateOf<SignInState?>(null) }
    var callbackInput by remember { mutableStateOf("") }
    var signInBusy by remember { mutableStateOf(false) }

    LaunchedEffect(signInState?.id, signInState?.state) {
        val st = signInState ?: return@LaunchedEffect
        if (st.id.isBlank() || st.state == "done" || st.state == "failed" || st.state == "canceled") return@LaunchedEffect
        while (true) {
            delay(2000)
            val polled = runCatching { app.api.pollSignIn(st.id) }.getOrNull() ?: continue
            signInState = polled
            if (polled.state == "done") {
                Toast.makeText(context, "登录成功：${polled.user.ifBlank { polled.agent }}", Toast.LENGTH_SHORT).show()
                onSignInDone()
                break
            }
            if (polled.state == "failed" || polled.state == "canceled") {
                break
            }
        }
    }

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
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 620.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("添加供应商", color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)

            // Active OAuth / Device flow card
            signInState?.let { st ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.accentSoft,
                    border = BorderStroke(0.8.dp, c.accent.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("正在登录 ${st.agent}（状态：${st.state}）", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (st.code.isNotBlank()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("授权码：", color = c.fg2, fontSize = 12.sp)
                                Text(st.code, color = c.accent, fontSize = 16.sp, fontFamily = MagpieMono, fontWeight = FontWeight.Bold)
                                IconButton(
                                    onClick = { copyToClipboard(context, "Device Code", st.code, "已复制授权码") },
                                    modifier = Modifier.size(28.dp),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                }
                            }
                        }
                        if (st.url.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(st.url))
                                    }.onFailure {
                                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(st.url))) }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("打开浏览器完成授权", fontSize = 12.sp)
                            }
                        }
                        if (st.pasteCallback || st.pasteCode || st.pasteKey) {
                            OutlinedTextField(
                                value = callbackInput,
                                onValueChange = { callbackInput = it },
                                placeholder = { Text("粘贴回调 URL 或授权码…", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    scope.launch {
                                        runCatching { app.api.submitSignInCallback(st.id, callbackInput.trim()) }
                                            .onSuccess {
                                                callbackInput = ""
                                                Toast.makeText(context, "已提交回调", Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure { Toast.makeText(context, "提交失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                                enabled = callbackInput.isNotBlank(),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("提交授权结果", fontSize = 12.sp)
                            }
                        }
                        if (st.error.isNotBlank()) {
                            Text(st.error, color = c.red, fontSize = 11.5.sp)
                        }
                        TextButton(onClick = {
                            scope.launch {
                                runCatching { app.api.cancelSignIn(st.id) }
                                signInState = null
                            }
                        }) {
                            Text("取消登录", color = c.muted, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Built-in pure-Go subscriptions
            Text("内置订阅（免 Key，纯 Go OAuth）", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BUILTIN_SUBS.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { sub ->
                            Surface(
                                shape = RoundedCornerShape(11.dp),
                                color = c.card2,
                                border = BorderStroke(0.7.dp, c.line),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = !signInBusy) {
                                        scope.launch {
                                            signInBusy = true
                                            runCatching { app.api.startSignIn(sub.id) }
                                                .onSuccess { st ->
                                                    signInState = st
                                                    if (st.url.isNotBlank()) {
                                                        runCatching {
                                                            CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(st.url))
                                                        }.onFailure {
                                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(st.url))) }
                                                        }
                                                    }
                                                }
                                                .onFailure { Toast.makeText(context, "发起登录失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                            signInBusy = false
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    MonogramBadge(sub.name.take(2), Color(sub.color), size = 30.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(sub.name, color = c.fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(sub.note, color = c.muted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            // Community plugins banner
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = c.pill,
                border = BorderStroke(0.7.dp, c.line),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToPlugins),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Extension, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("更多社区反代订阅（插件市场）", color = c.fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Qoder · WorkBuddy · ZCode · Factory · Zed · MiMo · Kiro · Devin · Command Code", color = c.muted, fontSize = 11.sp, maxLines = 2)
                    }
                }
            }

            // API key / relay / local presets
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("厂商 / 中转 / 本机预设 (${presets.size})", color = c.muted, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                TextButton(onClick = { showCustomDialog = true }) {
                    Text("+ 自定义端点", fontSize = 12.sp)
                }
            }
            OutlinedTextField(
                value = presetQuery,
                onValueChange = { presetQuery = it },
                placeholder = { Text("搜索 DeepSeek / Anthropic / OpenRouter / Ollama…", color = c.muted, fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(16.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                filteredPresets.take(40).chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        pair.forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = c.card2,
                                border = BorderStroke(0.6.dp, c.line),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedPreset = preset },
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(preset.name, color = c.fg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(preset.host.ifBlank { preset.kind }, color = c.muted, fontSize = 10.5.sp, fontFamily = MagpieMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        title = { Text(title, color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isCustom) {
                    OutlinedTextField(
                        value = id,
                        onValueChange = { id = it.lowercase().replace(Regex("[^a-z0-9_-]"), "") },
                        label = { Text("ID", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("显示名称", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    SegmentedControl(
                        options = listOf("chat" to "OpenAI", "anthropic" to "Anthropic", "gemini" to "Gemini"),
                        selected = proto,
                        onSelect = { proto = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("API Key", fontSize = 12.sp) },
                    singleLine = true,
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
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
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
