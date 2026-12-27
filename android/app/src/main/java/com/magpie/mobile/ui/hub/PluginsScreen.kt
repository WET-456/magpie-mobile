package com.magpie.mobile.ui.hub

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Login
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Upgrade
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch

private enum class PluginTab(val label: String) {
    INSTALLED("已安装"),
    COMMUNITY("社区插件"),
    MIDDLEWARE("中间件"),
}

private fun isDesktopOnlyPlugin(pkg: String): Boolean {
    val l = pkg.lowercase()
    return l.contains("grok-auth") || l.contains("agy-tui") || l.contains("agy-cli") || l == "grok" || l == "agy-tui" || l == "agy-cli"
}

private fun isMiddlewareListing(item: PluginListingItem): Boolean =
    item.`package`.contains("middleware-") || item.kind.equals("middleware", ignoreCase = true)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PluginsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tab by remember { mutableStateOf(PluginTab.INSTALLED) }
    var installed by remember { mutableStateOf<List<PluginEntryItem>>(emptyList()) }
    var listings by remember { mutableStateOf<List<PluginListingItem>>(emptyList()) }
    var bunReady by remember { mutableStateOf(BuildConfig.HAS_BUN && status.hasBun) }
    var bunVersion by remember { mutableStateOf(status.bunVersion) }
    var loading by remember { mutableStateOf(false) }
    var busySpec by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        loading = true
        errorMsg = null
        runCatching { app.api.getPlugins() }
            .onSuccess { resp ->
                installed = resp.plugins
                bunReady = resp.bun
                bunVersion = resp.bunVersion
            }
            .onFailure { errorMsg = it.message ?: "读取插件失败" }
        runCatching { app.api.getPluginListings() }
            .onSuccess { listings = it.listings }
        loading = false
    }

    val middlewareListings = remember(listings) { listings.filter { isMiddlewareListing(it) } }
    val installedPkgs = remember(installed) { installed.map { it.`package`.ifBlank { it.spec } }.toSet() }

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
                Text("插件与反代", color = c.fg, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("社区反代订阅插件 & 纯 Go 中间件", color = c.muted, fontSize = 11.5.sp)
            }
            IconButton(onClick = { refreshTick++ }) {
                if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                else Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Bun runtime banner
            item {
                MagpieCard(backgroundColor = if (bunReady) c.greenSoft else c.amberSoft) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusDot(kind = if (bunReady) DotKind.OK else DotKind.WARN, size = 8.dp)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (bunReady) "Full · Bun ${bunVersion.ifBlank { "1.5.0" }} 就绪（懒加载）" else "Lite · 纯 Go 模式（未内置 Bun）",
                                color = if (bunReady) c.green else c.amber,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (bunReady) "已适配 Android 10+ W^X；仅在启用反代插件时按需启动，空闲自动回收内存。" else "纯 Go 中间件（moejs）与 4 大内置订阅照常可用；安装 Full 版解锁全部社区反代插件。",
                                color = c.fg2,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                            )
                        }
                    }
                }
            }

            item {
                SegmentedControl(
                    options = PluginTab.entries.map { it to it.label },
                    selected = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!errorMsg.isNullOrBlank()) {
                item {
                    MagpieCard(backgroundColor = c.redSoft) {
                        Text(errorMsg.orEmpty(), color = c.red, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            when (tab) {
                PluginTab.INSTALLED -> {
                    if (installed.isEmpty() && !loading) {
                        item {
                            MagpieCard {
                                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("尚未安装插件", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    Spacer(Modifier.height(4.dp))
                                    Text("可切换到「社区插件」或「中间件」一键安装。", color = c.muted, fontSize = 12.sp)
                                }
                            }
                        }
                    } else {
                        items(installed, key = { it.spec }) { p ->
                            val isBusy = busySpec == p.spec
                            MagpieCard {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (p.inMagpieOnly) Icons.Outlined.Bolt else Icons.Outlined.Extension,
                                            contentDescription = null,
                                            tint = if (p.off) c.muted else c.accent,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(p.displayName, color = if (p.off) c.muted else c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "${p.version.ifBlank { "local" }}${if (p.latest.isNotBlank() && p.latest != p.version) " → ${p.latest}" else ""}",
                                                color = c.muted,
                                                fontSize = 11.sp,
                                                fontFamily = MagpieMono,
                                            )
                                        }
                                        Switch(
                                            checked = !p.off,
                                            onCheckedChange = { on ->
                                                scope.launch {
                                                    busySpec = p.spec
                                                    runCatching { app.api.pluginOp("off", p.spec, off = !on) }
                                                        .onSuccess { installed = it.plugins }
                                                        .onFailure { Toast.makeText(context, "操作失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                                    busySpec = null
                                                }
                                            },
                                            enabled = !isBusy,
                                            colors = SwitchDefaults.colors(checkedThumbColor = c.accentFg, checkedTrackColor = c.accent),
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (p.inMagpieOnly) PillBadge("纯 Go · moejs", bg = c.greenSoft, fg = c.green)
                                        else PillBadge("Bun 运行时", bg = c.accentSoft, fg = c.accent)
                                        p.providers.forEach { pid -> PillBadge(pid, mono = true) }
                                    }
                                    if (p.error.isNotBlank()) {
                                        Spacer(Modifier.height(5.dp))
                                        Text(p.error, color = c.red, fontSize = 11.sp, maxLines = 2)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (p.providers.isNotEmpty() && !p.off) {
                                            TextButton(
                                                onClick = {
                                                    scope.launch {
                                                        val pid = p.providers.first()
                                                        runCatching { app.api.startPluginSignIn(pid) }
                                                            .onSuccess { st ->
                                                                if (st.url.isNotBlank()) {
                                                                    runCatching { CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(st.url)) }
                                                                        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(st.url))) } }
                                                                } else if (st.code.isNotBlank()) {
                                                                    Toast.makeText(context, "授权码：${st.code}", Toast.LENGTH_LONG).show()
                                                                } else {
                                                                    Toast.makeText(context, "登录状态：${st.state}", Toast.LENGTH_SHORT).show()
                                                                }
                                                            }
                                                            .onFailure { Toast.makeText(context, "发起登录失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                            ) {
                                                Icon(Icons.AutoMirrored.Outlined.Login, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("登录账号", fontSize = 12.sp)
                                            }
                                        }
                                        TextButton(
                                            onClick = {
                                                scope.launch {
                                                    busySpec = p.spec
                                                    runCatching { app.api.pluginOp("upgrade", p.spec) }
                                                        .onSuccess { installed = it.plugins; Toast.makeText(context, "已检查更新", Toast.LENGTH_SHORT).show() }
                                                        .onFailure { Toast.makeText(context, "更新失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                                    busySpec = null
                                                }
                                            },
                                            enabled = !isBusy,
                                            contentPadding = PaddingValues(horizontal = 8.dp),
                                        ) {
                                            Icon(Icons.Outlined.Upgrade, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text("更新", fontSize = 12.sp)
                                        }
                                        Spacer(Modifier.weight(1f))
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    busySpec = p.spec
                                                    runCatching { app.api.pluginOp("remove", p.spec) }
                                                        .onSuccess { installed = it.plugins }
                                                        .onFailure { Toast.makeText(context, "卸载失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                                    busySpec = null
                                                }
                                            },
                                            enabled = !isBusy,
                                            modifier = Modifier.size(30.dp),
                                        ) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "卸载", tint = c.muted, modifier = Modifier.size(17.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                PluginTab.COMMUNITY -> {
                    items(listings, key = { it.`package` }) { item ->
                        val isMw = isMiddlewareListing(item)
                        val desktopOnly = isDesktopOnlyPlugin(item.`package`)
                        val already = item.`package` in installedPkgs
                        val needsFull = !isMw && !desktopOnly && !bunReady
                        val isBusy = busySpec == item.`package`
                        PluginListingCard(
                            item = item,
                            isMw = isMw,
                            desktopOnly = desktopOnly,
                            already = already,
                            needsFull = needsFull,
                            busy = isBusy,
                            onInstall = {
                                scope.launch {
                                    busySpec = item.`package`
                                    runCatching { app.api.pluginOp("add", item.`package`) }
                                        .onSuccess {
                                            installed = it.plugins
                                            Toast.makeText(context, "已安装 ${item.name.ifBlank { item.`package` }}", Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure { Toast.makeText(context, "安装失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    busySpec = null
                                }
                            },
                        )
                    }
                }

                PluginTab.MIDDLEWARE -> {
                    items(middlewareListings, key = { it.`package` }) { item ->
                        val already = item.`package` in installedPkgs
                        val isBusy = busySpec == item.`package`
                        PluginListingCard(
                            item = item,
                            isMw = true,
                            desktopOnly = false,
                            already = already,
                            needsFull = false,
                            busy = isBusy,
                            onInstall = {
                                scope.launch {
                                    busySpec = item.`package`
                                    runCatching { app.api.pluginOp("add", item.`package`) }
                                        .onSuccess {
                                            installed = it.plugins
                                            Toast.makeText(context, "已安装中间件 ${item.name}", Toast.LENGTH_SHORT).show()
                                        }
                                        .onFailure { Toast.makeText(context, "安装失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                    busySpec = null
                                }
                            },
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginListingCard(
    item: PluginListingItem,
    isMw: Boolean,
    desktopOnly: Boolean,
    already: Boolean,
    needsFull: Boolean,
    busy: Boolean,
    onInstall: () -> Unit,
) {
    val c = MagpieTheme.colors
    MagpieCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.name.ifBlank { item.`package` }, color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(item.`package`, color = c.muted, fontSize = 10.5.sp, fontFamily = MagpieMono, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                when {
                    already -> PillBadge("已安装", bg = c.greenSoft, fg = c.green)
                    desktopOnly -> PillBadge("仅电脑端", bg = c.pill, fg = c.muted)
                    needsFull -> PillBadge("需 Full 版", bg = c.amberSoft, fg = c.amber)
                    else -> Button(
                        onClick = onInstall,
                        enabled = !busy,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                        modifier = Modifier.height(30.dp),
                    ) {
                        if (busy) CircularProgressIndicator(strokeWidth = 2.dp, color = c.accentFg, modifier = Modifier.size(12.dp))
                        else Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("安装", fontSize = 11.5.sp)
                    }
                }
            }
            val desc = item.summaryFor("zh")
            if (desc.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(desc, color = c.fg2, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isMw) PillBadge("纯 Go · Full/Lite 通用", bg = c.greenSoft, fg = c.green)
                else if (desktopOnly) PillBadge("依赖桌面 CLI", bg = c.pill, fg = c.muted)
                else PillBadge("反代插件 · 懒加载 Bun", bg = c.accentSoft, fg = c.accent)
                item.npm?.version?.takeIf { it.isNotBlank() }?.let { PillBadge("v$it", mono = true) }
            }
        }
    }
}
