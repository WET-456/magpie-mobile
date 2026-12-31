package com.magpie.mobile.ui.hub

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AltRoute
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Upgrade
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.KeepAliveHelper
import com.magpie.mobile.core.MagpieForegroundService
import com.magpie.mobile.core.WallpaperStorage
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.core.ThemeMode
import com.magpie.mobile.data.DavSyncView
import com.magpie.mobile.ui.components.GroupedListRow
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.theme.MagpieAccentEngine
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.roundToInt

/**
 * Orca / T3 Code style minimal grouped Settings hub (100% native, zero WebView):
 * - Core module links (Plugins, Routing, Masking, Gateway/LAN)
 * - Appearance, Hardened Keep-Alive / OEM Auto-Start, Port, Native WebDAV/S3 Sync, Encrypted Backup & Live Logs
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onOpenPlugins: () -> Unit,
    onOpenRouting: () -> Unit,
    onOpenMasking: () -> Unit,
    onOpenGateway: () -> Unit,
    onOpenAppUpdate: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val themeMode by app.prefs.themeMode.collectAsState()
    val accentHex by app.prefs.accentHex.collectAsState()
    val wallpaperVersion by app.prefs.wallpaperVersion.collectAsState()
    val wallpaperShow by app.prefs.wallpaperShow.collectAsState()
    val wallpaperOff by app.prefs.wallpaperOff.collectAsState()
    val autoCheckUpdate by app.prefs.autoCheckAppUpdate.collectAsState()
    val autoUpdatePlugins by app.prefs.autoUpdatePlugins.collectAsState()
    val updateIntervalHours by app.prefs.updateIntervalHours.collectAsState()
    val updateState by app.updates.state.collectAsState()
    val logs by app.daemon.logs.collectAsState()
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    val wallpaperFile = remember { WallpaperStorage.wallpaperFile(app) }
    val hasWallpaperFile = remember(wallpaperVersion) { wallpaperVersion > 0L && wallpaperFile.isFile }
    var wallShowSlider by remember(wallpaperShow) { mutableFloatStateOf(wallpaperShow.toFloat()) }
    var wallBusy by remember { mutableStateOf(false) }
    var showCustomAccentDialog by remember { mutableStateOf(false) }

    var portText by remember { mutableStateOf(app.prefs.gatewayPort.toString()) }
    var wakeLock by remember { mutableStateOf(app.prefs.keepWakeLock) }
    var keepAlive by remember { mutableStateOf(KeepAliveHelper.check(context)) }
    var davSync by remember { mutableStateOf(app.uiCache.davSync) }
    var backupPass by remember { mutableStateOf("") }
    var syncing by remember { mutableStateOf(false) }

    var showSyncSheet by remember { mutableStateOf(false) }
    var showLogsSheet by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        wallBusy = true
        scope.launch {
            safeSuspendCatching { WallpaperStorage.importFromUri(context, uri) }
                .onSuccess { imported ->
                    app.prefs.setWallpaperOff(false)
                    app.prefs.setWallpaperVersion(imported.version)
                    if (gatewayReady) {
                        launch { safeSuspendCatching { app.api.uploadWallpaper(imported.base64Jpeg) } }
                    }
                    Toast.makeText(context, "已设置背景图片", Toast.LENGTH_SHORT).show()
                }
                .onFailure {
                    Toast.makeText(context, "设置背景图失败: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            wallBusy = false
        }
    }

    fun applyAccent(hex: String) {
        val norm = if (hex.isBlank()) "" else MagpieAccentEngine.normalizeHex(hex)
        app.prefs.setAccentHex(norm)
        if (gatewayReady) {
            scope.launch {
                safeSuspendCatching { app.api.updateSettings(mapOf("accent" to JsonPrimitive(norm))) }
            }
        }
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

    val bunText = if (status.hasBun) {
        "Bun ${status.bunVersion.ifBlank { "1.5.0" }}"
    } else {
        "Bun 启动中"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        ScreenHeader(title = "设置")

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Core tools (Orca-style grouped rounded list)
            item {
                SectionHeaderText("功能")
                MagpieCard(cornerRadius = 20.dp) {
                    GroupedListRow(
                        title = "插件",
                        subtitle = "订阅与扩展插件 · 中间件 · 工具页面",
                        icon = Icons.Outlined.Extension,
                        iconTint = c.accent,
                        trailingText = if (updateState.pendingPluginCount > 0) "有 ${updateState.pendingPluginCount} 个更新" else bunText,
                        onClick = onOpenPlugins,
                    )
                    MagpieCardDivider(indentStart = 62.dp)
                    GroupedListRow(
                        title = "路由与容灾组",
                        subtitle = "实时调度轨迹与多账号切换",
                        icon = Icons.AutoMirrored.Outlined.AltRoute,
                        onClick = onOpenRouting,
                    )
                    MagpieCardDivider(indentStart = 62.dp)
                    GroupedListRow(
                        title = "隐私脱敏",
                        subtitle = "自动遮蔽密钥隐私与实时预览测试",
                        icon = Icons.Outlined.Shield,
                        iconTint = c.green,
                        onClick = onOpenMasking,
                    )
                    MagpieCardDivider(indentStart = 62.dp)
                    GroupedListRow(
                        title = "网关与局域网",
                        subtitle = "多端互通 · 调用方密钥 · 远程看板",
                        icon = Icons.Outlined.Router,
                        trailingText = if (status.isRemote) "远程" else "本机",
                        onClick = onOpenGateway,
                    )
                }
            }

            // Appearance: Theme Mode + Desktop-parity Accent Color + Custom Background Image
            item {
                SectionHeaderText("外观与主题")
                MagpieCard(cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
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

                        // Accent color swatch picker (matching desktop Magpie appearance.js)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            val activePreset = MagpieAccentEngine.PRESETS.firstOrNull { it.hex.equals(accentHex, ignoreCase = true) }
                            val isCustomAccent = accentHex.isNotBlank() && activePreset == null
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Palette, contentDescription = null, tint = c.accent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("强调色", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Text(
                                    text = activePreset?.labelZh ?: accentHex.uppercase(),
                                    color = c.muted,
                                    fontSize = 12.sp,
                                    fontFamily = if (isCustomAccent) MagpieMono else null,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MagpieAccentEngine.PRESETS.forEach { preset ->
                                    val selected = preset.hex.equals(accentHex, ignoreCase = true)
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(preset.previewColor)
                                            .border(
                                                width = if (selected) 2.2.dp else 0.8.dp,
                                                color = if (selected) c.fg else c.line,
                                                shape = CircleShape,
                                            )
                                            .clickable { applyAccent(preset.hex) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Outlined.Check,
                                                contentDescription = preset.labelZh,
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                }
                                // Custom color picker trigger
                                val customPreview = MagpieAccentEngine.parseColorOrNull(accentHex)
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .then(
                                            if (isCustomAccent && customPreview != null) {
                                                Modifier.background(customPreview)
                                            } else {
                                                Modifier.background(
                                                    Brush.sweepGradient(
                                                        listOf(
                                                            Color(0xFFEF4444),
                                                            Color(0xFFF59E0B),
                                                            Color(0xFF10B981),
                                                            Color(0xFF3B82F6),
                                                            Color(0xFF8B5CF6),
                                                            Color(0xFFEC4899),
                                                            Color(0xFFEF4444),
                                                        ),
                                                    ),
                                                )
                                            },
                                        )
                                        .border(
                                            width = if (isCustomAccent) 2.2.dp else 0.8.dp,
                                            color = if (isCustomAccent) c.fg else c.line,
                                            shape = CircleShape,
                                        )
                                        .clickable { showCustomAccentDialog = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (isCustomAccent) {
                                        val checkTint = if ((customPreview?.luminance() ?: 0f) > 0.55f) Color(0xFF14141A) else Color.White
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = "自定义强调色",
                                            tint = checkTint,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MagpieCardDivider(indentStart = 16.dp)

                    // Background image controls (matching desktop Magpie appearance.js)
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null, tint = c.fg, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("背景图片", color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    text = when {
                                        !hasWallpaperFile -> "选择相册图片作为背景画布"
                                        wallpaperOff -> "已隐藏（点击缩略图恢复显示）"
                                        else -> "显示强度 ${wallShowSlider.roundToInt()}%（点击缩略图快速显隐）"
                                    },
                                    color = c.muted,
                                    fontSize = 11.5.sp,
                                )
                            }
                            if (hasWallpaperFile) {
                                val thumbReq = remember(wallpaperFile.absolutePath, wallpaperVersion) {
                                    ImageRequest.Builder(context)
                                        .data(wallpaperFile)
                                        .memoryCacheKey("wall-thumb:$wallpaperVersion")
                                        .size(160)
                                        .build()
                                }
                                Box(
                                    modifier = Modifier
                                        .size(width = 48.dp, height = 32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, if (wallpaperOff) c.muted else c.accent, RoundedCornerShape(8.dp))
                                        .clickable {
                                            val nextOff = !wallpaperOff
                                            app.prefs.setWallpaperOff(nextOff)
                                            if (gatewayReady) {
                                                scope.launch { safeSuspendCatching { app.api.setWallpaperOff(nextOff) } }
                                            }
                                        },
                                ) {
                                    AsyncImage(
                                        model = thumbReq,
                                        contentDescription = if (wallpaperOff) "显示背景图" else "隐藏背景图",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (wallpaperOff) {
                                        Canvas(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f))) {
                                            drawLine(
                                                color = Color(0xFFFACC15),
                                                start = Offset(6f, 6f),
                                                end = Offset(size.width - 6f, size.height - 6f),
                                                strokeWidth = 3.5f,
                                                cap = StrokeCap.Round,
                                            )
                                            drawLine(
                                                color = Color(0xFFFACC15),
                                                start = Offset(size.width - 6f, 6f),
                                                end = Offset(6f, size.height - 6f),
                                                strokeWidth = 3.5f,
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (hasWallpaperFile && !wallpaperOff) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text("强度", color = c.muted, fontSize = 12.sp)
                                Slider(
                                    value = wallShowSlider,
                                    onValueChange = { v ->
                                        wallShowSlider = v
                                        app.prefs.setWallpaperShow(v.roundToInt())
                                    },
                                    onValueChangeFinished = {
                                        val finalPct = wallShowSlider.roundToInt()
                                        app.prefs.setWallpaperShow(finalPct)
                                        if (gatewayReady) {
                                            scope.launch { safeSuspendCatching { app.api.setWallpaperShow(finalPct) } }
                                        }
                                    },
                                    valueRange = MagpieAccentEngine.WALLPAPER_SHOW_MIN.toFloat()..MagpieAccentEngine.WALLPAPER_SHOW_MAX.toFloat(),
                                    thumb = {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .shadow(2.dp, CircleShape)
                                                .clip(CircleShape)
                                                .background(c.accent)
                                                .border(2.2.dp, c.sheet, CircleShape),
                                        )
                                    },
                                    track = { sliderState ->
                                        val frac = ((sliderState.value - sliderState.valueRange.start) /
                                            (sliderState.valueRange.endInclusive - sliderState.valueRange.start)).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(CircleShape)
                                                .background(c.pill),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(frac)
                                                    .height(6.dp)
                                                    .clip(CircleShape)
                                                    .background(c.accent),
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(28.dp),
                                )
                                Text(
                                    text = "${wallShowSlider.roundToInt()}%",
                                    color = c.fg2,
                                    fontSize = 12.sp,
                                    fontFamily = MagpieMono,
                                    modifier = Modifier.width(38.dp),
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    wallpaperPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                enabled = !wallBusy,
                                shape = RoundedCornerShape(13.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = c.pill, contentColor = c.fg),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.weight(1f).height(38.dp),
                            ) {
                                if (wallBusy) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(15.dp))
                                } else {
                                    Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(15.5.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (hasWallpaperFile) "更换图片" else "选择背景图片", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            }
                            if (hasWallpaperFile) {
                                Button(
                                    onClick = {
                                        wallBusy = true
                                        scope.launch {
                                            WallpaperStorage.remove(context)
                                            app.prefs.setWallpaperVersion(0L)
                                            app.prefs.setWallpaperOff(false)
                                            if (gatewayReady) {
                                                safeSuspendCatching { app.api.removeWallpaper() }
                                            }
                                            wallBusy = false
                                            Toast.makeText(context, "已移除背景图片", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = !wallBusy,
                                    shape = RoundedCornerShape(13.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = c.redSoft, contentColor = c.red),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    modifier = Modifier.height(38.dp),
                                ) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = c.red, modifier = Modifier.size(15.5.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("移除", color = c.red, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            // Compact App & Plugin Auto-Updates card
            item {
                SectionHeaderText("更新")
                MagpieCard(cornerRadius = 20.dp) {
                    val offer = updateState.appRelease
                    // Row 1: App Update (compact)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (offer != null) {
                                    onOpenAppUpdate()
                                } else if (!updateState.appChecking) {
                                    scope.launch {
                                        val found = app.updates.checkAppUpdate(force = true)
                                        if (found != null) {
                                            onOpenAppUpdate()
                                        } else if (app.updates.state.value.appError.isBlank()) {
                                            Toast.makeText(context, "当前已是最新版本 v${BuildConfig.VERSION_NAME}", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "检查失败: ${app.updates.state.value.appError}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (offer != null) c.accentSoft else c.pill),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = if (offer != null) c.accent else c.fg,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (offer != null) "发现新版本 v${offer.version}" else "应用更新",
                                color = c.fg,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = when {
                                    updateState.appChecking -> "正在检查 GitHub Releases…"
                                    offer != null -> "当前 v${BuildConfig.VERSION_NAME} · 点击安装"
                                    updateState.appError.isNotBlank() -> "检查失败：${updateState.appError}"
                                    updateState.appUpToDate -> "v${BuildConfig.VERSION_NAME} · 已是最新"
                                    else -> "当前 v${BuildConfig.VERSION_NAME}"
                                },
                                color = c.muted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        when {
                            updateState.appChecking -> CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                            offer != null -> PillBadge("v${offer.version}", bg = c.accentSoft, fg = c.accent, mono = true)
                            else -> Text("检查", color = c.accent, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }

                    MagpieCardDivider(indentStart = 60.dp)

                    // Row 2: Auto-check switch + inline compact cycle selector
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { app.prefs.setAutoCheckAppUpdate(!autoCheckUpdate) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("自动检查更新", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                Text("启动按周期静默检查应用与插件", color = c.muted, fontSize = 11.5.sp)
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = autoCheckUpdate,
                                onCheckedChange = { on -> app.prefs.setAutoCheckAppUpdate(on) },
                                colors = magpieSwitchColors(),
                            )
                        }
                        if (autoCheckUpdate) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("周期", color = c.muted, fontSize = 11.5.sp)
                                Spacer(Modifier.width(2.dp))
                                val activeInterval = if (updateIntervalHours in setOf(6, 12, 24)) updateIntervalHours else 6
                                listOf(6 to "6 小时", 12 to "12 小时", 24 to "24 小时").forEach { (hrs, label) ->
                                    val on = activeInterval == hrs
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(28.dp)
                                            .clip(CircleShape)
                                            .background(if (on) c.accentSoft else c.pill)
                                            .clickable { app.prefs.setUpdateIntervalHours(hrs) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (on) c.accent else c.fg2,
                                            fontSize = 11.5.sp,
                                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    MagpieCardDivider(indentStart = 16.dp)

                    // Row 3: Merged compact Plugin Auto-Update + Check / Update All action
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (updateState.pendingPluginCount > 0) c.accentSoft else c.pill),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Outlined.Upgrade,
                                    contentDescription = null,
                                    tint = if (updateState.pendingPluginCount > 0) c.accent else c.fg,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        updateState.pluginUpdatingAll -> "正在更新插件…"
                                        updateState.pendingPluginCount > 0 -> "插件更新 (${updateState.pendingPluginCount})"
                                        else -> "插件自动更新"
                                    },
                                    color = if (updateState.pendingPluginCount > 0) c.accent else c.fg,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when {
                                        updateState.pluginUpdatingAll && updateState.pluginUpdateTotal > 0 ->
                                            "进度 ${updateState.pluginUpdateDone} / ${updateState.pluginUpdateTotal}"
                                        updateState.pluginChecking -> "正在检查插件版本…"
                                        updateState.pendingPluginCount > 0 ->
                                            updateState.waitingPlugins.take(2).joinToString("、") { it.`package`.substringAfterLast('/') }
                                        updateState.recentAutoUpdated.isNotEmpty() -> {
                                            val last = updateState.recentAutoUpdated.first()
                                            "已升级 ${last.`package`.substringAfterLast('/')} v${last.to}"
                                        }
                                        autoUpdatePlugins -> "定时静默升级（锁版与本地除外）"
                                        else -> "仅手动检查更新"
                                    },
                                    color = c.muted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            val hasPending = updateState.pendingPluginCount > 0
                            Box(
                                modifier = Modifier
                                    .height(28.dp)
                                    .clip(CircleShape)
                                    .background(if (hasPending) c.primaryBtn else c.pill)
                                    .clickable(enabled = gatewayReady && !updateState.pluginChecking && !updateState.pluginUpdatingAll) {
                                        scope.launch {
                                            if (hasPending) {
                                                app.updates.updateAllPluginsNow(silent = false)
                                                    .onSuccess { n -> Toast.makeText(context, "已完成 $n 个插件更新", Toast.LENGTH_SHORT).show() }
                                                    .onFailure { Toast.makeText(context, "更新失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                            } else {
                                                app.updates.checkPluginUpdatesNow(autoApplyIfEnabled = autoUpdatePlugins)
                                                    .onSuccess { n ->
                                                        val msg = when {
                                                            n == 0 -> "所有插件均为最新版本"
                                                            autoUpdatePlugins -> "发现 $n 个插件更新，已自动更新"
                                                            else -> "发现 $n 个插件有新版本"
                                                        }
                                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                    }
                                                    .onFailure { Toast.makeText(context, "检查失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                            }
                                        }
                                    }
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (updateState.pluginChecking || updateState.pluginUpdatingAll) {
                                    CircularProgressIndicator(strokeWidth = 1.8.dp, color = if (hasPending) c.onPrimaryBtn else c.accent, modifier = Modifier.size(12.dp))
                                } else {
                                    Text(
                                        text = if (hasPending) "更新" else "检查",
                                        color = if (hasPending) c.onPrimaryBtn else c.fg2,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = autoUpdatePlugins,
                                onCheckedChange = { on ->
                                    app.prefs.setAutoUpdatePlugins(on)
                                    if (on && gatewayReady) {
                                        scope.launch { app.updates.syncPluginUpdatesFromGateway(triggerCheckIfStale = false) }
                                    }
                                },
                                colors = magpieSwitchColors(),
                            )
                        }
                        if (updateState.pluginUpdatingAll && updateState.pluginUpdateTotal > 0) {
                            LinearProgressIndicator(
                                progress = { (updateState.pluginUpdateDone.toFloat() / updateState.pluginUpdateTotal.toFloat()).coerceIn(0f, 1f) },
                                color = c.accent,
                                trackColor = c.pill,
                                modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(CircleShape),
                            )
                        }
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
                                colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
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
                    GroupedListRow(
                        title = "忽略电池优化（推荐）",
                        subtitle = "防止切到 dsh-go 等客户端后系统冻结 127.0.0.1 端口",
                        icon = Icons.Outlined.BatteryChargingFull,
                        iconTint = if (keepAlive.batteryOptimizedOut) c.green else c.amber,
                        trailingText = if (keepAlive.batteryOptimizedOut) "已放行" else "未放行",
                        onClick = { KeepAliveHelper.openBatteryExemption(context) },
                    )
                    MagpieCardDivider(indentStart = 62.dp)
                    GroupedListRow(
                        title = "常驻通知权限（防系统冻结）",
                        subtitle = "保持前台通知常驻，提升后台进程存活优先级",
                        icon = Icons.Outlined.NotificationsActive,
                        iconTint = if (keepAlive.notificationsEnabled) c.green else c.amber,
                        trailingText = if (keepAlive.notificationsEnabled) "已开启" else "未开启",
                        onClick = { KeepAliveHelper.openNotificationSettings(context) },
                    )
                    MagpieCardDivider(indentStart = 62.dp)
                    GroupedListRow(
                        title = "后台运行与锁后台权限",
                        subtitle = "小米 / OPPO / vivo / 华为 / 三星防杀后台直达",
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
                        Button(
                            onClick = { MagpieForegroundService.restart(context) },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.pill, contentColor = c.fg),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("重启网关", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                        Button(
                            onClick = { MagpieForegroundService.stop(context) },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.redSoft, contentColor = c.red),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Outlined.StopCircle, contentDescription = null, tint = c.red, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("停止网关", color = c.red, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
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
                        MagpieCardDivider(indentStart = 62.dp)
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
                        Button(
                            onClick = {
                                scope.launch {
                                    safeSuspendCatching { app.api.exportBackup(backupPass) }
                                        .onSuccess { Toast.makeText(context, "已导出：${it.path}", Toast.LENGTH_LONG).show() }
                                        .onFailure { Toast.makeText(context, "导出失败: ${it.message}", Toast.LENGTH_SHORT).show() }
                                }
                            },
                            enabled = gatewayReady,
                            modifier = Modifier.fillMaxWidth().height(38.dp),
                            shape = RoundedCornerShape(13.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.pill, contentColor = c.fg),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        ) {
                            Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("导出加密备份 (.magpie)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
                        subtitle = "App ${BuildConfig.VERSION_NAME} · ${logs.size} 行",
                        icon = Icons.Outlined.Terminal,
                        onClick = { showLogsSheet = true },
                    )
                    MagpieCardDivider(indentStart = 62.dp)
                    GroupedListRow(
                        title = "重新查看首次引导",
                        subtitle = "5 页激活介绍与保活权限向导",
                        icon = Icons.Outlined.AutoAwesome,
                        iconTint = c.accent,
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

    if (showCustomAccentDialog) {
        CustomAccentColorDialog(
            currentHex = accentHex,
            onSelect = { hex -> applyAccent(hex) },
            onDismiss = { showCustomAccentDialog = false },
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
        containerColor = c.sheet,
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
                colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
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
        containerColor = c.sheet,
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
