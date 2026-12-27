package com.magpie.mobile.ui.console

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import java.net.URLEncoder

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebConsoleScreen(
    status: DaemonStatus,
    initialView: String = "",
    onClose: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val isDark = c.isDark

    val baseUrl = status.webUrl.trimEnd('/')
    val baseHost = remember(baseUrl) { runCatching { Uri.parse(baseUrl).host.orEmpty() }.getOrDefault("") }
    val port = status.webPort
    val webKey = status.webKey
    val isRemote = status.isRemote

    val targetUrl = remember(baseUrl, initialView) {
        if (initialView.isBlank()) baseUrl
        else "$baseUrl/?view=${URLEncoder.encode(initialView, "UTF-8")}"
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var currentUrl by remember { mutableStateOf(targetUrl) }
    var pendingViewAfterAuth by remember(targetUrl) { mutableStateOf<String?>(null) }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onClose()
        }
    }

    LaunchedEffect(webViewRef, isDark) {
        webViewRef?.let { applyWebViewDarkMode(it, isDark) }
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Minimal top chrome
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(c.card)
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "返回原生",
                    tint = c.fg,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "完整 Web 控制台",
                    color = c.fg,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = currentUrl.removePrefix("http://").removePrefix("https://"),
                    color = c.muted,
                    fontSize = 11.sp,
                    fontFamily = MagpieMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = { webViewRef?.reload() },
                modifier = Modifier.size(38.dp),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(20.dp))
            }
            IconButton(
                onClick = { openInExternalBrowser(context, currentUrl.ifBlank { targetUrl }) },
                modifier = Modifier.size(38.dp),
            ) {
                Icon(Icons.Outlined.OpenInBrowser, contentDescription = "在浏览器打开", tint = c.fg2, modifier = Modifier.size(20.dp))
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
            HorizontalDivider(color = c.line, thickness = 0.8.dp)
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val wv = WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            @Suppress("DEPRECATION")
                            databaseEnabled = true
                            useWideViewPort = true
                            loadWithOverviewMode = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            allowFileAccess = false
                            allowContentAccess = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        }
                        applyWebViewDarkMode(this, isDark)

                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, false)

                        val cookieName = "magpie_web_$port"
                        var initialLoadUrl = targetUrl

                        if (baseUrl.isNotBlank() && webKey.isNotBlank()) {
                            if (isRemote) {
                                val existingCookie = cm.getCookie(baseUrl).orEmpty()
                                val hasCookie = existingCookie.contains("$cookieName=")
                                if (!hasCookie) {
                                    val encodedKey = URLEncoder.encode(webKey, "UTF-8")
                                    initialLoadUrl = "$baseUrl/?k=$encodedKey"
                                    if (initialView.isNotBlank()) {
                                        pendingViewAfterAuth = targetUrl
                                    }
                                }
                            } else {
                                cm.setCookie(baseUrl, "$cookieName=$webKey; Path=/")
                                cm.flush()
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) {
                                    currentUrl = url
                                }
                                CookieManager.getInstance().flush()
                                val next = pendingViewAfterAuth
                                if (next != null && url != null && !url.contains("k=") && !url.contains("view=")) {
                                    pendingViewAfterAuth = null
                                    view?.loadUrl(next)
                                }
                            }

                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean {
                                val uri = request?.url ?: return false
                                val scheme = uri.scheme?.lowercase().orEmpty()
                                if (scheme != "http" && scheme != "https") {
                                    return true
                                }
                                val host = uri.host.orEmpty()
                                val isLoopback = host == "127.0.0.1" || host == "localhost"
                                val isSameHost = baseHost.isNotBlank() && host.equals(baseHost, ignoreCase = true)
                                return if (isLoopback || isSameHost) {
                                    false
                                } else {
                                    openInExternalBrowser(ctx, uri.toString())
                                    true
                                }
                            }
                        }

                        loadUrl(initialLoadUrl)
                    }
                    webViewRef = wv
                    wv
                },
            )
        }
    }
}

private fun applyWebViewDarkMode(webView: WebView, isDark: Boolean) {
    if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
        WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, isDark)
    } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
        WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)
    ) {
        @Suppress("DEPRECATION")
        WebSettingsCompat.setForceDark(
            webView.settings,
            if (isDark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF,
        )
    }
}

private fun openInExternalBrowser(context: Context, url: String) {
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
