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
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.data.LibrarySummary
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme

@Composable
fun LibraryScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: () -> Unit,
    onOpenConsole: (String) -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current

    var summary by remember { mutableStateOf<LibrarySummary?>(null) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        loading = true
        errorMsg = null
        runCatching { app.api.getLibrarySummary() }
            .onSuccess { summary = it }
            .onFailure { errorMsg = it.message ?: "读取能力库失败" }
        loading = false
    }

    val pullCommand = remember(status.gatewayUrl) {
        val base = status.gatewayUrl.trimEnd('/')
        "export MAGPIE_KEY=<你的网关密钥>\ncurl -fsSL -H \"Authorization: Bearer \$MAGPIE_KEY\" $base/v1/magpie/skills/pull.sh | sh"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .padding(horizontal = 16.dp),
    ) {
        // Sub-screen back bar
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
            Text("能力库", color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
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

            val s = summary ?: LibrarySummary()

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LibraryStatCard(
                            icon = Icons.Outlined.Description,
                            title = "指令",
                            subtitle = "Instructions",
                            count = s.instructionsCount,
                            tint = c.accent,
                            modifier = Modifier.weight(1f),
                        )
                        LibraryStatCard(
                            icon = Icons.Outlined.Hub,
                            title = "MCP 服务器",
                            subtitle = if (s.routerOn) "Router 已开启" else "Router 关闭",
                            count = s.mcpCount,
                            tint = if (s.routerOn) c.green else c.muted,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LibraryStatCard(
                            icon = Icons.Outlined.Extension,
                            title = "技能",
                            subtitle = if (s.skillRouterOn) "Skill Router 已开启" else "Skills",
                            count = s.skillsCount,
                            tint = c.amber,
                            modifier = Modifier.weight(1f),
                        )
                        LibraryStatCard(
                            icon = Icons.Outlined.Memory,
                            title = "共享记忆",
                            subtitle = "Memory",
                            count = s.memoryCount,
                            tint = c.green,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            item {
                MagpieCard(onClick = { onOpenConsole("artifacts") }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.accentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.accent, modifier = Modifier.size(19.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Artifacts 制品", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text("跨对话保留的代码、文档与可视化预览", color = c.muted, fontSize = 11.5.sp)
                        }
                        PillBadge(
                            text = "${s.artifactsCount}",
                            bg = c.pill,
                            fg = c.fg,
                            mono = true,
                        )
                    }
                }
            }

            // Termux / remote pull.sh card
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Terminal, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Text("Termux / 远程拉取技能 (pull.sh)", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = "在 Termux 或远程电脑运行以下命令，将能力库里的技能同步到 ~/.agents/skills。请先在「网关与局域网」创建调用方密钥替换 MAGPIE_KEY。",
                            color = c.muted,
                            fontSize = 12.sp,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.card2)
                                .border(0.8.dp, c.line2, RoundedCornerShape(10.dp))
                                .padding(10.dp),
                        ) {
                            Text(
                                text = pullCommand,
                                color = c.fg2,
                                fontSize = 11.sp,
                                fontFamily = MagpieMono,
                                lineHeight = 16.sp,
                            )
                        }
                        OutlinedButton(
                            onClick = { copyToClipboard(context, "pull.sh", pullCommand, "已复制 pull.sh 命令") },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("复制同步命令")
                        }
                    }
                }
            }

            // One-tap jumps into Web Console
            item {
                MagpieCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("完整编辑器", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("指令编排、MCP 服务配置、技能导入与记忆编辑在完整 Web 控制台中提供。", color = c.muted, fontSize = 12.sp)
                        Button(
                            onClick = { onOpenConsole("library") },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.accentFg),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("打开能力库（Web 控制台）", fontWeight = FontWeight.SemiBold)
                        }
                        MagpieCardDivider()
                        OutlinedButton(
                            onClick = { onOpenConsole("artifacts") },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("打开 Artifacts（Web 控制台）")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryStatCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    count: Int,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    MagpieCard(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                }
                Text(title, color = c.fg2, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = count.toString(),
                color = c.fg,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(subtitle, color = c.faint, fontSize = 11.sp)
        }
    }
}
