package com.magpie.mobile.ui.hub

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.LibrarySummary
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.theme.MagpieTheme

@Composable
fun HubScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onOpenConsole: (String) -> Unit,
    onOpenQr: () -> Unit,
    initialSection: String = "menu",
    onSectionConsumed: () -> Unit = {},
) {
    val c = MagpieTheme.colors
    var section by remember { mutableStateOf(initialSection) }
    var libSummary by remember { mutableStateOf<LibrarySummary?>(null) }

    LaunchedEffect(initialSection) {
        if (initialSection != "menu") {
            section = initialSection
            onSectionConsumed()
        }
    }

    LaunchedEffect(status.phase, section) {
        if (section == "menu" && status.phase == DaemonPhase.RUNNING) {
            runCatching { app.api.getLibrarySummary() }.onSuccess { libSummary = it }
        }
    }

    if (section != "menu") {
        BackHandler { section = "menu" }
    }

    when (section) {
        "plugins" -> PluginsScreen(app = app, status = status, onBack = { section = "menu" })
        "gateway" -> GatewayLanScreen(app = app, status = status, onBack = { section = "menu" }, onOpenQr = onOpenQr)
        "library" -> LibraryScreen(app = app, status = status, onBack = { section = "menu" }, onOpenConsole = onOpenConsole)
        "settings" -> SettingsScreen(app = app, status = status, onBack = { section = "menu" }, onOpenConsole = onOpenConsole)
        else -> {
            val bunBadge = if (BuildConfig.HAS_BUN && status.hasBun) {
                "Bun ${status.bunVersion.ifBlank { "1.5.0" }}" to (c.greenSoft to c.green)
            } else {
                "Lite 纯 Go" to (c.amberSoft to c.amber)
            }
            val libCountText = libSummary?.let {
                "MCP ${it.mcpCount} · 技能 ${it.skillsCount}"
            } ?: ""

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.bg),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Column {
                        Text(
                            text = "更多",
                            color = c.fg,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.3).sp,
                        )
                        Text(
                            text = "插件生态、局域网共享、能力库与系统诊断",
                            color = c.muted,
                            fontSize = 12.sp,
                        )
                    }
                }

                item {
                    MagpieCard {
                        HubRow(
                            icon = Icons.Outlined.Extension,
                            title = "插件与反代",
                            subtitle = "社区订阅反代插件与纯 Go 中间件",
                            badge = bunBadge.first,
                            badgeBg = bunBadge.second.first,
                            badgeFg = bunBadge.second.second,
                            onClick = { section = "plugins" },
                        )
                        MagpieCardDivider()
                        HubRow(
                            icon = Icons.Outlined.Router,
                            title = "网关、密钥与局域网",
                            subtitle = "Caller Keys · 局域网共享 · 远程看板模式",
                            badge = if (status.isRemote) "远程" else "本机",
                            onClick = { section = "gateway" },
                        )
                        MagpieCardDivider()
                        HubRow(
                            icon = Icons.Outlined.FolderOpen,
                            title = "资源库与记忆",
                            subtitle = "指令 · MCP Router · 技能 · Memory · Artifacts",
                            badge = libCountText,
                            onClick = { section = "library" },
                        )
                        MagpieCardDivider()
                        HubRow(
                            icon = Icons.Outlined.Settings,
                            title = "设置与诊断",
                            subtitle = "主题 · 端口 · 保活 · WebDAV/S3 同步 · 日志",
                            onClick = { section = "settings" },
                        )
                    }
                }

                item {
                    MagpieCard {
                        HubRow(
                            icon = Icons.Outlined.OpenInBrowser,
                            title = "打开完整 Web 控制台",
                            subtitle = "同主题内嵌全部 ~260 个桌面功能与第三方插件页",
                            badge = "100% 功能",
                            badgeBg = c.accentSoft,
                            badgeFg = c.accent,
                            onClick = { onOpenConsole("") },
                        )
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }
}

@Composable
private fun HubRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String = "",
    badgeBg: Color = MagpieTheme.colors.pill,
    badgeFg: Color = MagpieTheme.colors.fg2,
    onClick: () -> Unit,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = c.fg2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.muted, fontSize = 11.5.sp)
        }
        if (badge.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            PillBadge(badge, bg = badgeBg, fg = badgeFg)
        }
        Spacer(Modifier.width(4.dp))
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(18.dp))
    }
}
