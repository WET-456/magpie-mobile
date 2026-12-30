package com.magpie.mobile.ui.hub

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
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
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.data.PluginPageItem
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.theme.MagpieColors
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder

/**
 * Sandboxed mobile host for Magpie community Page plugins (`magpie.page` / P4):
 * hosts the plugin's own HTML inside `<iframe sandbox="allow-scripts">` and implements the
 * `magpie: 1` postMessage bridge (`hello`, `theme`, `options.get`, `options.set`, `read`,
 * `text.copy`, `url.open`) against the local Magpie daemon with zero desktop sidebar chrome.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PluginPageHostDialog(
    app: MagpieApplication,
    page: PluginPageItem,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val title = remember(page) { page.titleZh() }
    val baseUrl = remember { app.api.webBaseUrl().trimEnd('/') }
    val hostHtml = remember(page, c, baseUrl) {
        buildPluginPageHostHtml(
            page = page,
            baseUrl = baseUrl,
            colors = c,
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            val win = dialogWindow ?: return@SideEffect
            WindowCompat.setDecorFitsSystemWindows(win, false)
            win.setBackgroundDrawableResource(android.R.color.transparent)
            win.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            val lp = win.attributes
            lp.width = WindowManager.LayoutParams.MATCH_PARENT
            lp.height = WindowManager.LayoutParams.MATCH_PARENT
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                lp.fitInsetsTypes = 0
            }
            win.attributes = lp
            WindowCompat.getInsetsController(win, win.decorView).apply {
                isAppearanceLightStatusBars = !c.isDark
                isAppearanceLightNavigationBars = !c.isDark
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg)
                .systemBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.bg)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss, modifier = Modifier.size(38.dp)) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        color = c.fg,
                        fontSize = 16.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = page.name.ifBlank { page.spec },
                        color = c.muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = {
                        loading = true
                        reloadNonce++
                    },
                    modifier = Modifier.size(38.dp),
                ) {
                    if (loading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = "刷新页面", tint = c.fg2, modifier = Modifier.size(20.dp))
                    }
                }
            }
            MagpieCardDivider()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        val port = app.daemon.activeWebPort()
                        val key = app.daemon.activeWebKey()
                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        if (baseUrl.isNotBlank() && key.isNotBlank()) {
                            cm.setCookie(baseUrl, "magpie_web_$port=$key; Path=/")
                            cm.flush()
                        }
                        WebView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            webViewRef = this
                            setBackgroundColor(c.bg.toArgb())
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = false
                            settings.loadWithOverviewMode = false
                            settings.builtInZoomControls = false
                            settings.displayZoomControls = false
                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun copyText(text: String) {
                                        post {
                                            copyToClipboard(context, title, text, "已复制到剪贴板")
                                        }
                                    }

                                    @JavascriptInterface
                                    fun openUrl(url: String) {
                                        post {
                                            val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return@post
                                            if (parsed.scheme == "http" || parsed.scheme == "https") {
                                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, parsed)) }
                                            }
                                        }
                                    }
                                },
                                "MagpieMobileHost",
                            )
                            webChromeClient = WebChromeClient()
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    loading = false
                                }
                            }
                            loadDataWithBaseURL("$baseUrl/", hostHtml, "text/html", "utf-8", null)
                        }
                    },
                    update = { wv ->
                        if (wv.tag != reloadNonce) {
                            wv.tag = reloadNonce
                            if (reloadNonce > 0) {
                                wv.loadDataWithBaseURL("$baseUrl/", hostHtml, "text/html", "utf-8", null)
                            }
                        }
                    },
                )
            }
        }
    }
}

private fun buildPluginPageHostHtml(
    page: PluginPageItem,
    baseUrl: String,
    colors: MagpieColors,
): String {
    val sep = if (page.url.contains('?')) "&" else "?"
    val encodedOrigin = URLEncoder.encode(baseUrl, "UTF-8")
    val framedUrl = "${page.url}${sep}_o=$encodedOrigin"

    val tokensJson = buildJsonObject {
        put("bg", colors.bg.toCssHex())
        put("card", colors.card.toCssHex())
        put("pane", colors.card.toCssHex())
        put("fg", colors.fg.toCssHex())
        put("fg-2", colors.fg2.toCssHex())
        put("muted", colors.muted.toCssHex())
        put("faint", colors.faint.toCssHex())
        put("line", colors.line.toCssHex())
        put("accent", colors.accent.toCssHex())
        put("accent-soft", colors.accentSoft.toCssRgba())
        put("accent-fg", colors.accentFg.toCssHex())
        put("green", colors.green.toCssHex())
        put("red", colors.red.toCssHex())
        put("amber", colors.amber.toCssHex())
        put("font", "-apple-system, BlinkMacSystemFont, 'Roboto', 'Noto Sans SC', sans-serif")
        put("code", "ui-monospace, 'SFMono-Regular', Menlo, Consolas, monospace")
    }
    val configJson = buildJsonObject {
        put("spec", page.spec)
        put("title", page.titleZh())
        put("service", page.service)
        put("dark", colors.isDark)
        put("reads", JsonArray(page.reads.map(::JsonPrimitive)))
        put("tokens", tokensJson)
        put("frameUrl", framedUrl)
    }.toString()

    // Escape closing script tags safely if ever present in plugin strings
    val safeConfigJson = configJson.replace("</", "<\\/")
    val bgHex = colors.bg.toCssHex()

    return """<!doctype html>
<html lang="zh-CN">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
<style>
html, body { margin: 0; padding: 0; width: 100%; height: 100%; background: $bgHex; }
#pg { position: fixed; inset: 0; border: 0; width: 100vw; height: 100vh; display: block; background: $bgHex; }
</style>
</head>
<body>
<iframe id="pg" sandbox="allow-scripts" referrerpolicy="no-referrer" allow=""></iframe>
<script>
(() => {
  const CFG = $safeConfigJson;
  const frame = document.getElementById("pg");
  frame.src = CFG.frameUrl;

  function themePayload() {
    return { dark: !!CFG.dark, lang: "zh-CN", tokens: CFG.tokens, wall: false };
  }

  async function apiPost(path, body) {
    const res = await fetch("/api/" + path, {
      method: "POST",
      credentials: "same-origin",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
    const text = await res.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch (_) { data = { error: text }; }
    if (!res.ok) {
      const err = new Error(data.error || ("HTTP " + res.status));
      if (typeof data.code === "string") err.code = data.code;
      throw err;
    }
    return data;
  }

  function post(win, msg) {
    try { win.postMessage({ magpie: 1, ...msg }, "*"); } catch (_) {}
  }

  async function answer(m) {
    switch (m.method) {
      case "hello":
        return { ...themePayload(), panel: false, context: {}, service: CFG.service || "", visible: true };
      case "theme":
        return themePayload();
      case "options.get":
        return apiPost("plugin-pages/options", { spec: CFG.spec });
      case "options.set": {
        const o = m.params && m.params.options;
        if (!o || typeof o !== "object" || Array.isArray(o)) throw new Error("A page's options are an object");
        return apiPost("plugin-pages/options", { spec: CFG.spec, options: o });
      }
      case "read": {
        const name = String((m.params && m.params.name) || "");
        if (!CFG.reads.includes(name)) throw new Error(CFG.title + " doesn't ask to read " + name);
        return apiPost("plugin-pages/read", { spec: CFG.spec, read: name, params: (m.params && m.params.params) || {} });
      }
      case "text.copy": {
        const txt = String((m.params && m.params.text) || "");
        if (window.MagpieMobileHost && window.MagpieMobileHost.copyText) {
          window.MagpieMobileHost.copyText(txt);
        }
        return { ok: true };
      }
      case "url.open": {
        const u = String((m.params && m.params.url) || "");
        if (window.MagpieMobileHost && window.MagpieMobileHost.openUrl) {
          window.MagpieMobileHost.openUrl(u);
        }
        return { ok: true };
      }
      default:
        throw new Error("Unsupported call on mobile: " + String(m.method));
    }
  }

  window.addEventListener("message", async (ev) => {
    if (!frame.contentWindow || ev.source !== frame.contentWindow) return;
    const m = ev.data;
    if (!m || typeof m !== "object" || m.magpie !== 1 || typeof m.method !== "string") return;
    if (m.method === "error" || m.method === "busy" || m.method === "size") return;
    try {
      const result = await answer(m);
      post(ev.source, { id: m.id, result });
    } catch (err) {
      post(ev.source, {
        id: m.id,
        error: String((err && err.message) || err),
        ...(typeof (err && err.code) === "string" ? { code: err.code } : {}),
      });
    }
  });
})();
</script>
</body>
</html>"""
}

private fun Color.toCssHex(): String {
    val argb = toArgb()
    val r = AndroidColor.red(argb)
    val g = AndroidColor.green(argb)
    val b = AndroidColor.blue(argb)
    return String.format("#%02X%02X%02X", r, g, b)
}

private fun Color.toCssRgba(): String {
    val argb = toArgb()
    val r = AndroidColor.red(argb)
    val g = AndroidColor.green(argb)
    val b = AndroidColor.blue(argb)
    val a = AndroidColor.alpha(argb) / 255.0
    return String.format(java.util.Locale.ROOT, "rgba(%d,%d,%d,%.3f)", r, g, b, a)
}
