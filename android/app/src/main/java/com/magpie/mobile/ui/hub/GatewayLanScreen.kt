package com.magpie.mobile.ui.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.MagpieForegroundService
import com.magpie.mobile.core.RunMode
import com.magpie.mobile.data.CallerKeyItem
import com.magpie.mobile.data.SettingsSummary
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.components.formatCost
import com.magpie.mobile.ui.components.formatTokens
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch

@Composable
fun GatewayLanScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: () -> Unit,
    onOpenQr: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val runMode by app.prefs.runMode.collectAsState()
    var settings by remember { mutableStateOf<SettingsSummary?>(null) }
    var callerKeys by remember { mutableStateOf<List<CallerKeyItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busyLan by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    // Caller key dialogs
    var showAddKeyDialog by remember { mutableStateOf(false) }
    var newKeyName by remember { mutableStateOf("") }
    var mintedSecret by remember { mutableStateOf<String?>(null) }
    var confirmDeleteKey by remember { mutableStateOf<CallerKeyItem?>(null) }

    // Remote dashboard mode input
    var remoteLinkInput by remember {
        mutableStateOf(
            if (app.prefs.remoteUrl.isNotBlank()) {
                if (app.prefs.remoteKey.isNotBlank()) "${app.prefs.remoteUrl}/?k=${app.prefs.remoteKey}"
                else app.prefs.remoteUrl
            } else ""
        )
    }
    var selectedMode by remember(runMode) { mutableStateOf(runMode) }
    val parsedRemote = remember(remoteLinkInput) { app.api.parseRemoteLink(remoteLinkInput) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val baseUrl = status.gatewayUrl.trimEnd('/')

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        loading = true
        errorMsg = null
        try {
            settings = app.api.getSettings()
            callerKeys = app.api.getCallerKeys().keys
        } catch (e: Exception) {
            errorMsg = e.message ?: "加载网关配置失败"
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .padding(horizontal = 16.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
            }
            Spacer(Modifier.width(4.dp))
            Text("网关与局域网", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            IconButton(onClick = { refreshTick++ }, enabled = gatewayReady && !loading) {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.accent)
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp),
        ) {
            errorMsg?.let { err ->
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.redSoft)
                            .padding(12.dp),
                    ) {
                        Text(err, color = c.red, fontSize = 12.sp)
                    }
                }
            }

            // Live endpoints card
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Router, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Text("活跃接口地址", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            if (status.isRemote) {
                                PillBadge("远程看板", bg = c.accentSoft, fg = c.accent)
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        EndpointRow("OpenAI /v1", "$baseUrl/v1")
                        MagpieCardDivider()
                        EndpointRow("Anthropic", baseUrl)
                        MagpieCardDivider()
                        EndpointRow("Gemini", "$baseUrl/v1beta")
                        MagpieCardDivider()
                        EndpointRow("MCP Router", "$baseUrl/mcp/magpie/hub")
                    }
                }
            }

            // LAN Sharing card
            item {
                val lanOn = settings?.lan == true
                val lanURLs = settings?.lanURLs.orEmpty()
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Wifi, contentDescription = null, tint = if (lanOn) c.green else c.muted, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("局域网共享", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (status.isRemote) "当前为远程看板模式，请在远端设备开关" else "允许同局域网设备调用本机网关",
                                    color = c.muted,
                                    fontSize = 11.5.sp,
                                )
                            }
                            Switch(
                                checked = lanOn,
                                onCheckedChange = { on ->
                                    busyLan = true
                                    scope.launch {
                                        runCatching { settings = app.api.setLanSharing(on) }
                                            .onFailure { errorMsg = it.message ?: "切换局域网共享失败" }
                                        busyLan = false
                                    }
                                },
                                enabled = gatewayReady && !status.isRemote && !busyLan,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = c.accentFg,
                                    checkedTrackColor = c.accent,
                                ),
                            )
                        }

                        if (lanURLs.isNotEmpty()) {
                            MagpieCardDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("局域网访问地址", color = c.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                lanURLs.forEach { url ->
                                    EndpointRow("LAN", url)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = onOpenQr,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("展示网关二维码")
                        }
                    }
                }
            }

            // Caller Keys CRUD card
            item {
                val currency = settings?.currency ?: "usd"
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Key, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("调用方密钥", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    newKeyName = ""
                                    showAddKeyDialog = true
                                },
                                enabled = gatewayReady,
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("新建密钥", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        if (callerKeys.isEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            Text("暂无调用方密钥，点击右上角「新建密钥」为客户端或局域网设备签发。", color = c.muted, fontSize = 12.sp)
                        } else {
                            callerKeys.forEachIndexed { idx, item ->
                                if (idx > 0) MagpieCardDivider()
                                CallerKeyRow(
                                    item = item,
                                    currency = currency,
                                    onToggle = { on ->
                                        scope.launch {
                                            runCatching {
                                                callerKeys = app.api.toggleCallerKey(item.id, on).keys
                                            }.onFailure { errorMsg = it.message ?: "更新密钥状态失败" }
                                        }
                                    },
                                    onCopy = {
                                        scope.launch {
                                            runCatching {
                                                val secret = app.api.copyCallerKey(item.id)
                                                if (secret.isNotBlank()) {
                                                    copyToClipboard(context, item.name, secret, "已复制密钥 ${item.name}")
                                                } else {
                                                    errorMsg = "未返回密钥内容"
                                                }
                                            }.onFailure { errorMsg = it.message ?: "复制密钥失败" }
                                        }
                                    },
                                    onDelete = { confirmDeleteKey = item },
                                )
                            }
                        }
                    }
                }
            }

            // Remote Magpie Dashboard card
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Link, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Text("运行模式与远程看板", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        SegmentedControl(
                            options = listOf(
                                RunMode.LOCAL to "本机模式",
                                RunMode.REMOTE to "远程看板模式",
                            ),
                            selected = selectedMode,
                            onSelect = { selectedMode = it },
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (selectedMode == RunMode.LOCAL) {
                            Text(
                                text = "在手机本地运行 Magpie Go 网关进程（${app.daemon.localGatewayUrl()}），离线可用。",
                                color = c.muted,
                                fontSize = 12.sp,
                            )
                            if (runMode != RunMode.LOCAL) {
                                Button(
                                    onClick = {
                                        app.prefs.setRunMode(RunMode.LOCAL)
                                        app.api.resetRemoteSession()
                                        MagpieForegroundService.start(context)
                                        app.daemon.startIfNeeded()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("切换回本机模式并启动网关", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        } else {
                            Text(
                                text = "粘贴电脑端 Magpie Web 链接（含 ?k= 密钥），手机将直接管理远端实例并停用本机进程。",
                                color = c.muted,
                                fontSize = 12.sp,
                            )
                            OutlinedTextField(
                                value = remoteLinkInput,
                                onValueChange = { remoteLinkInput = it },
                                placeholder = { Text("http://192.168.1.10:3430/?k=...", color = c.faint, fontSize = 12.sp) },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 12.sp, color = c.fg),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = c.accent,
                                    unfocusedBorderColor = c.line,
                                    focusedContainerColor = c.card2,
                                    unfocusedContainerColor = c.card2,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (parsedRemote != null) {
                                val (rUrl, rKey) = parsedRemote
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(c.card2)
                                        .border(0.8.dp, c.line2, RoundedCornerShape(8.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                ) {
                                    Text(
                                        text = "解析结果：$rUrl" + if (rKey.isNotBlank()) " · 密钥已识别 (${rKey.take(4)}…)" else " · 未包含密钥",
                                        color = c.fg2,
                                        fontSize = 11.sp,
                                        fontFamily = MagpieMono,
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    val pair = parsedRemote ?: return@Button
                                    app.prefs.remoteUrl = pair.first
                                    app.prefs.remoteKey = pair.second
                                    app.prefs.setRunMode(RunMode.REMOTE)
                                    app.api.resetRemoteSession()
                                    MagpieForegroundService.stop(context)
                                    app.daemon.startIfNeeded()
                                    refreshTick++
                                },
                                enabled = parsedRemote != null,
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("应用并连接远程看板", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddKeyDialog) {
        AlertDialog(
            onDismissRequest = { showAddKeyDialog = false },
            containerColor = c.card,
            titleContentColor = c.fg,
            textContentColor = c.fg2,
            title = { Text("新建调用方密钥", fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = newKeyName,
                    onValueChange = { newKeyName = it },
                    label = { Text("名称（例如 laptop / rikkahub）") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = newKeyName.trim().ifBlank { "mobile-key" }
                        showAddKeyDialog = false
                        scope.launch {
                            runCatching {
                                val resp = app.api.addCallerKey(name)
                                callerKeys = resp.keys
                                if (resp.secret.isNotBlank()) mintedSecret = resp.secret
                            }.onFailure { errorMsg = it.message ?: "创建密钥失败" }
                        }
                    },
                ) { Text("创建", color = c.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { showAddKeyDialog = false }) { Text("取消", color = c.muted) }
            },
        )
    }

    mintedSecret?.let { secret ->
        AlertDialog(
            onDismissRequest = { mintedSecret = null },
            containerColor = c.card,
            titleContentColor = c.fg,
            textContentColor = c.fg2,
            title = { Text("密钥已创建", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("请立即复制保存，弹窗关闭后仍可通过行内复制按钮读取。", fontSize = 12.sp, color = c.muted)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.card2)
                            .border(0.8.dp, c.line, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                    ) {
                        Text(secret, fontFamily = MagpieMono, fontSize = 12.sp, color = c.fg)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    copyToClipboard(context, "Caller Key", secret, "已复制新密钥")
                }) { Text("复制密钥", color = c.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { mintedSecret = null }) { Text("关闭", color = c.muted) }
            },
        )
    }

    confirmDeleteKey?.let { key ->
        AlertDialog(
            onDismissRequest = { confirmDeleteKey = null },
            containerColor = c.card,
            titleContentColor = c.fg,
            textContentColor = c.fg2,
            title = { Text("删除密钥？", fontWeight = FontWeight.SemiBold) },
            text = { Text("删除「${key.name}」后，使用该密钥的客户端将立即无法访问网关。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteKey = null
                    scope.launch {
                        runCatching { callerKeys = app.api.removeCallerKey(key.id).keys }
                            .onFailure { errorMsg = it.message ?: "删除密钥失败" }
                    }
                }) { Text("删除", color = c.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteKey = null }) { Text("取消", color = c.muted) }
            },
        )
    }
}

@Composable
private fun EndpointRow(label: String, url: String) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillBadge(label, bg = c.pill, fg = c.fg2, mono = true)
        Spacer(Modifier.width(8.dp))
        Text(
            text = url,
            color = c.fg,
            fontSize = 11.5.sp,
            fontFamily = MagpieMono,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { copyToClipboard(context, label, url, "已复制 $label 地址") },
            modifier = Modifier.size(30.dp),
        ) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun CallerKeyRow(
    item: CallerKeyItem,
    currency: String,
    onToggle: (Boolean) -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(item.name.ifBlank { item.id }, color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                if (item.lan) PillBadge("LAN", bg = c.accentSoft, fg = c.accent)
            }
            if (item.masked.isNotBlank()) {
                Text(item.masked, color = c.faint, fontSize = 11.sp, fontFamily = MagpieMono)
            }
            item.spend?.let { sp ->
                Text(
                    text = "今日 ${formatTokens(sp.today.tokens)} · ${formatCost(sp.today.cost, currency)} | 本月 ${formatCost(sp.month.cost, currency)}",
                    color = c.muted,
                    fontSize = 10.5.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "复制密钥", tint = c.fg2, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除密钥", tint = c.red, modifier = Modifier.size(17.dp))
        }
        Switch(
            checked = !item.off,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = c.accentFg,
                checkedTrackColor = c.accent,
            ),
        )
    }
}
