package com.magpie.mobile.ui.onboarding

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.magpie.mobile.R
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.KeepAliveHealth
import com.magpie.mobile.core.KeepAliveHelper
import com.magpie.mobile.core.PreloadState
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 5-page first-run activation & onboarding flow:
 * 1. Welcome
 * 2. About Magpie & Magpie Mobile
 * 3. Developer & Community Group (placeholders kept cleanly empty as requested)
 * 4. Permissions & Android Keep-Alive setup (live-refreshed on resume)
 * 5. Ready to go -> "开始使用"
 */
@Composable
fun OnboardingOverlay(
    status: DaemonStatus,
    preloadState: PreloadState,
    onFinish: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 5 })
    var keepAlive by remember { mutableStateOf(KeepAliveHelper.check(context)) }
    var oemVisited by remember { mutableStateOf(false) }
    val exitAlpha = remember { Animatable(1f) }
    var finishing by remember { mutableStateOf(false) }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        keepAlive = KeepAliveHelper.check(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                keepAlive = KeepAliveHelper.check(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun completeOnboarding() {
        if (finishing) return
        finishing = true
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        scope.launch {
            exitAlpha.animateTo(0f, tween(210, easing = FastOutSlowInEasing))
            onFinish()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .alpha(exitAlpha.value)
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Top minimal bar: step label + skip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${pagerState.currentPage + 1} / 5",
                color = c.muted,
                fontSize = 12.5.sp,
                fontFamily = MagpieMono,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(1f))
            if (pagerState.currentPage < 4) {
                Text(
                    text = "跳过",
                    color = c.muted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            scope.launch { pagerState.animateScrollToPage(4) }
                        }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f),
        ) { page ->
            when (page) {
                0 -> WelcomePage(active = pagerState.currentPage == 0)
                1 -> IntroPage()
                2 -> DeveloperAndCommunityPage()
                3 -> PermissionsPage(
                    keepAlive = keepAlive,
                    oemVisited = oemVisited,
                    onRequestNotification = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            KeepAliveHelper.openNotificationSettings(context)
                        }
                    },
                    onOpenBattery = { KeepAliveHelper.openBatteryExemption(context) },
                    onOpenOemAutoStart = {
                        oemVisited = true
                        KeepAliveHelper.openOemAutoStartSettings(context)
                    },
                )
                else -> ReadyPage(
                    active = pagerState.currentPage == 4,
                    status = status,
                    preloadState = preloadState,
                    keepAlive = keepAlive,
                )
            }
        }

        // Expressive pill page indicators
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(5) { idx ->
                val selected = pagerState.currentPage == idx
                val dotW by animateDpAsState(
                    targetValue = if (selected) 24.dp else 7.dp,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 700f),
                    label = "onboard-dot-$idx",
                )
                Box(
                    modifier = Modifier
                        .width(dotW)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(if (selected) c.ink else c.line),
                )
            }
        }

        // Crisp bottom navigation action bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (pagerState.currentPage > 0 && pagerState.currentPage < 4) {
                Surface(
                    shape = CircleShape,
                    color = c.pill,
                    modifier = Modifier
                        .height(50.dp)
                        .clip(CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                        },
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("上一步", color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Button(
                onClick = {
                    if (pagerState.currentPage < 4) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        completeOnboarding()
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp),
            ) {
                AnimatedContent(
                    targetState = when (pagerState.currentPage) {
                        0 -> "开启配置"
                        3 -> if (keepAlive.fullyProtected) "全部就绪 · 下一步" else "继续"
                        4 -> "开始使用"
                        else -> "下一步"
                    },
                    transitionSpec = { fadeIn(tween(120)) togetherWith fadeOut(tween(80)) },
                    label = "onboard-cta",
                ) { label ->
                    Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun WelcomePage(active: Boolean) {
    val c = MagpieTheme.colors
    val dropY = remember { Animatable(-80f) }
    val tilt = remember { Animatable(-10f) }
    val scale = remember { Animatable(0.84f) }
    val textAlpha = remember { Animatable(0f) }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        dropY.snapTo(-80f)
        tilt.snapTo(-10f)
        scale.snapTo(0.84f)
        textAlpha.snapTo(0f)
        launch { dropY.animateTo(0f, spring(dampingRatio = 0.58f, stiffness = 360f)) }
        launch { tilt.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 280f)) }
        launch { scale.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 420f)) }
        delay(160)
        textAlpha.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_foreground),
            contentDescription = "Magpie",
            colorFilter = ColorFilter.tint(c.fg),
            modifier = Modifier
                .size(128.dp)
                .graphicsLayer {
                    translationY = dropY.value * density
                    rotationZ = tilt.value
                    scaleX = scale.value
                    scaleY = scale.value
                },
        )
        Spacer(Modifier.height(16.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.alpha(textAlpha.value),
        ) {
            Text(
                text = "欢迎使用 Magpie",
                color = c.fg,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.6).sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "把桌面级多协议 AI 网关装进口袋，\n一个本机入口连通所有手机端 Agent 与模型账号。",
                color = c.muted,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillBadge("本机 Go 网关", bg = c.card, fg = c.fg2)
                PillBadge("自动接入 Agent", bg = c.card, fg = c.fg2)
                PillBadge("多账号容灾", bg = c.card, fg = c.fg2)
            }
        }
    }
}

@Composable
private fun IntroPage() {
    val c = MagpieTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "认识 Magpie Mobile",
            color = c.fg,
            fontSize = 25.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.5).sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "基于开源项目 yetone/magpie 打造原生 Android 体验，把模型聚合、社区插件与实时路由完整搬到手机端。",
            color = c.muted,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(20.dp))
        MagpieCard(cornerRadius = 22.dp) {
            IntroFeatureRow(
                icon = Icons.Outlined.Hub,
                title = "统一本地网关 · 多协议直出",
                subtitle = "一次配置 OpenAI / Anthropic / Gemini / MCP，80+ 预设与多账号池随时切换。",
            )
            MagpieCardDivider(indentStart = 54.dp)
            IntroFeatureRow(
                icon = Icons.Outlined.SmartToy,
                title = "面向手机端 Agent 深度适配",
                subtitle = "开启 dsh-go、RikkaHub、Kelivo、Chatbox、BotDrop、Termux 即自动下发模型配置。",
            )
            MagpieCardDivider(indentStart = 54.dp)
            IntroFeatureRow(
                icon = Icons.Outlined.Extension,
                title = "社区插件市场 · 签到 · 动画路由",
                subtitle = "内置 Bun 1.5.0 插件生态与排行榜，支持账号额度一览、每日签到、隐私脱敏与实时路由。",
            )
        }
    }
}

@Composable
private fun DeveloperAndCommunityPage() {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val haloColor = c.card2

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Spacer(Modifier.height(36.dp))

        Box(
            modifier = Modifier
                .size(92.dp)
                .drawBehind {
                    drawCircle(
                        color = haloColor,
                        radius = size.minDimension / 2f + 6.dp.toPx(),
                    )
                }
                .clip(CircleShape)
                .background(c.card)
                .border(1.dp, c.line, CircleShape)
                .padding(3.dp)
                .clip(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.dev_avatar_wet456),
                contentDescription = "WET-456 头像",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = "WET￥%……",
            color = c.fg,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .height(28.dp)
                .clip(CircleShape)
                .background(c.pill)
                .clickable {
                    runCatching {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/WET-456")),
                        )
                    }
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Code, contentDescription = null, tint = c.fg2, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "@WET-456 · GitHub",
                color = c.fg2,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = MagpieMono,
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = "Magpie Mobile 开发者",
            color = c.muted,
            fontSize = 12.5.sp,
        )

        Spacer(Modifier.height(28.dp))

        Box(modifier = Modifier.fillMaxWidth()) {
            SectionHeaderText("社区")
        }

        MagpieCard(cornerRadius = 22.dp) {
            PlaceholderInfoRow(
                icon = Icons.Outlined.Forum,
                title = "交流群",
                subtitle = "留空待补充",
                badge = "预留",
            )
            MagpieCardDivider(indentStart = 54.dp)
            PlaceholderInfoRow(
                icon = Icons.Outlined.Feedback,
                title = "反馈频道",
                subtitle = "留空待补充",
                badge = "预留",
            )
            MagpieCardDivider(indentStart = 54.dp)
            PlaceholderInfoRow(
                icon = Icons.Outlined.Code,
                title = "上游核心致谢",
                subtitle = "核心网关与协议生态源自 yetone/magpie",
                badge = "开源",
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PermissionsPage(
    keepAlive: KeepAliveHealth,
    oemVisited: Boolean,
    onRequestNotification: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenOemAutoStart: () -> Unit,
) {
    val c = MagpieTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "授权与后台保活",
            color = c.fg,
            fontSize = 25.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.5).sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "切到其他 AI 客户端时，本机网关需保持后台活跃。建议放行以下权限以避免 127.0.0.1 连接超时。",
            color = c.muted,
            fontSize = 14.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(20.dp))

        MagpieCard(cornerRadius = 22.dp) {
            PermissionRow(
                icon = Icons.Outlined.NotificationsActive,
                title = "常驻通知权限",
                subtitle = "维持前台网关通知常驻，避免系统回收进程",
                granted = keepAlive.notificationsEnabled,
                actionLabel = "去开启",
                onAction = onRequestNotification,
            )
            MagpieCardDivider(indentStart = 54.dp)
            PermissionRow(
                icon = Icons.Outlined.BatteryChargingFull,
                title = "忽略电池优化",
                subtitle = "防止切后台或息屏后被系统冻结本地端口",
                granted = keepAlive.batteryOptimizedOut,
                actionLabel = "去放行",
                onAction = onOpenBattery,
            )
            MagpieCardDivider(indentStart = 54.dp)
            PermissionRow(
                icon = Icons.Outlined.RocketLaunch,
                title = "厂商后台保活与锁后台",
                subtitle = "小米 / OPPO / vivo / 华为 / 三星防杀后台推荐设置",
                granted = oemVisited,
                grantedLabel = "已前往",
                actionLabel = "去设置",
                onAction = onOpenOemAutoStart,
            )
        }
    }
}

@Composable
private fun ReadyPage(
    active: Boolean,
    status: DaemonStatus,
    preloadState: PreloadState,
    keepAlive: KeepAliveHealth,
) {
    val c = MagpieTheme.colors
    val badgeScale = remember { Animatable(0.6f) }
    val contentAlpha = remember { Animatable(0f) }

    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        badgeScale.snapTo(0.6f)
        contentAlpha.snapTo(0f)
        launch { badgeScale.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 420f)) }
        delay(120)
        contentAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
    }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val shortAddr = status.gatewayUrl.removePrefix("http://").removePrefix("https://")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .graphicsLayer {
                    scaleX = badgeScale.value
                    scaleY = badgeScale.value
                }
                .clip(CircleShape)
                .background(c.greenSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = c.green,
                modifier = Modifier.size(40.dp),
            )
        }
        Spacer(Modifier.height(22.dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.alpha(contentAlpha.value),
        ) {
            Text(
                text = "一切配置完成",
                color = c.fg,
                fontSize = 27.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "所有页面与网关环境已准备就绪，\n现在就点击下方「开始使用」进入工作区。",
                color = c.muted,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            MagpieCard(cornerRadius = 18.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = c.green, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (gatewayReady) "本机网关运行中 · $shortAddr" else "本机网关正在启动…",
                        color = c.fg,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    PillBadge(
                        text = if (preloadState.ready) "已预加载" else "就绪中",
                        bg = if (preloadState.ready) c.greenSoft else c.pill,
                        fg = if (preloadState.ready) c.green else c.muted,
                    )
                }
                if (keepAlive.fullyProtected) {
                    MagpieCardDivider(indentStart = 16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = c.green, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("前台通知与电池白名单已全面放行", color = c.muted, fontSize = 12.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroFeatureRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.fg, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(subtitle, color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun PlaceholderInfoRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badge: String,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = c.fg2, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.muted, fontSize = 12.5.sp)
        }
        Spacer(Modifier.width(8.dp))
        PillBadge(badge, bg = c.pill, fg = c.muted)
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    grantedLabel: String = "已放行",
    actionLabel: String,
    onAction: () -> Unit,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAction)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (granted) c.greenSoft else c.pill),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (granted) Icons.Outlined.Check else icon,
                contentDescription = null,
                tint = if (granted) c.green else c.fg,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = c.muted, fontSize = 12.sp, lineHeight = 16.5.sp)
        }
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = if (granted) c.greenSoft else c.ink,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAction),
        ) {
            Text(
                text = if (granted) grantedLabel else actionLabel,
                color = if (granted) c.green else c.onInk,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
