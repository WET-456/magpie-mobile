package com.magpie.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.ui.agents.AgentsScreen
import com.magpie.mobile.ui.components.QrCodeDialog
import com.magpie.mobile.ui.components.TopStatusBar
import com.magpie.mobile.ui.console.WebConsoleScreen
import com.magpie.mobile.ui.hub.HubScreen
import com.magpie.mobile.ui.insights.InsightsScreen
import com.magpie.mobile.ui.providers.ProvidersScreen
import com.magpie.mobile.ui.routing.RoutingScreen
import com.magpie.mobile.ui.theme.MagpieMobileTheme
import com.magpie.mobile.ui.theme.MagpieTheme

private enum class MainTab(val label: String, val icon: ImageVector) {
    AGENTS("Agent", Icons.Outlined.SmartToy),
    PROVIDERS("供应商", Icons.Outlined.Hub),
    ROUTING("路由", Icons.AutoMirrored.Outlined.AltRoute),
    INSIGHTS("观测", Icons.Outlined.BarChart),
    HUB("更多", Icons.Outlined.GridView),
}

@Composable
fun MagpieApp(
    app: MagpieApplication,
    deepLinkView: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val themeMode by app.prefs.themeMode.collectAsState()
    val status by app.daemon.status.collectAsState()

    var currentTab by remember { mutableStateOf(MainTab.AGENTS) }
    var hubInitialSection by remember { mutableStateOf("menu") }
    var consoleView by remember { mutableStateOf<String?>(null) }
    var showQr by remember { mutableStateOf(false) }

    LaunchedEffect(deepLinkView) {
        if (deepLinkView != null) {
            consoleView = deepLinkView
            onDeepLinkConsumed()
        }
    }

    MagpieMobileTheme(themeMode = themeMode) {
        val c = MagpieTheme.colors

        if (consoleView != null) {
            WebConsoleScreen(
                status = status,
                initialView = consoleView.orEmpty(),
                onClose = { consoleView = null },
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(c.bg)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                TopStatusBar(
                    status = status,
                    onOpenQr = { showQr = true },
                    onOpenConsole = { consoleView = "" },
                )
                HorizontalDivider(color = c.line2, thickness = 0.8.dp)

                Box(modifier = Modifier.weight(1f)) {
                    when (currentTab) {
                        MainTab.AGENTS -> AgentsScreen(
                            app = app,
                            status = status,
                            onOpenConsole = { view -> consoleView = view },
                        )
                        MainTab.PROVIDERS -> ProvidersScreen(
                            app = app,
                            status = status,
                            onNavigateToPlugins = {
                                hubInitialSection = "plugins"
                                currentTab = MainTab.HUB
                            },
                        )
                        MainTab.ROUTING -> RoutingScreen(
                            app = app,
                            status = status,
                        )
                        MainTab.INSIGHTS -> InsightsScreen(
                            app = app,
                            status = status,
                            onOpenConsole = { view -> consoleView = view },
                        )
                        MainTab.HUB -> HubScreen(
                            app = app,
                            status = status,
                            onOpenConsole = { view -> consoleView = view },
                            onOpenQr = { showQr = true },
                            initialSection = hubInitialSection,
                            onSectionConsumed = { hubInitialSection = "menu" },
                        )
                    }
                }

                // Bottom frosted 5-tab bar matching Magpie's phoneWeb & Orca mobile
                HorizontalDivider(color = c.line, thickness = 0.7.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(c.card.copy(alpha = 0.96f))
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        val interaction = remember { MutableInteractionSource() }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                ) {
                                    currentTab = tab
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) c.accentSoft else Color.Transparent)
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) c.accent else c.muted,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                color = if (selected) c.fg else c.muted,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }

        if (showQr) {
            val base = status.gatewayUrl.trimEnd('/')
            QrCodeDialog(
                title = "Magpie 网关地址",
                payload = "$base/v1",
                subtitle = "OpenAI: $base/v1\nMCP: $base/mcp/magpie/hub",
                onDismiss = { showQr = false },
            )
        }
    }
}
