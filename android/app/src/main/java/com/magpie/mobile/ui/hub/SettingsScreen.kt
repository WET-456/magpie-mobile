package com.magpie.mobile.ui.hub

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.KeepAliveHelper
import com.magpie.mobile.core.MagpieForegroundService
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.core.ThemeMode
import com.magpie.mobile.data.DavSyncView
import com.magpie.mobile.ui.components.GroupedListRow
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/**
 * Orca / T3 Code style minimal grouped Settings hub (100% native, zero WebView):
 * - Core module links (Plugins, Routing, Masking, Gateway/LAN)
 * - Appearance, Hardened Keep-Alive / OEM Auto-Start, Port, Native WebDAV/S3 Sync, Encrypted Backup & Live Logs
 */
@Composable
fun SettingsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onOpenPlugins: () -> Unit,
    onOpenRouting: () -> Unit,
    onOpenMasking: () -> Unit,
    onOpenGateway: () -> Unit,
    onReplayOnboarding: () -> Unit = {},
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val themeMode by app.prefs.themeMode.collectAsState()
    val logs by app.daemon.logs.collectAsState()
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    var portText by remember { mutableStateOf(app.prefs.gatewayPort.toString()) }
    var wakeLock by remember { mutableStateOf(app.prefs.keepWakeLock) }
    var bootStart by remember { mutableStateOf(app.prefs.autoStartOnBoot) }
    var lastBootStatus by remember { mutableStateOf(app.prefs.lastBootStartStatus) }
    var keepAlive by remember { mutableStateOf(KeepAliveHelper.check(context)) }
    var davSync by remember { mutableStateOf(app.uiCache.davSync) }
    var backupPass by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }

    var showSyncSheet by remember { mutableStateOf(false) }
    var showLogsSheet by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                keepAlive = KeepAliveHelper.check(context)
                lastBootStatus = app.prefs.lastBootStartStatus
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L && app.uiCache.davSync != null) {
            davSync = app.uiCache.davSync
        }
    }

    LaunchedEffect(gatewayReady) {
        if (!gatewayReady) return@LaunchedEffect
        if (davSync != null && app.preloader.isFresh()) return@LaunchedEffect
        safeSuspendCatching { app.api.getDavSync() }.onSuccess {
            davSync = it
            app.uiCache.davSync = it
        }
    }

    val bunText = if (BuildConfig.HAS_BUN && status.hasBun) {
        "Bun ${status.bunVersion.ifBlank { "1.5.0" }}"
    } else {
        "Lite 纯 Go"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        ScreenHeader(title = "设置")

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Core tools (Orca-style grouped white rounded list)
            item {
                SectionHeaderText("功能")
                MagpieCard(cornerRadius = 20.dp) {
                    GroupedListRow(
                        title = "反代插件",
                        subtitle = "社区订阅反代与纯 Go 中间件",
                        icon = Icons.Outlined.Extension,
                        trailingText = bunText,
                        onClick = onOpenPlugins,
                    )
                    MagpieCardDivider(indentStart = 50.dp)
                    GroupedListRow(
                        title = "路由与容灾组",
                        subtitle = "实时调度轨迹与多账号切换",
                        icon = Icons.AutoMirrored.Outlined.AltRoute,
                        onClick = onOpenRouting,
                    )
                    MagpieCardDivider(indentStart = 50.dp)
                    GroupedListRow(
                        title = "隐私脱敏",
                        subtitle = "自动遮蔽密钥隐私与实时预览测试",
                        icon = Icons.Outlined.Shield,
                        onClick = onOpenMasking,
                    )
                    MagpieCardDivider(indentStart = 50.dp)
                    GroupedListRow(
                        title = "网关与局域网",
                        subtitle = "接口地址 · 调用方密钥 · 远程看板",
                        icon = Icons.Outlined.Router,
                        trailingText = if (status.isRemote) "远程" else "本机",
                        onClick = onOpenGateway,
                    )
                }
            }

            // Appearance
            item {
                SectionHeaderText("外观")
                MagpieCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SegmentedControl(
                            options = listOf(
                                ThemeMode.SYSTEM to "跟随系统",
                                ThemeMode.LIGHT to "浅色",
                                ThemeMode.DARK to "深色",
                            ),
                            selected = themeMode,
                            onSelect = { mode ->
                                app.prefs.setThemeMode(mode)
                                if (gatewayReady) {
                                    val goTheme = when (mode) {
                                        ThemeMode.SYSTEM -> "system"
                                        ThemeMode.LIGHT -> "light"
                                        ThemeMode.DARK -> "dark"
                                    }
                                    scope.launch {
                                        safeSuspendCatching { app.api.updateSettings(mapOf("theme" to JsonPrimitive(goTheme))) }
                                    }
                                }
                            },
                            compact = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Gateway & Android Keep-alive
            item {
                SectionHeaderText("网关与后台保活")
                MagpieCard(cornerRadius = 20.dp) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = portText,
                                onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("网关端口", fontSize = 12.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    val p = portText.toIntOrNull()
                                    if (p == null || p !in 1024..65535) {
                                        Toast.makeText(context, "端口范围 1024–65535", Toast.LENGTH_SHORT).show()
                                        return@Button
                                    }
                                    scope.launch {
                                        safeSuspendCatching {
                                            if (gatewayReady) app.api.setGatewayPort(p)
                                            app.prefs.gatewayPort = p
                                            MagpieForegroundService.restart(context)
                                        }.onSuccess {
                                            Toast.makeText(context, "已切换到端口 $p 并重启网关", Toast.LENGTH_SHORT).show()
                                        }.onFailure {
                                            Toast.makeText(context, "修改失败: ${it.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                            ) { Text("应用") }
                        }
                    }
                    MagpieCardDivider(indentStart = 16.dp)
                    ToggleRow(
                        title = "保持 CPU + Wi-Fi 唤醒锁",
                        subtitle = "同时锁定 CPU 与低延迟 Wi-Fi，防止切后台或息屏断流",
                        checked = wakeLock,
                        onCheckedChange = {
                            wakeLock = it
                            app.prefs.keepWakeLock = it
                            MagpieForegroundService.start(context)
                        },
                    )
                    MagpieCardDivider(indentStart = 16.dp)
                    ToggleRow(
                        title = "开机自启本机网关",
                        subtitle = if (lastBootStatus.isNotBlank()) {
                            "仅本机模式 · 上次记录：$lastBootStatus"
                        } else {
                            "需同时放行电池优化与下方厂商自启动，Android 14+ 否则可能被系统拦截"
                        },
                        checked = bootStart,
                        onCheckedChange = {
                            bootStart = it
                            app.prefs.autoStartOnBoot = it
                        },
                    )
                    MagpieCardDivider(indentStart = 16.dp)
                    GroupedListRow(
                        title = "忽略电池优化（推荐）",
                        subtitle = "防止切到 dsh-go 等客户端后系统冻结 127.0.0.1 端口",
                        icon = Icons.Outlined.BatteryChargingFull,
                        iconTint = if (keepAlive.batteryOptimizedOut) c.green else c.amber,
                        trailingText = if (keepAlive.batteryOptimizedOut) "已放行" else "未放行",
                        onClick = { KeepAliveHelper.openBatteryExemption(context) },
                    )
                    MagpieCardDivider(indentStart = 50.dp)
                    GroupedListRow(
                        title = "常驻通知权限（防系统冻结）",
                        subtitle = "保持前台通知常驻，提升后台进程存活优先级",
                        icon = Icons.Outlined.NotificationsActive,
                        iconTint = if (keepAlive.notificationsEnabled) c.green else c.amber,
                        trailingText = if (keepAlive.notificationsEnabled) "已开启" else "未开启",
                        onClick = { KeepAliveHelper.openNotificationSettings(context) },
                    )
                    MagpieCardDivider(indentStart = 50.dp)
                    GroupedListRow(
                        title = "厂商自启动与后台权限",
                        subtitle = "小米 / OPPO / vivo / 华为 / 三星锁后台与开机自启直达",
                        icon = Icons.Outlined.RocketLaunch,
                        onClick = { KeepAliveHelper.openOemAutoStartSettings(context) },
                    )
                    MagpieCardDivider(indentStart = 16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { MagpieForegroundService.restart(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("重启网关", fontSize = 12.5.sp)
                        }
                        OutlinedButton(
                            onClick = { MagpieForegroundService.stop(context) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.StopCircle, contentDescription = null, tint = c.red, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("停止网关", color = c.red, fontSize = 12.5.sp)
                        }
                    }
                }
            }

            // Native Sync & Encrypted Backup
            item {
                SectionHeaderText("同步与备份")
                MagpieCard(cornerRadius = 20.dp) {
                    GroupedListRow(
                        title = "云端同步 (WebDAV / S3 / GitHub)",
                        subtitle = davSync?.let {
                            if (it.on) "${it.kind.ifBlank { "已配置" }} · ${it.last.ifBlank { it.url }}" else "未配置"
                        } ?: "未配置",
                        icon = Icons.Outlined.CloudSync,
                        onClick = { showSyncSheet = true },
                    )
                    if (davSync?.on == true) {
                        MagpieCardDivider(indentStart = 50.dp)
                        GroupedListRow(
                            title = if (syncing) "正在同步…" else "立即同步",
                            icon = Icons.Outlined.Sync,
                            showChevron = false,
                            onClick = {
                                if (!gatewayReady || syncing) return@GroupedListRow
                                syncing = true
                                scope.launch {
                                    safeSuspendCatching { app.api.triggerDavSyncNow() }
                                        .onSuccess {
                                            davSync = it
                                            Toast.makeText(context, it.notice.ifBlank { "同步完成" }, Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure { Toast.makeText(context, "同步失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    syncing = false
                                }
                            },
                        )
                    }
                    MagpieCardDivider(indentStart = 16.dp)
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = backupPass,
                            onValueChange = { backupPass = it },
                            placeholder = { Text("备份加密口令（可留空）", fontSize = 12.5.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    safeSuspendCatching { app.api.exportBackup(backupPass) }
                                        .onSuccess { Toast.makeText(context, "已导出：${it.path}", Toast.LENGTH_LONG).show() }
                                        .onFailure { Toast.makeText(context, "导出失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            enabled = gatewayReady,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("导出加密备份 (.magpie)", fontSize = 13.sp)
                        }
                    }
                }
            }

            // Diagnostics
            item {
                SectionHeaderText("诊断")
                MagpieCard(cornerRadius = 20.dp) {
                    GroupedListRow(
                        title = "内核运行日志",
                        subtitle = "App ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR}) · ${logs.size} 行",
                        icon = Icons.Outlined.Terminal,
                        onClick = { showLogsSheet = true },
                    )
                    MagpieCardDivider(indentStart = 50.dp)
                    GroupedListRow(
                        title = "重新查看首次引导",
                        subtitle = "5 页激活介绍与保活权限向导",
                        icon = Icons.Outlined.AutoAwesome,
                        onClick = onReplayOnboarding,
                    )
                }
            }
        }
    }

    if (showSyncSheet) {
        NativeDavSyncSheet(
            current = davSync,
            gatewayReady = gatewayReady,
            onSave = { url, user, password, passphrase, endpoint, region ->
                scope.launch {
                    safeSuspendCatching { app.api.saveDavSync(url, user, password, passphrase, endpoint, region) }
                        .onSuccess {
                            davSync = it
                            showSyncSheet = false
                            Toast.makeText(context, "同步源已保存并开始同步", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { Toast.makeText(context, "保存失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            },
            onDisable = {
                scope.launch {
                    safeSuspendCatching { app.api.disableDavSync() }
                        .onSuccess {
                            davSync = it
                            showSyncSheet = false
                            Toast.makeText(context, "已关闭云端同步", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure { Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                }
            },
            onDismiss = { showSyncSheet = false },
        )
    }

    if (showLogsSheet) {
        LogsModalSheet(
            logs = logs,
            onCopy = { copyToClipboard(context, "Magpie Logs", logs.joinToString("\n"), "已复制日志") },
            onClear = { app.daemon.clearLogs() },
            onDismiss = { showLogsSheet = false },
        )
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.muted, fontSize = 12.sp)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = magpieSwitchColors(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NativeDavSyncSheet(
    current: DavSyncView?,
    gatewayReady: Boolean,
    onSave: (String, String, String, String, String, String) -> Unit,
    onDisable: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var url by remember { mutableStateOf(current?.url.orEmpty()) }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var region by remember { mutableStateOf("") }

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
            Text("配置云端同步源", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text("支持 WebDAV (https://...)、S3 (s3://bucket/prefix) 或 GitHub (github://owner/repo/prefix)。", color = c.muted, fontSize = 12.5.sp)
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("同步地址 URL") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = user,
                onValueChange = { user = it },
                label = { Text("用户名 / Access Key ID（可选）") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("密码 / Secret / GitHub Token") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = passphrase,
                onValueChange = { passphrase = it },
                label = { Text("端到端加密口令") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (url.startsWith("s3://", ignoreCase = true)) {
                OutlinedTextField(
                    value = endpoint,
                    onValueChange = { endpoint = it },
                    label = { Text("S3 Endpoint（如 R2/MinIO，可选）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = region,
                    onValueChange = { region = it },
                    label = { Text("S3 Region（可选，如 auto）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Button(
                onClick = { onSave(url, user, password, passphrase, endpoint, region) },
                enabled = gatewayReady && url.isNotBlank() && passphrase.isNotBlank(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                modifier = Modifier.fillMaxWidth(),
            ) { Text("保存并同步") }
            if (current?.on == true) {
                TextButton(onClick = onDisable, modifier = Modifier.fillMaxWidth()) {
                    Text("关闭云端同步", color = c.red)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LogsModalSheet(
    logs: List<String>,
    onCopy: () -> Unit,
    onClear: () -> Unit,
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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("内核日志", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onClear, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = "清空", tint = c.muted, modifier = Modifier.size(18.dp))
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 420.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.bg)
                    .verticalScroll(rememberScrollState())
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(
                    text = if (logs.isEmpty()) "（暂无输出）" else logs.takeLast(120).joinToString("\n"),
                    color = c.fg2,
                    fontSize = 11.sp,
                    fontFamily = MagpieMono,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}
