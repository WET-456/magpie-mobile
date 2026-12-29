package com.magpie.mobile.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.ui.agents.AgentsScreen
import com.magpie.mobile.ui.components.QrCodeDialog
import com.magpie.mobile.ui.hub.GatewayLanScreen
import com.magpie.mobile.ui.hub.MaskingScreen
import com.magpie.mobile.ui.hub.PluginsScreen
import com.magpie.mobile.ui.hub.SettingsScreen
import com.magpie.mobile.ui.insights.InsightsScreen
import com.magpie.mobile.ui.providers.ProvidersScreen
import com.magpie.mobile.ui.routing.RoutingScreen
import com.magpie.mobile.ui.theme.MagpieMobileTheme
import com.magpie.mobile.ui.theme.MagpieTheme

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    AGENTS("Agent", Icons.Outlined.SmartToy, Icons.Filled.SmartToy),
    PROVIDERS("供应商", Icons.Outlined.Hub, Icons.Filled.Hub),
    ROUTING("路由", Icons.AutoMirrored.Outlined.AltRoute, Icons.AutoMirrored.Outlined.AltRoute),
    USAGE("用量", Icons.Outlined.BarChart, Icons.Filled.BarChart),
    PLUGINS("插件", Icons.Outlined.Extension, Icons.Filled.Extension),
    MASKING("脱敏", Icons.Outlined.Shield, Icons.Filled.Shield),
    SETTINGS("设置", Icons.Outlined.Settings, Icons.Filled.Settings),
}

private enum class SubPage {
    PLUGINS,
    ROUTING,
    MASKING,
    GATEWAY,
}

/**
 * Pure native Android shell built with standard Material 3 Scaffold + NavigationBar:
 * - Default 4 tabs matching T3 Code Mobile: Agent · 供应商 · 用量 · 设置
 * - Smooth flicker-free Crossfade + SaveableStateHolder + [MagpieApplication.uiCache] hydration
 * - Sub-pages render in a dedicated fade overlay above the Scaffold so the bottom bar never jumps
 */
@Composable
fun MagpieApp(
    app: MagpieApplication,
    deepLinkView: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val themeMode by app.prefs.themeMode.collectAsState()
    val status by app.daemon.status.collectAsState()
    val showRoutingTab by app.prefs.showRoutingTab.collectAsState()
    val showPluginsTab by app.prefs.showPluginsTab.collectAsState()
    val showMaskingTab by app.prefs.showMaskingTab.collectAsState()

    val visibleTabs = remember(showRoutingTab, showPluginsTab, showMaskingTab) {
        buildList {
            add(MainTab.AGENTS)
            add(MainTab.PROVIDERS)
            if (showRoutingTab) add(MainTab.ROUTING)
            add(MainTab.USAGE)
            if (showPluginsTab) add(MainTab.PLUGINS)
            if (showMaskingTab) add(MainTab.MASKING)
            add(MainTab.SETTINGS)
        }
    }

    var currentTab by remember { mutableStateOf(MainTab.AGENTS) }
    var subPage by remember { mutableStateOf<SubPage?>(null) }
    var lastSubPage by remember { mutableStateOf(SubPage.PLUGINS) }
    var showQr by remember { mutableStateOf(false) }

    val stateHolder = rememberSaveableStateHolder()

    LaunchedEffect(subPage) {
        if (subPage != null) lastSubPage = subPage!!
    }

    LaunchedEffect(visibleTabs) {
        if (currentTab !in visibleTabs) {
            currentTab = MainTab.SETTINGS
        }
    }

    LaunchedEffect(deepLinkView) {
        if (deepLinkView != null) {
            when (deepLinkView.lowercase()) {
                "plugins", "plugin" -> {
                    if (MainTab.PLUGINS in visibleTabs) {
                        subPage = null
                        currentTab = MainTab.PLUGINS
                    } else {
                        currentTab = MainTab.SETTINGS
                        subPage = SubPage.PLUGINS
                    }
                }
                "providers", "provider", "import" -> {
                    subPage = null
                    currentTab = MainTab.PROVIDERS
                }
                "routing" -> {
                    if (MainTab.ROUTING in visibleTabs) {
                        subPage = null
                        currentTab = MainTab.ROUTING
                    } else {
                        currentTab = MainTab.SETTINGS
                        subPage = SubPage.ROUTING
                    }
                }
                "masking" -> {
                    if (MainTab.MASKING in visibleTabs) {
                        subPage = null
                        currentTab = MainTab.MASKING
                    } else {
                        currentTab = MainTab.SETTINGS
                        subPage = SubPage.MASKING
                    }
                }
                "settings" -> {
                    subPage = null
                    currentTab = MainTab.SETTINGS
                }
            }
            onDeepLinkConsumed()
        }
    }

    if (subPage != null) {
        BackHandler { subPage = null }
    }

    MagpieMobileTheme(themeMode = themeMode) {
        val c = MagpieTheme.colors

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg),
        ) {
            Scaffold(
                containerColor = c.bg,
                bottomBar = {
                    NavigationBar(
                        containerColor = c.navBar,
                        tonalElevation = 0.dp,
                    ) {
                        visibleTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.icon,
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = c.fg,
                                    selectedTextColor = c.fg,
                                    indicatorColor = c.navIndicator,
                                    unselectedIconColor = c.muted,
                                    unselectedTextColor = c.muted,
                                ),
                            )
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.bg)
                        .padding(innerPadding),
                ) {
                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(durationMillis = 120),
                        label = "main-tab-crossfade",
                    ) { tab ->
                        stateHolder.SaveableStateProvider(key = tab.name) {
                            when (tab) {
                                MainTab.AGENTS -> AgentsScreen(
                                    app = app,
                                    status = status,
                                    onOpenQr = { showQr = true },
                                )
                                MainTab.PROVIDERS -> ProvidersScreen(
                                    app = app,
                                    status = status,
                                    onNavigateToPlugins = {
                                        if (MainTab.PLUGINS in visibleTabs) currentTab = MainTab.PLUGINS
                                        else subPage = SubPage.PLUGINS
                                    },
                                    onNavigateToRouting = {
                                        if (MainTab.ROUTING in visibleTabs) currentTab = MainTab.ROUTING
                                        else subPage = SubPage.ROUTING
                                    },
                                )
                                MainTab.ROUTING -> RoutingScreen(
                                    app = app,
                                    status = status,
                                )
                                MainTab.USAGE -> InsightsScreen(
                                    app = app,
                                    status = status,
                                )
                                MainTab.PLUGINS -> PluginsScreen(
                                    app = app,
                                    status = status,
                                )
                                MainTab.MASKING -> MaskingScreen(
                                    app = app,
                                    status = status,
                                )
                                MainTab.SETTINGS -> SettingsScreen(
                                    app = app,
                                    status = status,
                                    onOpenPlugins = { subPage = SubPage.PLUGINS },
                                    onOpenRouting = { subPage = SubPage.ROUTING },
                                    onOpenMasking = { subPage = SubPage.MASKING },
                                    onOpenGateway = { subPage = SubPage.GATEWAY },
                                )
                            }
                        }
                    }
                }
            }

            // Sub-page overlay above Scaffold prevents bottom-bar layout jump / flicker
            AnimatedVisibility(
                visible = subPage != null,
                enter = fadeIn(tween(130)),
                exit = fadeOut(tween(110)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.bg)
                        .systemBarsPadding(),
                ) {
                    when (subPage ?: lastSubPage) {
                        SubPage.PLUGINS -> PluginsScreen(
                            app = app,
                            status = status,
                            onBack = { subPage = null },
                        )
                        SubPage.ROUTING -> RoutingScreen(
                            app = app,
                            status = status,
                            onBack = { subPage = null },
                        )
                        SubPage.MASKING -> MaskingScreen(
                            app = app,
                            status = status,
                            onBack = { subPage = null },
                        )
                        SubPage.GATEWAY -> GatewayLanScreen(
                            app = app,
                            status = status,
                            onBack = { subPage = null },
                            onOpenQr = { showQr = true },
                        )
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
                filePrefix = "magpie_gateway",
                onDismiss = { showQr = false },
            )
        }
    }
}
