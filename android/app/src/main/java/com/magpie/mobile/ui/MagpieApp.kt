package com.magpie.mobile.ui

import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.R
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.PreloadState
import com.magpie.mobile.core.WallpaperStorage
import com.magpie.mobile.data.PluginPageItem
import com.magpie.mobile.ui.agents.AgentsScreen
import com.magpie.mobile.ui.components.MagpieWallpaperLayer
import com.magpie.mobile.ui.components.QrCodeDialog
import com.magpie.mobile.ui.hub.AppUpdateDialog
import com.magpie.mobile.ui.hub.GatewayLanScreen
import com.magpie.mobile.ui.hub.MaskingScreen
import com.magpie.mobile.ui.hub.PluginPageHostOverlay
import com.magpie.mobile.ui.hub.PluginsScreen
import com.magpie.mobile.ui.hub.SettingsScreen
import com.magpie.mobile.ui.insights.InsightsScreen
import com.magpie.mobile.ui.onboarding.OnboardingOverlay
import com.magpie.mobile.ui.providers.ProviderModelsScreen
import com.magpie.mobile.ui.providers.ProvidersScreen
import com.magpie.mobile.ui.routing.RoutingScreen
import com.magpie.mobile.ui.theme.MagpieMobileTheme
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    AGENTS("Agent", Icons.Outlined.SmartToy, Icons.Filled.SmartToy),
    PROVIDERS("供应商", Icons.Outlined.Hub, Icons.Filled.Hub),
    USAGE("用量", Icons.Outlined.BarChart, Icons.Filled.BarChart),
    SETTINGS("设置", Icons.Outlined.Settings, Icons.Filled.Settings),
}

private enum class SubPage {
    PLUGINS,
    ROUTING,
    MASKING,
    GATEWAY,
}

/**
 * Native Android shell crafted in Google Material 3 Expressive + T3 Code Mobile style:
 * - Fixed crisp 4-tab bottom navigation (`Agent · 供应商 · 用量 · 设置`) with zero touch-darken
 * - Synchronized expressive entrance animation that preloads all primary tabs & caches in parallel
 * - Shared-axis spring slide transitions for sub-pages and per-model provider editors
 */
@Composable
fun MagpieApp(
    app: MagpieApplication,
    deepLinkView: String? = null,
    onDeepLinkConsumed: () -> Unit = {},
) {
    val themeMode by app.prefs.themeMode.collectAsState()
    val accentHex by app.prefs.accentHex.collectAsState()
    val wallpaperVersion by app.prefs.wallpaperVersion.collectAsState()
    val wallpaperShow by app.prefs.wallpaperShow.collectAsState()
    val wallpaperOff by app.prefs.wallpaperOff.collectAsState()
    val status by app.daemon.status.collectAsState()
    val preloadState by app.preloader.state.collectAsState()
    val updateState by app.updates.state.collectAsState()

    val wallpaperFile = remember { WallpaperStorage.wallpaperFile(app) }
    val showWallpaper = remember(wallpaperVersion, wallpaperOff) {
        wallpaperVersion > 0L && !wallpaperOff && wallpaperFile.isFile
    }

    var currentTab by remember { mutableStateOf(MainTab.AGENTS) }
    var subPage by remember { mutableStateOf<SubPage?>(null) }
    var lastSubPage by remember { mutableStateOf(SubPage.PLUGINS) }
    var editingProviderId by remember { mutableStateOf<String?>(null) }
    var lastEditingProviderId by remember { mutableStateOf("") }
    var activePluginPage by remember { mutableStateOf<PluginPageItem?>(null) }
    var lastPluginPage by remember { mutableStateOf<PluginPageItem?>(null) }
    var pendingPluginSpec by remember { mutableStateOf<String?>(null) }
    var providersRefreshSignal by remember { mutableIntStateOf(0) }
    var showQr by remember { mutableStateOf(false) }
    var showAppUpdateDialog by remember { mutableStateOf(false) }
    var showOnboarding by remember { mutableStateOf(!app.prefs.onboardingDone) }
    var showEntrance by remember { mutableStateOf(!app.hasPlayedEntranceAnim && app.prefs.onboardingDone) }

    val stateHolder = rememberSaveableStateHolder()

    LaunchedEffect(subPage) {
        if (subPage != null) lastSubPage = subPage!!
    }

    LaunchedEffect(editingProviderId) {
        if (!editingProviderId.isNullOrBlank()) {
            lastEditingProviderId = editingProviderId!!
        }
    }

    LaunchedEffect(activePluginPage) {
        if (activePluginPage != null) {
            lastPluginPage = activePluginPage
        }
    }

    LaunchedEffect(deepLinkView) {
        if (deepLinkView != null) {
            when (deepLinkView.lowercase()) {
                "plugins", "plugin" -> {
                    currentTab = MainTab.SETTINGS
                    subPage = SubPage.PLUGINS
                }
                "providers", "provider", "import" -> {
                    subPage = null
                    currentTab = MainTab.PROVIDERS
                }
                "routing" -> {
                    currentTab = MainTab.SETTINGS
                    subPage = SubPage.ROUTING
                }
                "masking" -> {
                    currentTab = MainTab.SETTINGS
                    subPage = SubPage.MASKING
                }
                "settings" -> {
                    subPage = null
                    currentTab = MainTab.SETTINGS
                }
            }
            onDeepLinkConsumed()
        }
    }

    if (editingProviderId != null) {
        BackHandler {
            editingProviderId = null
            providersRefreshSignal++
        }
    } else if (subPage != null) {
        BackHandler {
            val closing = subPage
            subPage = null
            if (closing == SubPage.PLUGINS || closing == SubPage.ROUTING) {
                providersRefreshSignal++
            }
        }
    }

    val workspaceScale by animateFloatAsState(
        targetValue = if (showEntrance) 0.968f else 1f,
        animationSpec = spring(
            dampingRatio = 0.80f,
            stiffness = 420f,
        ),
        label = "workspace-reveal-scale",
    )

    MagpieMobileTheme(
        themeMode = themeMode,
        accentHex = accentHex,
        hasWallpaper = showWallpaper,
        wallpaperShow = wallpaperShow,
    ) {
        val c = MagpieTheme.colors

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg),
        ) {
            MagpieWallpaperLayer(
                wallpaperFile = wallpaperFile,
                wallpaperVersion = wallpaperVersion,
                wallpaperShow = wallpaperShow,
                enabled = showWallpaper,
            )

            Scaffold(
                containerColor = c.canvas,
                modifier = Modifier.graphicsLayer {
                    scaleX = workspaceScale
                    scaleY = workspaceScale
                },
                bottomBar = {
                    T3ExpressiveBottomBar(
                        tabs = MainTab.entries,
                        currentTab = currentTab,
                        settingsHasBadge = updateState.hasAnyUpdate,
                        onSelect = { currentTab = it },
                    )
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.canvas)
                        .padding(innerPadding),
                ) {
                    AnimatedContent(
                        targetState = currentTab,
                        transitionSpec = {
                            (fadeIn(tween(80)) + scaleIn(
                                initialScale = 0.992f,
                                animationSpec = spring(dampingRatio = 0.92f, stiffness = 1100f),
                            )) togetherWith fadeOut(tween(45))
                        },
                        label = "main-tab-content",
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
                                    refreshSignal = providersRefreshSignal,
                                    onOpenProvider = { editingProviderId = it },
                                    onNavigateToPlugins = { subPage = SubPage.PLUGINS },
                                    onNavigateToRouting = { subPage = SubPage.ROUTING },
                                )
                                MainTab.USAGE -> InsightsScreen(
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
                                    onOpenAppUpdate = { showAppUpdateDialog = true },
                                    onReplayOnboarding = { showOnboarding = true },
                                )
                            }
                        }
                    }
                }
            }

            // Sub-page overlay with Material 3 Expressive shared-axis slide + fade
            AnimatedVisibility(
                visible = subPage != null,
                enter = slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 540f),
                    initialOffsetX = { it / 8 },
                ) + fadeIn(tween(140)),
                exit = slideOutHorizontally(
                    animationSpec = tween(140, easing = FastOutSlowInEasing),
                    targetOffsetX = { it / 10 },
                ) + fadeOut(tween(120)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.bg),
                ) {
                    MagpieWallpaperLayer(
                        wallpaperFile = wallpaperFile,
                        wallpaperVersion = wallpaperVersion,
                        wallpaperShow = wallpaperShow,
                        enabled = showWallpaper,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding(),
                    ) {
                        when (subPage ?: lastSubPage) {
                            SubPage.PLUGINS -> PluginsScreen(
                                app = app,
                                status = status,
                                onBack = {
                                    subPage = null
                                    providersRefreshSignal++
                                },
                                onOpenProvider = { editingProviderId = it },
                                onOpenPluginPage = { activePluginPage = it },
                                pendingOpenSpec = pendingPluginSpec,
                                onPendingOpenSpecConsumed = { pendingPluginSpec = null },
                            )
                            SubPage.ROUTING -> RoutingScreen(
                                app = app,
                                status = status,
                                onBack = {
                                    subPage = null
                                    providersRefreshSignal++
                                },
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

            // Provider & Per-Model Settings full-screen overlay
            AnimatedVisibility(
                visible = editingProviderId != null,
                enter = slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 540f),
                    initialOffsetX = { it / 8 },
                ) + fadeIn(tween(140)),
                exit = slideOutHorizontally(
                    animationSpec = tween(140, easing = FastOutSlowInEasing),
                    targetOffsetX = { it / 10 },
                ) + fadeOut(tween(120)),
            ) {
                val activeId = editingProviderId ?: lastEditingProviderId
                if (activeId.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(c.bg),
                    ) {
                        MagpieWallpaperLayer(
                            wallpaperFile = wallpaperFile,
                            wallpaperVersion = wallpaperVersion,
                            wallpaperShow = wallpaperShow,
                            enabled = showWallpaper,
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .systemBarsPadding(),
                        ) {
                            ProviderModelsScreen(
                                app = app,
                                status = status,
                                providerId = activeId,
                                onBack = {
                                    editingProviderId = null
                                    providersRefreshSignal++
                                },
                                onDeleted = {
                                    editingProviderId = null
                                    providersRefreshSignal++
                                },
                            )
                        }
                    }
                }
            }

            // Adaptive full-screen Plugin Page overlay hosted directly inside MainActivity's edge-to-edge window
            AnimatedVisibility(
                visible = activePluginPage != null,
                enter = slideInHorizontally(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 540f),
                    initialOffsetX = { it / 8 },
                ) + fadeIn(tween(140)),
                exit = slideOutHorizontally(
                    animationSpec = tween(140, easing = FastOutSlowInEasing),
                    targetOffsetX = { it / 10 },
                ) + fadeOut(tween(120)),
            ) {
                val pg = activePluginPage ?: lastPluginPage
                if (pg != null) {
                    PluginPageHostOverlay(
                        app = app,
                        page = pg,
                        onOpenPluginSpec = { spec ->
                            activePluginPage = null
                            subPage = SubPage.PLUGINS
                            pendingPluginSpec = spec
                        },
                        onDismiss = { activePluginPage = null },
                    )
                }
            }

            if (showOnboarding) {
                OnboardingOverlay(
                    status = status,
                    preloadState = preloadState,
                    onFinish = {
                        app.prefs.onboardingDone = true
                        app.hasPlayedEntranceAnim = true
                        showOnboarding = false
                        showEntrance = false
                    },
                )
            } else if (showEntrance) {
                MagpieExpressiveEntranceOverlay(
                    preloadState = preloadState,
                    daemonFailed = status.phase == DaemonPhase.ERROR,
                    onFinished = {
                        app.hasPlayedEntranceAnim = true
                        showEntrance = false
                    },
                )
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

        val offerRelease = updateState.appRelease
        if (showAppUpdateDialog && offerRelease != null) {
            AppUpdateDialog(
                app = app,
                release = offerRelease,
                downloadState = updateState.appDownload,
                onDismiss = { showAppUpdateDialog = false },
            )
        }
    }
}

/**
 * Crisp zero-darken T3 Code Mobile bottom navigation bar:
 * - Uses `indication = null` so tapping never leaves a muddy darkened ripple overlay.
 * - Selected tab snaps in a wide pill (`64.dp x 32.dp`, CircleShape) with a crisp spring + micro icon pop.
 * - Deselected tab clears cleanly in 55ms so tab transitions feel instantaneous and decisive.
 */
@Composable
private fun T3ExpressiveBottomBar(
    tabs: List<MainTab>,
    currentTab: MainTab,
    settingsHasBadge: Boolean = false,
    onSelect: (MainTab) -> Unit,
) {
    val c = MagpieTheme.colors
    val view = LocalView.current

    Surface(
        color = c.navBar,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            HorizontalDivider(
                thickness = 0.6.dp,
                color = c.line.copy(alpha = if (c.isDark) 0.55f else 0.72f),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(62.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { tab ->
                    val selected = tab == currentTab
                    val interaction = remember { MutableInteractionSource() }

                    val pillScaleX by animateFloatAsState(
                        targetValue = if (selected) 1f else 0.45f,
                        animationSpec = if (selected) {
                            spring(dampingRatio = 0.76f, stiffness = 980f)
                        } else {
                            tween(durationMillis = 55)
                        },
                        label = "nav-pill-scale-${tab.name}",
                    )
                    val pillAlpha by animateFloatAsState(
                        targetValue = if (selected) 1f else 0f,
                        animationSpec = tween(durationMillis = if (selected) 85 else 50),
                        label = "nav-pill-alpha-${tab.name}",
                    )
                    val iconPop = remember(tab) { Animatable(1f) }
                    LaunchedEffect(selected) {
                        if (selected) {
                            iconPop.snapTo(0.88f)
                            iconPop.animateTo(
                                targetValue = 1f,
                                animationSpec = spring(dampingRatio = 0.56f, stiffness = 900f),
                            )
                        } else {
                            iconPop.snapTo(1f)
                        }
                    }
                    val contentColor by animateColorAsState(
                        targetValue = if (selected) c.mark else c.muted,
                        animationSpec = tween(durationMillis = if (selected) 90 else 55),
                        label = "nav-fg-${tab.name}",
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                            ) {
                                if (!selected) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelect(tab)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(62.dp)
                                .height(30.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = pillScaleX
                                        alpha = pillAlpha
                                    }
                                    .clip(CircleShape)
                                    .background(c.navIndicator),
                            )
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.icon,
                                contentDescription = tab.label,
                                tint = contentColor,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        scaleX = iconPop.value
                                        scaleY = iconPop.value
                                    },
                            )
                            if (tab == MainTab.SETTINGS && settingsHasBadge) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 3.dp, end = 15.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(c.accent)
                                        .border(1.4.dp, c.navBar, CircleShape),
                                )
                            }
                        }
                        Spacer(Modifier.height(2.5.dp))
                        Text(
                            text = tab.label,
                            color = contentColor,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Minimalist bird-only entrance animation synchronized silently with [com.magpie.mobile.core.AppPreloader]:
 * only the Magpie bird silhouette drops in with expressive spring physics, gently squashes on landing,
 * waits cleanly for Wave 1 full-app preloading, and lifts smoothly out into the ready workspace.
 */
@Composable
private fun MagpieExpressiveEntranceOverlay(
    preloadState: PreloadState,
    daemonFailed: Boolean,
    onFinished: () -> Unit,
) {
    val c = MagpieTheme.colors
    val dropY = remember { Animatable(-120f) }
    val tilt = remember { Animatable(-10f) }
    val birdScaleX = remember { Animatable(0.86f) }
    val birdScaleY = remember { Animatable(1.08f) }
    val overlayAlpha = remember { Animatable(1f) }

    val latestPreloadReady = remember { mutableStateOf(preloadState.ready) }
    LaunchedEffect(preloadState.ready) {
        latestPreloadReady.value = preloadState.ready
    }
    val latestDaemonFailed = remember { mutableStateOf(daemonFailed) }
    LaunchedEffect(daemonFailed) {
        latestDaemonFailed.value = daemonFailed
    }

    LaunchedEffect(Unit) {
        // 1. Expressive spring drop + subtle tilt into center
        launch {
            dropY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.60f,
                    stiffness = 380f,
                ),
            )
        }
        launch {
            tilt.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = 290f,
                ),
            )
        }

        // 2. Crisp landing squash-and-stretch
        delay(140)
        launch {
            birdScaleX.animateTo(1.10f, tween(75))
            birdScaleX.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 580f))
        }
        launch {
            birdScaleY.animateTo(0.90f, tween(75))
            birdScaleY.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 580f))
        }

        // 3. Silently wait until minimum motion showcase AND full Wave 1 preload finish
        val startAt = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - startAt
            val minDone = elapsed >= 440L
            val readyOrDone = latestPreloadReady.value || latestDaemonFailed.value || elapsed >= 3400L
            if (minDone && readyOrDone) break
            delay(40)
        }

        // 4. Crisp upward lift + subtle expand fade-out into preloaded workspace
        launch { dropY.animateTo(-18f, tween(180, easing = FastOutSlowInEasing)) }
        launch { birdScaleX.animateTo(1.06f, tween(180, easing = FastOutSlowInEasing)) }
        launch { birdScaleY.animateTo(1.06f, tween(180, easing = FastOutSlowInEasing)) }
        overlayAlpha.animateTo(0f, tween(190, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(overlayAlpha.value)
            .background(c.bg),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = "Magpie",
            colorFilter = ColorFilter.tint(c.fg),
            modifier = Modifier
                .size(112.dp)
                .graphicsLayer {
                    translationY = dropY.value * density
                    rotationZ = tilt.value
                    scaleX = birdScaleX.value
                    scaleY = birdScaleY.value
                },
        )
    }
}
