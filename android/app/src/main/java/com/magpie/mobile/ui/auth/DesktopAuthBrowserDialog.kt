package com.magpie.mobile.ui.auth

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Message
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.magpie.mobile.core.AndroidBrowserBridge
import com.magpie.mobile.core.CdpWebViewHandle
import com.magpie.mobile.core.DesktopBrowserBrand
import com.magpie.mobile.core.StructuredCookie
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.StatusDot
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AuthBrowserMode {
    /** Track A: plugin launched our virtual Edge/Chrome browser via `--remote-debugging-port` (CDP bridged). */
    PLUGIN_CDP,

    /** Track B: app opened the built-in browser for a plugin that doesn't launch one itself (OAuth or Cookie capture). */
    APP_MANAGED,
}

/** Result of submitting or polling a captured browser credential / OAuth session. */
data class CredentialSubmitResult(
    val ok: Boolean,
    val message: String = "",
)

/**
 * YunX-grade full-screen Desktop-UA Auth Browser:
 * - True edge-to-edge dialog window alignment (`MATCH_PARENT` + `WindowCompat.setDecorFitsSystemWindows(false)`
 *   + proper statusBars / navigationBars / ime insets) so neither header nor bottom bar ever clips.
 * - Dynamic Chromium major version matching + `Sec-CH-UA` Client Hints alignment (`UserAgentMetadata`)
 *   so vendor login portals accept Desktop UA without anti-bot mismatch.
 * - Adaptive desktop viewport fit by default (fixes logo/form overlap on responsive portals like `zchat.z.ai`)
 *   plus 1-tap `宽屏` zoom-fit toggle for fixed-width legacy desktop pages.
 * - Automatic zero-click login completion for BOTH OAuth plugins (live polling + custom-scheme & loopback
 *   handling) AND Cookie/Token plugins (YunX `rememberWebLoginAutoDetect` polling + stability check).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun DesktopAuthBrowserDialog(
    url: String,
    title: String = "桌面 UA 授权登录",
    mode: AuthBrowserMode = AuthBrowserMode.APP_MANAGED,
    browserBrand: DesktopBrowserBrand = DesktopBrowserBrand.EDGE,
    cdpBridge: AndroidBrowserBridge? = null,
    autoDetectEnabled: Boolean = true,
    profile: PluginWebLoginProfile? = null,
    oauthStatusText: String = "",
    oauthDone: Boolean = false,
    onFastPollNeeded: (() -> Unit)? = null,
    onCallbackCaptured: ((String) -> Unit)? = null,
    /**
     * In [AuthBrowserMode.APP_MANAGED] for Cookie/Token plugins: validates and submits the captured
     * credential directly to Magpie Go/Bun. Returning `ok = true` completes login & closes the browser.
     */
    onAutoValidateCredential: (suspend (String) -> CredentialSubmitResult)? = null,
    /**
     * In [AuthBrowserMode.APP_MANAGED] for OAuth/Callback plugins: manual fallback invoked when the user
     * taps「手动获取」after landing on a portal homepage without a visible completion prompt.
     */
    onManualCaptureAction: (suspend (currentUrl: String, sampledCredential: String) -> CredentialSubmitResult)? = null,
    onCredentialAccepted: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val desktopUaString = remember(context, browserBrand) { buildDesktopChromeUa(context, browserBrand) }
    val isCredentialCapture = mode == AuthBrowserMode.APP_MANAGED && onAutoValidateCredential != null

    var desktopUa by remember { mutableStateOf(true) }
    var wideViewport by remember(profile) { mutableStateOf(profile?.preferWideDesktop == true) }
    var currentUrl by remember(url) { mutableStateOf(url) }
    var currentTitle by remember(title) { mutableStateOf(title) }
    var progress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var callbackReceivedHint by remember(url) { mutableStateOf(false) }

    // Credential auto-detect & manual feedback state
    var baselineCookie by remember(url) { mutableStateOf<String?>(null) }
    var validatingCredential by remember { mutableStateOf(false) }
    var manualSaving by remember { mutableStateOf(false) }
    var manualFeedback by remember(url) { mutableStateOf<String?>(null) }

    fun collectMergedCookies(): String =
        AndroidBrowserBridge.collectAndroidCookies(
            initialUrl = url,
            currentUrl = currentUrl,
            extraUrls = profile?.cookieDomains.orEmpty(),
        ).joinToString("; ") { "${it.name}=${it.value}" }

    suspend fun sampleCredential(): String {
        val storageKeys = profile?.localStorageKeys.orEmpty()
        if (storageKeys.isNotEmpty()) {
            val wv = webViewRef
            if (wv != null) {
                val tok = withContext(Dispatchers.Main) {
                    wv.evaluateJsEncoded(WebCredentialHelper.buildStorageReadJs(storageKeys))
                }
                if (tok.isNotBlank()) return tok
            }
        }
        return collectMergedCookies()
    }

    fun applyViewportFix(wv: WebView?) {
        wv ?: return
        wv.evaluateJavascript(
            if (wideViewport) WebCredentialHelper.WIDE_DESKTOP_VIEWPORT_JS
            else WebCredentialHelper.ADAPTIVE_VIEWPORT_JS,
            null,
        )
    }

    // Track B automatic polling for Cookie/Token plugins (Track A PLUGIN_CDP is polled directly by the plugin)
    rememberWebLoginAutoDetect(
        enabled = autoDetectEnabled && isCredentialCapture,
        sampleCredential = { sampleCredential() },
        isPlausible = { candidate ->
            if (profile?.localStorageKeys?.isNotEmpty() == true && !candidate.contains('=')) {
                candidate.length >= 16
            } else {
                WebCredentialHelper.isCookiePlausible(
                    candidate = candidate,
                    baselineCookie = baselineCookie.orEmpty(),
                    requiredKeys = profile?.requiredCookieKeys.orEmpty(),
                    anyRequiredKeys = profile?.anyRequiredCookieKeys.orEmpty(),
                    preferredKeys = profile?.preferredCookieKeys.orEmpty(),
                    currentUrl = currentUrl,
                )
            }
        },
        validateAndSave = { cred -> onAutoValidateCredential?.invoke(cred)?.ok == true },
        isPaused = { manualSaving || validatingCredential || baselineCookie == null },
        onInFlightChange = { validatingCredential = it },
        onAutoSaved = { cred ->
            Toast.makeText(context, "已自动获取登录态并完成登录", Toast.LENGTH_SHORT).show()
            onCredentialAccepted?.invoke(cred)
            onDismiss()
        },
        requiredStableSamples = 2,
    )

    DisposableEffect(cdpBridge) {
        val bridge = cdpBridge
        val handle = if (bridge != null) {
            object : CdpWebViewHandle {
                override fun currentUrl(): String = currentUrl
                override fun currentTitle(): String = currentTitle
                override suspend fun collectCookies(extraUrls: List<String>): List<StructuredCookie> =
                    AndroidBrowserBridge.collectAndroidCookies(
                        initialUrl = url,
                        currentUrl = currentUrl,
                        extraUrls = extraUrls,
                    )

                override suspend fun evaluateJsRaw(expression: String): String {
                    val wv = webViewRef ?: return """{"t":"undefined"}"""
                    return withContext(Dispatchers.Main) {
                        wv.evaluateJsEncoded(AndroidBrowserBridge.buildCdpEvalWrapperJs(expression))
                    }.ifBlank { """{"t":"undefined"}""" }
                }

                override suspend fun navigate(url: String) {
                    val wv = webViewRef ?: return
                    withContext(Dispatchers.Main) { wv.loadUrl(url) }
                }
            }.also { bridge.attachWebView(it) }
        } else null
        onDispose {
            if (bridge != null && handle != null) bridge.detachWebView(handle)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        // Guarantee true full-screen edge-to-edge alignment on Android 12-16 Dialog windows
        // (clears windowIsFloating's default fitInsetsTypes shift that otherwise clips bottomBar).
        val dialogView = LocalView.current
        SideEffect {
            val win = (dialogView.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(win, false)
            win.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            win.addFlags(
                WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            )
            win.setDimAmount(0f)
            @Suppress("DEPRECATION")
            win.statusBarColor = AndroidColor.TRANSPARENT
            @Suppress("DEPRECATION")
            win.navigationBarColor = AndroidColor.TRANSPARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                win.isStatusBarContrastEnforced = false
                win.isNavigationBarContrastEnforced = false
            }
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            win.setGravity(Gravity.TOP or Gravity.START)
            val lp = win.attributes
            lp.width = WindowManager.LayoutParams.MATCH_PARENT
            lp.height = WindowManager.LayoutParams.MATCH_PARENT
            lp.x = 0
            lp.y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lp.fitInsetsTypes = 0
            }
            win.attributes = lp
            @Suppress("DEPRECATION")
            win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            WindowCompat.getInsetsController(win, win.decorView).apply {
                isAppearanceLightStatusBars = !c.isDark
                isAppearanceLightNavigationBars = !c.isDark
            }
            win.decorView.requestApplyInsets()
        }

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = c.sheet,
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = c.sheet,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.sheet)
                            .statusBarsPadding(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = c.fg, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    color = c.fg,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = runCatching { Uri.parse(currentUrl).host.orEmpty() }
                                        .getOrDefault(currentUrl)
                                        .ifBlank { currentUrl },
                                    color = c.muted,
                                    fontSize = 10.5.sp,
                                    fontFamily = MagpieMono,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            // Desktop / Mobile UA pill (with real Client Hints sync)
                            Surface(
                                shape = CircleShape,
                                color = if (desktopUa) c.accentSoft else c.pill,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        desktopUa = !desktopUa
                                        webViewRef?.let { wv ->
                                            val nextUa = if (desktopUa) desktopUaString else WebSettings.getDefaultUserAgent(context)
                                            wv.settings.userAgentString = nextUa
                                            wv.settings.alignClientHintsWith(nextUa, browserBrand)
                                            wv.reload()
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = if (desktopUa) Icons.Outlined.DesktopWindows else Icons.Outlined.PhoneAndroid,
                                        contentDescription = null,
                                        tint = if (desktopUa) c.accent else c.fg2,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = if (desktopUa) browserBrand.label else "手机UA",
                                        color = if (desktopUa) c.accent else c.fg2,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            Spacer(Modifier.width(4.dp))

                            // Adaptive vs Wide Desktop viewport toggle (for legacy fixed-width sites)
                            Surface(
                                shape = CircleShape,
                                color = if (wideViewport) c.accentSoft else c.pill,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        wideViewport = !wideViewport
                                        webViewRef?.let { wv ->
                                            wv.settings.useWideViewPort = wideViewport
                                            wv.settings.loadWithOverviewMode = wideViewport
                                            applyViewportFix(wv)
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AspectRatio,
                                        contentDescription = null,
                                        tint = if (wideViewport) c.accent else c.fg2,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = if (wideViewport) "宽屏" else "适配",
                                        color = if (wideViewport) c.accent else c.fg2,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }

                            IconButton(
                                onClick = { webViewRef?.reload() },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { openExternalAuthBrowser(context, currentUrl.ifBlank { url }) },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(Icons.Outlined.OpenInBrowser, contentDescription = "系统浏览器", tint = c.fg2, modifier = Modifier.size(18.dp))
                            }
                        }

                        if (progress in 1..99) {
                            LinearProgressIndicator(
                                progress = { progress / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp),
                                color = c.accent,
                                trackColor = c.line2,
                            )
                        } else {
                            HorizontalDivider(color = c.line2, thickness = 0.7.dp)
                        }
                    }
                },
                bottomBar = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.card)
                            .navigationBarsPadding()
                            .imePadding(),
                    ) {
                        HorizontalDivider(color = c.line2, thickness = 0.7.dp)
                        manualFeedback?.takeIf { it.isNotBlank() }?.let { feedback ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.amberSoft)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = feedback,
                                    color = c.amber,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.5.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "关闭提示",
                                    tint = c.amber,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { manualFeedback = null },
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            IconButton(
                                onClick = { if (webViewRef?.canGoBack() == true) webViewRef?.goBack() },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Outlined.ArrowBack,
                                    contentDescription = "后退",
                                    tint = c.fg2,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    val cm = CookieManager.getInstance()
                                    cm.removeAllCookies {
                                        cm.flush()
                                        baselineCookie = ""
                                        manualFeedback = null
                                        Toast.makeText(context, "已清空登录态，可切换其他账号", Toast.LENGTH_SHORT).show()
                                        webViewRef?.reload()
                                    }
                                },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = "清空 Cookie",
                                    tint = c.fg2,
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            Spacer(Modifier.width(4.dp))

                            // Live auto-detection status indicator
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                when {
                                    oauthDone -> {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.green, modifier = Modifier.size(15.dp))
                                        Text(
                                            text = "授权成功，正在自动返回…",
                                            color = c.green,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    validatingCredential || manualSaving -> {
                                        CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = if (manualSaving) "正在手动获取并校验…" else "检测到登录态，自动校验中…",
                                            color = c.accent,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    callbackReceivedHint -> {
                                        CircularProgressIndicator(strokeWidth = 2.dp, color = c.green, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = "已收到回调，正在同步账号…",
                                            color = c.green,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    else -> {
                                        StatusDot(kind = DotKind.LIVE, size = 6.5.dp)
                                        Text(
                                            text = oauthStatusText.ifBlank {
                                                when {
                                                    mode == AuthBrowserMode.PLUGIN_CDP -> "插件正通过虚拟 ${browserBrand.label} 自动抓态"
                                                    !isCredentialCapture -> "自动监测中，进主页可点右侧获取"
                                                    autoDetectEnabled -> "自动抓态中，也可点右侧手动获取"
                                                    else -> "完成登录后点右侧「获取登录态」"
                                                }
                                            },
                                            color = c.muted,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            // Always-available manual capture fallback for portals that redirect straight to homepage
                            if (!oauthDone) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            manualSaving = true
                                            manualFeedback = null
                                            if (mode == AuthBrowserMode.PLUGIN_CDP) {
                                                // Track A: flush CookieManager so the plugin's CDP poll sees fresh cookies immediately
                                                val count = AndroidBrowserBridge.collectAndroidCookies(url, currentUrl).size
                                                manualFeedback = if (count > 0) {
                                                    "已刷新登录态（$count 项 Cookie），等待插件自动读取…"
                                                } else {
                                                    "暂未检测到页面 Cookie，请先完成登录进入主页"
                                                }
                                            } else {
                                                val cred = sampleCredential()
                                                if (isCredentialCapture) {
                                                    if (cred.isBlank()) {
                                                        manualFeedback = "暂未检测到页面登录态，请先完成登录进入主页后再点「获取登录态」"
                                                    } else {
                                                        val res = runCatching { onAutoValidateCredential!!(cred) }
                                                            .getOrElse { CredentialSubmitResult(false, it.message ?: "提交失败") }
                                                        if (res.ok) {
                                                            Toast.makeText(context, res.message.ifBlank { "登录态已获取并保存" }, Toast.LENGTH_SHORT).show()
                                                            onCredentialAccepted?.invoke(cred)
                                                            onDismiss()
                                                        } else {
                                                            manualFeedback = res.message.ifBlank { "凭证尚未通过校验，请确认已完成登录并进入主页后重试" }
                                                        }
                                                    }
                                                } else {
                                                    onFastPollNeeded?.invoke()
                                                    if (onManualCaptureAction != null) {
                                                        val res = runCatching { onManualCaptureAction(currentUrl, cred) }
                                                            .getOrElse { CredentialSubmitResult(false, it.message ?: "手动获取失败") }
                                                        if (res.ok) {
                                                            Toast.makeText(context, res.message.ifBlank { "已获取登录态并完成授权" }, Toast.LENGTH_SHORT).show()
                                                            onCredentialAccepted?.invoke(cred)
                                                            onDismiss()
                                                        } else if (res.message.isNotBlank()) {
                                                            manualFeedback = res.message
                                                        }
                                                    } else if (cred.isNotBlank()) {
                                                        copyToClipboard(context, "Login Credential", cred, "已复制当前页面登录态 Cookie")
                                                        manualFeedback = "已复制当前页面 Cookie（含 HttpOnly）到剪贴板"
                                                    } else {
                                                        manualFeedback = "暂未检测到可用登录态，请先在页面完成登录"
                                                    }
                                                }
                                            }
                                            manualSaving = false
                                        }
                                    },
                                    enabled = !manualSaving && !validatingCredential,
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(34.dp),
                                ) {
                                    Text(
                                        text = when {
                                            manualSaving -> "获取中"
                                            mode == AuthBrowserMode.PLUGIN_CDP -> "刷新抓态"
                                            isCredentialCapture -> "获取登录态"
                                            else -> "手动获取"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .clipToBounds(),
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                layoutParams = FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                setBackgroundColor(if (c.isDark) AndroidColor.parseColor("#111114") else AndroidColor.WHITE)
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    userAgentString = desktopUaString
                                    alignClientHintsWith(desktopUaString, browserBrand)
                                    suppressRequestedWithHeader()
                                    // Responsive desktop fit by default; wide-zoom mode when toggled on
                                    useWideViewPort = wideViewport
                                    loadWithOverviewMode = wideViewport
                                    textZoom = 100
                                    setSupportZoom(true)
                                    builtInZoomControls = true
                                    displayZoomControls = false
                                    setSupportMultipleWindows(true)
                                    javaScriptCanOpenWindowsAutomatically = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    // Allow HTTPS OAuth pages to POST/redirect to local 127.0.0.1 plugin callbacks (e.g. Command Code)
                                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                }

                                val cm = CookieManager.getInstance()
                                cm.setAcceptCookie(true)
                                cm.setAcceptThirdPartyCookies(this, true)

                                val mainWebView = this
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        progress = newProgress
                                    }

                                    override fun onReceivedTitle(view: WebView?, pageTitle: String?) {
                                        if (!pageTitle.isNullOrBlank()) currentTitle = pageTitle
                                    }

                                    // Load window.open / target="_blank" OAuth popups in the same WebView
                                    override fun onCreateWindow(
                                        view: WebView?,
                                        isDialog: Boolean,
                                        isUserGesture: Boolean,
                                        resultMsg: Message?,
                                    ): Boolean {
                                        val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                        val temp = WebView(ctx).apply {
                                            webViewClient = object : WebViewClient() {
                                                override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                                                    val u = req?.url?.toString().orEmpty()
                                                    if (u.startsWith("http://") || u.startsWith("https://")) {
                                                        mainWebView.loadUrl(u)
                                                    }
                                                    v?.destroy()
                                                    return true
                                                }
                                            }
                                        }
                                        transport.webView = temp
                                        resultMsg.sendToTarget()
                                        return true
                                    }
                                }

                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView?, pageUrl: String?, favicon: Bitmap?) {
                                        if (!pageUrl.isNullOrBlank()) {
                                            currentUrl = pageUrl
                                            manualFeedback = null
                                        }
                                    }

                                    override fun onPageFinished(view: WebView?, pageUrl: String?) {
                                        if (!pageUrl.isNullOrBlank()) {
                                            currentUrl = pageUrl
                                            CookieManager.getInstance().flush()
                                            if (baselineCookie == null) {
                                                baselineCookie = collectMergedCookies()
                                            }
                                            applyViewportFix(view)
                                            val host = runCatching { Uri.parse(pageUrl).host?.lowercase().orEmpty() }.getOrDefault("")
                                            if (host == "127.0.0.1" || host == "localhost") {
                                                callbackReceivedHint = true
                                                onFastPollNeeded?.invoke()
                                            }
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                        error: WebResourceError?,
                                    ) {
                                        super.onReceivedError(view, request, error)
                                        val failedUrl = request?.url?.toString().orEmpty()
                                        if (request?.isForMainFrame == true && isLoopbackUrl(failedUrl)) {
                                            // Fallback: hand loopback callback URL directly to Magpie Go's /api/signin/{id}/callback
                                            callbackReceivedHint = true
                                            onCallbackCaptured?.invoke(failedUrl)
                                            onFastPollNeeded?.invoke()
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?,
                                        request: WebResourceRequest?,
                                    ): Boolean {
                                        val target = request?.url ?: return false
                                        val scheme = target.scheme?.lowercase().orEmpty()
                                        if (scheme == "http" || scheme == "https") {
                                            val targetStr = target.toString()
                                            currentUrl = targetStr
                                            if (isLoopbackUrl(targetStr)) {
                                                // Let WebView deliver the HTTP request directly to local Go/Bun listener
                                                // (avoids double-consuming single-use OAuth codes & supports multi-stage Kiro/AWS).
                                                callbackReceivedHint = true
                                                onFastPollNeeded?.invoke()
                                            }
                                            return false
                                        }
                                        // Custom OAuth app-callback schemes (zcode://, cursor://, kiro://, workbuddy://, etc.):
                                        // swallow cleanly without ERR_UNKNOWN_URL_SCHEME and accelerate OAuth poll!
                                        callbackReceivedHint = true
                                        onFastPollNeeded?.invoke()
                                        return true
                                    }
                                }

                                loadUrl(url)
                            }.also { webViewRef = it }
                        },
                    )
                }
            }
        }
    }
}

private fun isLoopbackUrl(raw: String): Boolean {
    val host = runCatching { Uri.parse(raw).host?.lowercase().orEmpty() }.getOrDefault("")
    return host == "127.0.0.1" || host == "localhost"
}

fun openExternalAuthBrowser(context: Context, url: String) {
    val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return
    val launched = runCatching {
        CustomTabsIntent.Builder().build().launchUrl(context, uri)
    }.isSuccess
    if (!launched) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
