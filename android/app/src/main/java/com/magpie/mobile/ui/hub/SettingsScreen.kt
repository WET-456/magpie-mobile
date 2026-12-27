package com.magpie.mobile.ui.hub

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.MagpieForegroundService
import com.magpie.mobile.core.ThemeMode
import com.magpie.mobile.data.DavSyncView
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

@Composable
fun SettingsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: () -> Unit,
    onOpenConsole: (String) -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val themeMode by app.prefs.themeMode.collectAsState()
    val lang by app.prefs.language.collectAsState()
    val logs by app.daemon.logs.collectAsState()

    var portText by remember { mutableStateOf(app.prefs.gatewayPort.toString()) }
    var wakeLock by remember { mutableStateOf(app.prefs.keepWakeLock) }
    var bootStart by remember { mutableStateOf(app.prefs.autoStartOnBoot) }
    var davSync by remember { mutableStateOf<DavSyncView?>(null) }
    var backupPass by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady) {
        if (!gatewayReady) return@LaunchedEffect
        runCatching { app.api.getDavSync() }.onSuccess { davSync = it }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("设置与诊断", color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("外观 · 保活 · 同步备份 · 内核日志", color = c.muted, fontSize = 11.5.sp)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Appearance
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("外观与语言", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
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
                                        runCatching { app.api.updateSettings(mapOf("theme" to JsonPrimitive(goTheme))) }
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SegmentedControl(
                            options = listOf("zh" to "简体中文", "en" to "English"),
                            selected = lang,
                            onSelect = { l ->
                                app.prefs.setLanguage(l)
                                if (gatewayReady) {
                                    scope.launch { runCatching { app.api.updateSettings(mapOf("lang" to JsonPrimitive(l))) } }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // Gateway port
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("网关端口", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = portText,
                                onValueChange = { portText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("本地端口", fontSize = 12.sp) },
                                singleLine = true,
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
                                        runCatching {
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
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                            ) {
                                Text("应用")
                            }
                        }
                    }
                }
            }

            // Android Keep-alive & lifecycle
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Android 保活与后台", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("保持 WakeLock 唤醒锁", color = c.fg, fontSize = 13.sp)
                                Text("避免息屏后系统休眠中断流式对话", color = c.muted, fontSize = 11.sp)
                            }
                            Switch(
                                checked = wakeLock,
                                onCheckedChange = {
                                    wakeLock = it
                                    app.prefs.keepWakeLock = it
                                    MagpieForegroundService.start(context)
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = c.accentFg, checkedTrackColor = c.accent),
                            )
                        }
                        MagpieCardDivider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("开机自动启动网关", color = c.fg, fontSize = 13.sp)
                                Text("仅在本机模式下生效", color = c.muted, fontSize = 11.sp)
                            }
                            Switch(
                                checked = bootStart,
                                onCheckedChange = {
                                    bootStart = it
                                    app.prefs.autoStartOnBoot = it
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = c.accentFg, checkedTrackColor = c.accent),
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                        data = Uri.parse("package:${context.packageName}")
                                    }
                                    context.startActivity(i)
                                }.onFailure {
                                    runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(0.8.dp, c.line),
                        ) {
                            Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("忽略电池优化（推荐）", fontSize = 12.5.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { MagpieForegroundService.restart(context) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(0.8.dp, c.line),
                            ) {
                                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("重启网关", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { MagpieForegroundService.stop(context) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(0.8.dp, c.red.copy(alpha = 0.4f)),
                            ) {
                                Icon(Icons.Outlined.StopCircle, contentDescription = null, tint = c.red, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("停止网关", color = c.red, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // Sync & Backup
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.CloudSync, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("同步与加密备份", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            PillBadge(if (davSync?.on == true) "已开启" else "未配置", bg = if (davSync?.on == true) c.greenSoft else c.pill, fg = if (davSync?.on == true) c.green else c.muted)
                        }
                        davSync?.let { ds ->
                            if (ds.kind.isNotBlank() || ds.url.isNotBlank()) {
                                Text("${ds.kind} · ${ds.url}", color = c.muted, fontSize = 11.sp, fontFamily = MagpieMono)
                            }
                            if (ds.last.isNotBlank()) {
                                Text("上次同步：${ds.last}", color = c.muted, fontSize = 11.sp)
                            }
                            if (ds.error.isNotBlank()) {
                                Text(ds.error, color = c.red, fontSize = 11.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    syncing = true
                                    scope.launch {
                                        runCatching { app.api.triggerDavSyncNow() }
                                            .onSuccess {
                                                davSync = it
                                                Toast.makeText(context, it.notice.ifBlank { "同步完成" }, Toast.LENGTH_SHORT).show()
                                            }
                                            .onFailure { Toast.makeText(context, "同步失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                        syncing = false
                                    }
                                },
                                enabled = gatewayReady && !syncing,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                            ) {
                                Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("立即同步", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { onOpenConsole("settings") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(0.8.dp, c.line),
                            ) {
                                Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("配置同步源", fontSize = 12.sp)
                            }
                        }
                        OutlinedTextField(
                            value = backupPass,
                            onValueChange = { backupPass = it },
                            placeholder = { Text("备份加密口令（可留空）", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    runCatching { app.api.exportBackup(backupPass) }
                                        .onSuccess { Toast.makeText(context, "已导出：${it.path}", Toast.LENGTH_LONG).show() }
                                        .onFailure { Toast.makeText(context, "导出失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            enabled = gatewayReady,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(0.8.dp, c.line),
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("导出加密备份 (.magpie)", fontSize = 12.sp)
                        }
                    }
                }
            }

            // Diagnostics & Live logs
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("运行日志与诊断", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = { copyToClipboard(context, "Magpie Logs", logs.joinToString("\n"), "已复制日志") },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "复制日志", tint = c.fg2, modifier = Modifier.size(16.dp))
                            }
                            IconButton(
                                onClick = { app.daemon.clearLogs() },
                                modifier = Modifier.size(30.dp),
                            ) {
                                Icon(Icons.Outlined.DeleteSweep, contentDescription = "清空", tint = c.muted, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            text = "App ${BuildConfig.VERSION_NAME} (${BuildConfig.FLAVOR}) · Bun ${if (BuildConfig.HAS_BUN && status.hasBun) "已内置" else "未启用"}",
                            color = c.muted,
                            fontSize = 11.sp,
                            fontFamily = MagpieMono,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 260.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.bg)
                                .border(0.5.dp, c.line2, RoundedCornerShape(8.dp))
                                .horizontalScroll(rememberScrollState())
                                .padding(10.dp),
                        ) {
                            Text(
                                text = if (logs.isEmpty()) "（暂无输出）" else logs.takeLast(80).joinToString("\n"),
                                color = c.fg2,
                                fontSize = 10.5.sp,
                                fontFamily = MagpieMono,
                                lineHeight = 14.sp,
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}
