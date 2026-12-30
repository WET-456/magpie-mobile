package com.magpie.mobile.ui.hub

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import java.io.File
import java.net.URLEncoder

/**
 * Full-screen adaptive edge-to-edge host for Magpie community Page plugins (`magpie.page` / P4).
 *
 * Rendered directly inside [com.magpie.mobile.MainActivity]'s window (never a separate Dialog
 * window) so the top status bar and bottom navigation bar seamlessly adapt to Light/Dark theme
 * colors and icon contrast across all Android ROMs.
 *
 * Implements the full `magpie: 1` postMessage bridge:
 * `hello`, `theme`, `options.get`, `options.set`, `read`, `asset`, `text.copy`, `url.open`,
 * `image.save`, `image.copy`, `plugin.open`, plus native WebView file chooser uploads.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PluginPageHostOverlay(
    app: MagpieApplication,
    page: PluginPageItem,
    onOpenPluginSpec: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    var loading by remember(page.spec, page.url) { mutableStateOf(true) }
    var reloadNonce by remember(page.spec, page.url) { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        pendingFileCallback?.onReceiveValue(uris.toTypedArray())
        pendingFileCallback = null
    }

    val title = remember(page) { page.titleZh() }
    val baseUrl = remember { app.api.webBaseUrl().trimEnd('/') }
    val initialColors = remember(page.spec, page.url) { c }
    val hostHtml = remember(page.spec, page.url, baseUrl, initialColors) {
        buildPluginPageHostHtml(
            page = page,
            baseUrl = baseUrl,
            colors = initialColors,
        )
    }

    // Push live theme updates into the running iframe without reloading the page
    LaunchedEffect(c.isDark, c.bg) {
        val wv = webViewRef ?: return@LaunchedEffect
        wv.setBackgroundColor(c.bg.toArgb())
        val payload = buildThemeJson(c).replace("</", "<\\/")
        wv.evaluateJavascript("window.__magpiePushTheme && window.__magpiePushTheme($payload);", null)
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
        } else {
            onDismiss()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = null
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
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
                .fillMaxWidth()
                .background(c.bg),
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
                        settings.allowFileAccess = false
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

                                @JavascriptInterface
                                fun saveImage(name: String, base64Png: String): String {
                                    val savedPath = savePluginPngToGallery(context, name, base64Png)
                                    post {
                                        Toast.makeText(
                                            context,
                                            if (savedPath != null) "已保存图片至相册 Pictures/Magpie" else "保存图片失败",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    return savedPath ?: ""
                                }

                                @JavascriptInterface
                                fun openPlugin(spec: String) {
                                    val clean = spec.trim()
                                    if (clean.isEmpty()) return
                                    post {
                                        onOpenPluginSpec?.invoke(clean)
                                    }
                                }
                            },
                            "MagpieMobileHost",
                        )
                        webChromeClient = object : WebChromeClient() {
                            override fun onShowFileChooser(
                                webView: WebView?,
                                filePathCallback: ValueCallback<Array<Uri>>?,
                                fileChooserParams: FileChooserParams?,
                            ): Boolean {
                                pendingFileCallback?.onReceiveValue(null)
                                pendingFileCallback = filePathCallback
                                val accept = fileChooserParams?.acceptTypes
                                    ?.filter { !it.isNullOrBlank() }
                                    ?.toTypedArray()
                                    ?.takeIf { it.isNotEmpty() }
                                    ?: arrayOf("*/*")
                                return runCatching {
                                    fileChooserLauncher.launch(accept)
                                    true
                                }.getOrElse {
                                    pendingFileCallback?.onReceiveValue(null)
                                    pendingFileCallback = null
                                    false
                                }
                            }
                        }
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

private fun savePluginPngToGallery(context: Context, rawName: String, base64Png: String): String? {
    return runCatching {
        val bytes = Base64.decode(base64Png, Base64.DEFAULT)
        if (bytes.isEmpty() || bytes.size > (16 shl 20)) return null
        val safeBase = rawName
            .replace(Regex("""[<>:"/\\|?*\u0000-\u001f]"""), "-")
            .removeSuffix(".png")
            .removeSuffix(".PNG")
            .trim()
            .ifBlank { "magpie_plugin_${System.currentTimeMillis()}" }
        val fileName = "$safeBase.png"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Magpie")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return null
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            "Pictures/Magpie/$fileName"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "Magpie").apply { mkdirs() }
            val out = File(dir, fileName)
            out.writeBytes(bytes)
            out.absolutePath
        }
    }.getOrNull()
}

private fun buildThemeJson(colors: MagpieColors): String {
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
    return buildJsonObject {
        put("dark", colors.isDark)
        put("lang", "zh-CN")
        put("tokens", tokensJson)
        put("wall", false)
    }.toString()
}

private fun buildPluginPageHostHtml(
    page: PluginPageItem,
    baseUrl: String,
    colors: MagpieColors,
): String {
    val sep = if (page.url.contains('?')) "&" else "?"
    val encodedOrigin = URLEncoder.encode(baseUrl, "UTF-8")
    val framedUrl = "${page.url}${sep}_o=$encodedOrigin"

    val configJson = buildJsonObject {
        put("spec", page.spec)
        put("title", page.titleZh())
        put("pageUrl", page.url)
        put("service", page.service)
        put("reads", JsonArray(page.reads.map(::JsonPrimitive)))
        put("frameUrl", framedUrl)
    }.toString()

    val safeConfigJson = configJson.replace("</", "<\\/")
    val safeThemeJson = buildThemeJson(colors).replace("</", "<\\/")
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
<iframe id="pg" sandbox="allow-scripts allow-forms" referrerpolicy="no-referrer" allow=""></iframe>
<script>
(() => {
  const CFG = $safeConfigJson;
  let THEME = $safeThemeJson;
  const frame = document.getElementById("pg");
  frame.src = CFG.frameUrl;

  function post(win, msg) {
    try { win.postMessage({ magpie: 1, ...msg }, "*"); } catch (_) {}
  }

  window.__magpiePushTheme = (nextTheme) => {
    if (!nextTheme || typeof nextTheme !== "object") return;
    THEME = nextTheme;
    const bg = (nextTheme.tokens && nextTheme.tokens.bg) || "";
    if (bg) {
      document.documentElement.style.background = bg;
      document.body.style.background = bg;
      frame.style.background = bg;
    }
    if (frame.contentWindow) {
      post(frame.contentWindow, { event: "theme", data: THEME });
    }
  };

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

  async function fetchPageAsset(want) {
    const dir = new URL(String(CFG.pageUrl || "").replace(/[^/]*$/, ""), location.href).href;
    const u = new URL(String(want || ""), location.href);
    if (!u.href.startsWith(dir) || u.hash) throw new Error("No such call: asset");
    const res = await fetch(u.href, { credentials: "same-origin" });
    if (!res.ok) throw new Error("HTTP " + res.status);
    return { type: res.headers.get("content-type") || "", data: await res.arrayBuffer() };
  }

  async function handleImageShare(params) {
    const png = params && params.png;
    if (!(png instanceof Blob) || png.type !== "image/png" || !png.size || png.size > (16 << 20)) {
      throw new Error("A picture is a PNG of 16 MB at most");
    }
    const name = String((params && params.name) || "").slice(0, 120);
    const bytes = new Uint8Array(await png.arrayBuffer());
    let bin = "";
    for (let i = 0; i < bytes.length; i += 0x8000) {
      bin += String.fromCharCode.apply(null, bytes.subarray(i, i + 0x8000));
    }
    const b64 = btoa(bin);
    if (window.MagpieMobileHost && window.MagpieMobileHost.saveImage) {
      const saved = window.MagpieMobileHost.saveImage(name, b64);
      if (saved) return { ok: true, path: saved };
    }
    throw new Error("Failed to save PNG on mobile");
  }

  async function answer(m) {
    switch (m.method) {
      case "hello":
        return { ...THEME, panel: false, context: {}, service: CFG.service || "", visible: true };
      case "theme":
        return THEME;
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
      case "asset":
        return fetchPageAsset(m.params && m.params.url);
      case "text.copy": {
        const txt = String((m.params && m.params.text) || "");
        if (window.MagpieMobileHost && window.MagpieMobileHost.copyText) {
          window.MagpieMobileHost.copyText(txt);
        }
        return { ok: true };
      }
      case "image.save":
      case "image.copy":
        return handleImageShare(m.params);
      case "url.open": {
        const u = String((m.params && m.params.url) || "");
        if (window.MagpieMobileHost && window.MagpieMobileHost.openUrl) {
          window.MagpieMobileHost.openUrl(u);
        }
        return { ok: true };
      }
      case "plugin.open": {
        const name = String((m.params && m.params.name) || "").trim();
        if (name && window.MagpieMobileHost && window.MagpieMobileHost.openPlugin) {
          window.MagpieMobileHost.openPlugin(name);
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
