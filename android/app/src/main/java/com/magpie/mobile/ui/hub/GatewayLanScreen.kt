package com.magpie.mobile.ui.hub

import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.magpie.mobile.core.MagpiePeerLink
import com.magpie.mobile.core.RunMode
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.CallerKeyItem
import com.magpie.mobile.data.ProviderItem
import kotlinx.coroutines.CancellationException
import com.magpie.mobile.data.SettingsSummary
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.QrCodeDialog
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.components.formatCost
import com.magpie.mobile.ui.components.formatTokens
import com.magpie.mobile.ui.components.magpieSwitchColors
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
    var settings by remember { mutableStateOf(app.uiCache.settingsSummary) }
    var callerKeys by remember { mutableStateOf(app.uiCache.callerKeys) }
    var remotePeers by remember {
        mutableStateOf(app.uiCache.providers.filter { it.preset == MagpiePeerLink.REMOTE_MAGPIE_PRESET })
    }
    var lanWebAccess by remember { mutableStateOf(app.prefs.lanWebAccess) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var busyLan by remember { mutableStateOf(false) }
    var busyPeer by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var showAddKeyDialog by remember { mutableStateOf(false) }
    var newKeyName by remember { mutableStateOf("") }
    var mintedSecret by remember { mutableStateOf<String?>(null) }
    var confirmDeleteKey by remember { mutableStateOf<CallerKeyItem?>(null) }
    var showConnectPeerDialog by remember { mutableStateOf(false) }
    var peerShareBundle by remember { mutableStateOf<Triple<String, String, String>?>(null) } // (peerLink, lanUrl, key)
    var confirmRemovePeer by remember { mutableStateOf<ProviderItem?>(null) }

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
    val preloadVersion by app.preloader.preloadVersion.collectAsState()
    val baseUrl = status.gatewayUrl.trimEnd('/')

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L) {
            app.uiCache.settingsSummary?.let { settings = it }
            if (app.uiCache.callerKeys.isNotEmpty()) callerKeys = app.uiCache.callerKeys
            remotePeers = app.uiCache.providers.filter { it.preset == MagpiePeerLink.REMOTE_MAGPIE_PRESET }
        }
    }

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        if (refreshTick == 0 && settings != null && app.preloader.isFresh()) return@LaunchedEffect
        loading = true
        errorMsg = null
        try {
            settings = app.api.getSettings().also { app.uiCache.settingsSummary = it }
            callerKeys = app.api.getCallerKeys().keys.also { app.uiCache.callerKeys = it }
            safeSuspendCatching { app.api.getProviders() }.onSuccess { resp ->
                app.catalogSync.applyProvidersSnapshot(resp)
                remotePeers = resp.providers.filter { it.preset == MagpiePeerLink.REMOTE_MAGPIE_PRESET }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errorMsg = e.message ?: "加载网关配置失败"
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        ScreenHeader(
            title = "网关与局域网",
            leading = {
                IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
                }
            },
            actions = {
                IconButton(onClick = { refreshTick++ }, enabled = gatewayReady && !loading, modifier = Modifier.size(38.dp)) {
                    if (loading) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = c.accent)
                    else Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(20.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        ) {
            errorMsg?.let { err ->
                item {
                    MagpieCard(backgroundColor = c.redSoft, cornerRadius = 16.dp) {
                        Text(err, color = c.red, fontSize = 12.5.sp, modifier = Modifier.padding(14.dp))
                    }
                }
            }

            item {
                MagpieCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Router, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Text("活跃接口", color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            if (status.isRemote) PillBadge("远程看板", bg = c.accentSoft, fg = c.accent)
                        }
                        Spacer(Modifier.height(2.dp))
                        EndpointRow("OpenAI", "$baseUrl/v1")
                        MagpieCardDivider()
                        EndpointRow("Anthropic", baseUrl)
                        MagpieCardDivider()
                        EndpointRow("Gemini", "$baseUrl/v1beta")
                        MagpieCardDivider()
                        EndpointRow("MCP", "$baseUrl/mcp/magpie/hub")
                    }
                }
            }

            item {
                val lanOn = settings?.lan == true
                val lanURLs = settings?.lanURLs.orEmpty()
                val lanWebLinks = remember(lanURLs, lanWebAccess, status.webPort, status.webKey) {
                    if (!lanWebAccess || status.isRemote) emptyList()
                    else MagpiePeerLink.peerWebControlUrls(lanURLs, status.webPort, status.webKey)
                }
                MagpieCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Wifi, contentDescription = null, tint = if (lanOn) c.green else c.muted, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("局域网共享", color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (status.isRemote) "请在远端设备控制" else "允许同局域网的电脑或其他手机调用本机网关",
                                    color = c.muted,
                                    fontSize = 12.sp,
                                )
                            }
                            Switch(
                                checked = lanOn,
                                onCheckedChange = { on ->
                                    busyLan = true
                                    scope.launch {
                                        safeSuspendCatching {
                                            val updated = app.api.setLanSharing(on)
                                            settings = updated
                                            app.uiCache.settingsSummary = updated
                                            callerKeys = app.api.getCallerKeys().keys.also { app.uiCache.callerKeys = it }
                                        }.onFailure { errorMsg = it.message ?: "切换局域网共享失败" }
                                        busyLan = false
                                    }
                                },
                                enabled = gatewayReady && !status.isRemote && !busyLan,
                                colors = magpieSwitchColors(),
                            )
                        }
                        if (!status.isRemote) {
                            MagpieCardDivider()
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("允许远程控制本机看板 (:${status.webPort})", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        text = "开启后电脑或其他手机可通过带密钥的链接管理本机 Magpie",
                                        color = c.muted,
                                        fontSize = 11.5.sp,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Switch(
                                    checked = lanWebAccess,
                                    onCheckedChange = { on ->
                                        lanWebAccess = on
                                        app.prefs.lanWebAccess = on
                                        MagpieForegroundService.restart(context)
                                        Toast.makeText(
                                            context,
                                            if (on) "已允许局域网远程看板，正在重启核心…" else "已收回远程看板为仅本机访问，正在重启核心…",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    },
                                    enabled = gatewayReady && !busyLan,
                                    colors = magpieSwitchColors(),
                                )
                            }
                        }
                        if (lanURLs.isNotEmpty()) {
                            MagpieCardDivider()
                            lanURLs.forEach { url -> EndpointRow("LAN 网关", url) }
                        }
                        if (lanWebLinks.isNotEmpty()) {
                            MagpieCardDivider()
                            lanWebLinks.forEach { link -> EndpointRow("远程看板", link) }
                        }
                        OutlinedButton(
                            onClick = onOpenQr,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("展示网关二维码")
                        }
                    }
                }
            }

            // Multi-device Magpie-to-Magpie interconnection (Phone ↔ PC and Phone ↔ Phone!)
            item {
                MagpieCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Devices, contentDescription = null, tint = c.accent, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("多端互通（电脑 / 手机）", color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "通过 Remote Magpie 协议双向共享模型、路由组与配额，自动防环",
                                    color = c.muted,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }

                        if (remotePeers.isNotEmpty()) {
                            MagpieCardDivider()
                            remotePeers.forEachIndexed { idx, peer ->
                                if (idx > 0) MagpieCardDivider()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(peer.label, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            PillBadge(
                                                text = if (peer.off) "已停用" else "${peer.exposed} 模型",
                                                bg = if (peer.off) c.pill else c.greenSoft,
                                                fg = if (peer.off) c.muted else c.green,
                                            )
                                        }
                                        val peerAddr = peer.chat.ifBlank { peer.host }
                                        if (peerAddr.isNotBlank()) {
                                            Text(peerAddr, color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    IconButton(
                                        onClick = { confirmRemovePeer = peer },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "断开", tint = c.red, modifier = Modifier.size(17.dp))
                                    }
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Button(
                                onClick = { showConnectPeerDialog = true },
                                enabled = gatewayReady && !busyPeer,
                                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("连接电脑/手机", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (!status.isRemote) {
                                OutlinedButton(
                                    onClick = {
                                        busyPeer = true
                                        scope.launch {
                                            safeSuspendCatching {
                                                var curSettings = settings
                                                if (curSettings?.lan != true) {
                                                    curSettings = app.api.setLanSharing(true)
                                                    settings = curSettings
                                                    app.uiCache.settingsSummary = curSettings
                                                }
                                                val keysResp = app.api.getCallerKeys()
                                                callerKeys = keysResp.keys.also { app.uiCache.callerKeys = it }
                                                val lanKey = keysResp.keys.firstOrNull { it.lan && !it.off }
                                                    ?: keysResp.keys.firstOrNull { !it.off }
                                                val secret = if (lanKey != null) {
                                                    app.api.copyCallerKey(lanKey.id)
                                                } else {
                                                    val created = app.api.addCallerKey("peer-magpie")
                                                    callerKeys = created.keys.also { app.uiCache.callerKeys = it }
                                                    created.secret
                                                }
                                                val lanUrl = curSettings?.lanURLs.orEmpty().firstOrNull()
                                                    ?: curSettings?.publicURL?.takeIf { it.isNotBlank() }
                                                    ?: baseUrl
                                                val devName = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Magpie-Phone"
                                                val peerLink = MagpiePeerLink.buildPeerLink(lanUrl, secret, devName)
                                                Triple(peerLink, lanUrl, secret)
                                            }.onSuccess { bundle ->
                                                peerShareBundle = bundle
                                                copyToClipboard(context, "Magpie Peer Link", bundle.first, "已复制本机互通口令（可发给另一台手机或电脑）")
                                            }.onFailure { err ->
                                                errorMsg = err.message ?: "生成互通口令失败"
                                            }
                                            busyPeer = false
                                        }
                                    },
                                    enabled = gatewayReady && !busyPeer,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (busyPeer) {
                                        CircularProgressIndicator(strokeWidth = 1.6.dp, modifier = Modifier.size(14.dp))
                                    } else {
                                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                    }
                                    Spacer(Modifier.width(4.dp))
                                    Text("分享给其他设备", fontSize = 12.5.sp)
                                }
                            }
                        }
                    }
                }
            }

            item {
                val currency = settings?.currency ?: "usd"
                MagpieCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Key, contentDescription = null, tint = c.amber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("调用方密钥", color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(
                                onClick = {
                                    newKeyName = ""
                                    showAddKeyDialog = true
                                },
                                enabled = gatewayReady,
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("新建", fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (callerKeys.isEmpty()) {
                            Text("暂无调用方密钥", color = c.muted, fontSize = 12.5.sp)
                        } else {
                            callerKeys.forEachIndexed { idx, item ->
                                if (idx > 0) MagpieCardDivider()
                                CallerKeyRow(
                                    item = item,
                                    currency = currency,
                                    onToggle = { on ->
                                        scope.launch {
                                            safeSuspendCatching { callerKeys = app.api.toggleCallerKey(item.id, on).keys }
                                                .onFailure { errorMsg = it.message }
                                        }
                                    },
                                    onCopy = {
                                        scope.launch {
                                            safeSuspendCatching {
                                                val secret = app.api.copyCallerKey(item.id)
                                                if (secret.isNotBlank()) copyToClipboard(context, item.name, secret, "已复制密钥 ${item.name}")
                                            }.onFailure { errorMsg = it.message }
                                        }
                                    },
                                    onDelete = { confirmDeleteKey = item },
                                )
                            }
                        }
                    }
                }
            }

            item {
                MagpieCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Link, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Text("运行模式", color = c.fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        SegmentedControl(
                            options = listOf(RunMode.LOCAL to "本机运行", RunMode.REMOTE to "远程看板 (电脑/手机)"),
                            selected = selectedMode,
                            onSelect = { selectedMode = it },
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (selectedMode == RunMode.LOCAL) {
                            Text("在手机本地运行 Go 网关（${app.daemon.localGatewayUrl()}），离线可用；如需调用电脑或其他手机的模型，请使用上方「多端互通」。", color = c.muted, fontSize = 12.sp, lineHeight = 17.sp)
                            if (runMode != RunMode.LOCAL) {
                                Button(
                                    onClick = {
                                        app.prefs.setRunMode(RunMode.LOCAL)
                                        app.api.resetRemoteSession()
                                        MagpieForegroundService.start(context)
                                        app.daemon.startIfNeeded()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("切回本机模式") }
                            }
                        } else {
                            Text("将本 App 变为远端电脑或另一台手机 Magpie 的完整控制看板（不启动本机网关）。", color = c.muted, fontSize = 12.sp, lineHeight = 17.sp)
                            OutlinedTextField(
                                value = remoteLinkInput,
                                onValueChange = { remoteLinkInput = it },
                                placeholder = { Text("http://192.168.1.10:3430/?k=...", color = c.faint, fontSize = 12.sp) },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = MagpieMono, fontSize = 12.sp, color = c.fg),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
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
                                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("连接远程实例") }
                        }
                    }
                }
            }
        }
    }

    if (showAddKeyDialog) {
        AlertDialog(
            onDismissRequest = { showAddKeyDialog = false },
            containerColor = c.sheet,
            title = { Text("新建调用方密钥", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = newKeyName,
                    onValueChange = { newKeyName = it },
                    label = { Text("名称（如 rikkahub / laptop）") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = newKeyName.trim().ifBlank { "mobile-key" }
                        showAddKeyDialog = false
                        scope.launch {
                            safeSuspendCatching {
                                val resp = app.api.addCallerKey(name)
                                callerKeys = resp.keys
                                if (resp.secret.isNotBlank()) mintedSecret = resp.secret
                            }.onFailure { errorMsg = it.message }
                        }
                    },
                ) { Text("创建", color = c.accent, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { showAddKeyDialog = false }) { Text("取消", color = c.muted) } },
        )
    }

    mintedSecret?.let { secret ->
        AlertDialog(
            onDismissRequest = { mintedSecret = null },
            containerColor = c.sheet,
            title = { Text("密钥已创建", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.card2)
                        .padding(12.dp),
                ) {
                    Text(secret, fontFamily = MagpieMono, fontSize = 12.sp, color = c.fg)
                }
            },
            confirmButton = {
                TextButton(onClick = { copyToClipboard(context, "Caller Key", secret, "已复制新密钥") }) {
                    Text("复制密钥", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = { TextButton(onClick = { mintedSecret = null }) { Text("关闭", color = c.muted) } },
        )
    }

    confirmDeleteKey?.let { key ->
        AlertDialog(
            onDismissRequest = { confirmDeleteKey = null },
            containerColor = c.sheet,
            title = { Text("删除密钥", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = { Text("确定删除「${key.name}」？", color = c.fg2) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteKey = null
                    scope.launch {
                        safeSuspendCatching { callerKeys = app.api.removeCallerKey(key.id).keys }
                            .onFailure { errorMsg = it.message }
                    }
                }) { Text("删除", color = c.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteKey = null }) { Text("取消", color = c.muted) } },
        )
    }

    if (showConnectPeerDialog) {
        ConnectPeerMagpieDialog(
            busy = busyPeer,
            onConnect = { payload ->
                busyPeer = true
                scope.launch {
                    safeSuspendCatching { app.catalogSync.runProviderMutation { app.api.saveProvider(payload) } }
                        .onSuccess { resp ->
                            remotePeers = resp.providers.filter { it.preset == MagpiePeerLink.REMOTE_MAGPIE_PRESET }
                            showConnectPeerDialog = false
                            Toast.makeText(context, "已连接对方 Magpie 并同步模型", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { err ->
                            errorMsg = err.message ?: "连接对方 Magpie 失败"
                            Toast.makeText(context, "连接失败：${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    busyPeer = false
                }
            },
            onDismiss = { if (!busyPeer) showConnectPeerDialog = false },
        )
    }

    peerShareBundle?.let { (peerLink, lanUrl, secret) ->
        QrCodeDialog(
            title = "多端互通凭证",
            payload = peerLink,
            subtitle = "另一台手机：在「网关与局域网 → 连接电脑/手机」一键粘贴口令\n电脑 Magpie：添加 Remote magpie\n地址：$lanUrl\n密钥：$secret",
            filePrefix = "magpie_peer",
            onDismiss = { peerShareBundle = null },
        )
    }

    confirmRemovePeer?.let { peer ->
        AlertDialog(
            onDismissRequest = { confirmRemovePeer = null },
            containerColor = c.sheet,
            title = { Text("断开远程 Magpie", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = { Text("确定断开与「${peer.label}」的模型互通？", color = c.fg2) },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemovePeer = null
                    scope.launch {
                        safeSuspendCatching { app.catalogSync.runProviderMutation { app.api.deleteProvider(peer.id) } }
                            .onSuccess { resp ->
                                remotePeers = resp.providers.filter { it.preset == MagpiePeerLink.REMOTE_MAGPIE_PRESET }
                                Toast.makeText(context, "已断开 ${peer.label}", Toast.LENGTH_SHORT).show()
                            }
                            .onFailure { errorMsg = it.message }
                    }
                }) { Text("断开", color = c.red, fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = { TextButton(onClick = { confirmRemovePeer = null }) { Text("取消", color = c.muted) } },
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
            fontSize = 12.sp,
            fontFamily = MagpieMono,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(
            onClick = { copyToClipboard(context, label, url, "已复制 $label 地址") },
            modifier = Modifier.size(32.dp),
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
                Text(item.name.ifBlank { item.id }, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                if (item.lan) PillBadge("LAN", bg = c.accentSoft, fg = c.accent)
            }
            if (item.masked.isNotBlank()) {
                Text(item.masked, color = c.faint, fontSize = 11.sp, fontFamily = MagpieMono)
            }
            item.spend?.let { sp ->
                Text(
                    text = "今日 ${formatTokens(sp.today.tokens)} · ${formatCost(sp.today.cost, currency)}",
                    color = c.muted,
                    fontSize = 11.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }
        IconButton(onClick = onCopy, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.DeleteOutline, contentDescription = "删除", tint = c.red, modifier = Modifier.size(17.dp))
        }
        Switch(
            checked = !item.off,
            onCheckedChange = onToggle,
            colors = magpieSwitchColors(),
        )
    }
}
