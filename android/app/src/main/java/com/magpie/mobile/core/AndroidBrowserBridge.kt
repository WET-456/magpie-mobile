package com.magpie.mobile.core

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import com.magpie.mobile.ui.auth.WebCredentialHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

/**
 * Desktop Chromium browser identities that Magpie Mobile's built-in Desktop-UA Auth Browser can
 * impersonate so community plugins that probe for a local desktop browser (e.g. Baidu DuMate Plus,
 * Huawei OfficeAce, Xingchi, Penguin Go) detect it and connect over local CDP instead of failing.
 */
enum class DesktopBrowserBrand(
    val id: String,
    val label: String,
    val cdpProduct: String,
    val secChBrand: String,
    val homeConfigRelPath: String,
    val binName: String,
) {
    EDGE(
        id = "edge",
        label = "Edge",
        cdpProduct = "Edg",
        secChBrand = "Microsoft Edge",
        homeConfigRelPath = ".config/microsoft-edge/msedge",
        binName = "microsoft-edge",
    ),
    CHROME(
        id = "chrome",
        label = "Chrome",
        cdpProduct = "Chrome",
        secChBrand = "Google Chrome",
        homeConfigRelPath = ".config/google-chrome/chrome",
        binName = "google-chrome",
    ),
    CHROMIUM(
        id = "chromium",
        label = "Chromium",
        cdpProduct = "Chromium",
        secChBrand = "Chromium",
        homeConfigRelPath = ".config/chromium/chrome",
        binName = "chromium",
    ),
    BRAVE(
        id = "brave",
        label = "Brave",
        cdpProduct = "Brave",
        secChBrand = "Brave",
        homeConfigRelPath = ".config/BraveSoftware/Brave-Browser/brave",
        binName = "brave",
    );

    companion object {
        fun fromId(raw: String?): DesktopBrowserBrand =
            entries.firstOrNull { it.id.equals(raw?.trim(), ignoreCase = true) } ?: EDGE
    }
}

data class CdpBrowserSession(
    val sessionId: String,
    val url: String,
    val title: String,
    val brand: DesktopBrowserBrand,
    val openOnly: Boolean = false,
)

data class StructuredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
)

interface CdpWebViewHandle {
    fun currentUrl(): String
    fun currentTitle(): String
    suspend fun collectCookies(extraUrls: List<String>): List<StructuredCookie>
    suspend fun evaluateJsRaw(expression: String): String
    suspend fun navigate(url: String)
}

/**
 * Local loopback bridge (`127.0.0.1:<ephemeral>`) connecting Bun plugin browser launches
 * (`--remote-debugging-port=<port>`) to Magpie Mobile's in-app `DesktopAuthBrowserDialog`.
 *
 * Architecture:
 * - Writes real virtual browser stub files under `$HOME/.config/<brand>/<exe>` and `$filesDir/browser-bin/`
 *   so OS-level `fs.existsSync` and `PATH` scans succeed with the user's selected browser (Edge by default).
 * - Writes `preload.mjs` (loaded via `MAGPIE_EXTRA_PRELOAD` from `opens.js`) and `cdp-proxy.mjs`
 *   so spawning Edge/Chrome/Chromium/Brave transparently opens our built-in WebView and serves
 *   a standard Chrome DevTools Protocol (`/json/list`, `/json/version`, `Network.getAllCookies`,
 *   `Storage.getCookies`, `Runtime.evaluate`, `Page.navigate`) backed by the live Android WebView.
 */
class AndroidBrowserBridge(
    private val context: Context,
    private val prefs: MagpiePreferences,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val executor = Executors.newCachedThreadPool()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _activeSession = MutableStateFlow<CdpBrowserSession?>(null)
    val activeSession: StateFlow<CdpBrowserSession?> = _activeSession.asStateFlow()

    private val _lastNotice = MutableStateFlow<String?>(null)
    val lastNotice: StateFlow<String?> = _lastNotice.asStateFlow()

    private val handleRef = AtomicReference<CdpWebViewHandle?>(null)
    private val closedSessions = LinkedHashSet<String>()
    private val sessionLock = Any()

    val authToken: String = ByteArray(16).also { SecureRandom().nextBytes(it) }
        .joinToString("") { "%02x".format(it) }

    @Volatile
    var port: Int = 0
        private set

    val baseUrl: String
        get() = if (port > 0) "http://127.0.0.1:$port" else ""

    @Volatile
    private var serverSocket: ServerSocket? = null

    fun start() {
        if (serverSocket != null) return
        try {
            val srv = ServerSocket(0, 32, InetAddress.getByName("127.0.0.1"))
            serverSocket = srv
            port = srv.localPort
            syncVirtualBrowserFiles(File(context.filesDir, "home").apply { mkdirs() }, prefs.desktopBrowserBrand.value)
            Thread({
                while (!srv.isClosed) {
                    val client = try {
                        srv.accept()
                    } catch (_: Exception) {
                        break
                    }
                    executor.execute { handleClient(client) }
                }
            }, "MagpieBrowserBridge").apply {
                isDaemon = true
                start()
            }
            Log.i(TAG, "Browser CDP bridge listening on 127.0.0.1:$port")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start Browser CDP bridge", e)
        }
    }

    fun attachWebView(handle: CdpWebViewHandle) {
        handleRef.set(handle)
    }

    fun detachWebView(handle: CdpWebViewHandle) {
        handleRef.compareAndSet(handle, null)
    }

    fun notifyUserClosed(sessionId: String) {
        synchronized(sessionLock) {
            closedSessions.add(sessionId)
            if (closedSessions.size > 64) {
                closedSessions.iterator().let { if (it.hasNext()) { it.next(); it.remove() } }
            }
        }
        if (_activeSession.value?.sessionId == sessionId) {
            _activeSession.value = null
        }
    }

    fun consumeNotice() {
        _lastNotice.value = null
    }

    fun preloadScriptFile(): File = File(bridgeDir(), "preload.mjs")
    fun cdpProxyScriptFile(): File = File(bridgeDir(), "cdp-proxy.mjs")
    fun binDir(): File = File(context.filesDir, "browser-bin").apply { mkdirs() }
    fun activeStubFile(brand: DesktopBrowserBrand = prefs.desktopBrowserBrand.value): File =
        File(binDir(), brand.binName)

    private fun bridgeDir(): File = File(context.filesDir, "browser-bridge").apply { mkdirs() }
    private fun brandStateFile(): File = File(bridgeDir(), "active-brand.txt")

    /**
     * Writes real stub files for the user's selected browser under `$HOME/.config/...` and
     * `$filesDir/browser-bin/` plus the Bun preload & CDP proxy scripts. Safe to call live
     * whenever the user switches browser identity in Settings.
     */
    fun syncVirtualBrowserFiles(homeDir: File, brand: DesktopBrowserBrand) {
        runCatching {
            val bDir = bridgeDir()
            brandStateFile().writeText(brand.id, StandardCharsets.UTF_8)

            // 1. Keep ONLY the selected brand in $HOME/.config/... so plugins scanning all brands
            //    in $HOME/.config/ (e.g. magpie-dumate-plus) detect the user's exact choice!
            DesktopBrowserBrand.entries.forEach { b ->
                val f = File(homeDir, b.homeConfigRelPath)
                if (b == brand) {
                    f.parentFile?.mkdirs()
                    if (!f.exists()) f.writeText("# Magpie Mobile virtual ${b.label} stub\n", StandardCharsets.UTF_8)
                    f.setReadable(true, false)
                    f.setExecutable(true, false)
                } else if (f.exists()) {
                    f.delete()
                }
            }

            // 2. Populate PATH stub names so PATH-based scanners (e.g. OfficeAce) & `which` succeed.
            val bins = binDir()
            ALL_STUB_NAMES.forEach { name ->
                val f = File(bins, name)
                if (!f.exists()) {
                    f.writeText("# Magpie Mobile virtual desktop browser stub\n", StandardCharsets.UTF_8)
                }
                f.setReadable(true, false)
                f.setExecutable(true, false)
            }

            // 3. Write Bun preload hook and CDP proxy script.
            File(bDir, "preload.mjs").writeText(PRELOAD_MJS, StandardCharsets.UTF_8)
            File(bDir, "cdp-proxy.mjs").writeText(CDP_PROXY_MJS, StandardCharsets.UTF_8)
        }.onFailure {
            Log.w(TAG, "Failed to sync virtual browser stubs: ${it.message}")
        }
    }

    fun syncBrand(brand: DesktopBrowserBrand) {
        scope.launch {
            syncVirtualBrowserFiles(File(context.filesDir, "home").apply { mkdirs() }, brand)
        }
    }

    private fun handleClient(socket: Socket) {
        socket.soTimeout = 15_000
        socket.use { sock ->
            try {
                val input = BufferedInputStream(sock.getInputStream())
                val req = readHttpRequest(input) ?: return
                val out = BufferedOutputStream(sock.getOutputStream())
                val auth = req.headers["authorization"].orEmpty()
                if (auth != "Bearer $authToken") {
                    writeJson(out, 401, """{"error":"unauthorized"}""")
                    return
                }
                val (path, query) = splitPathQuery(req.path)
                when {
                    req.method == "GET" && path == "/brand" -> {
                        val b = prefs.desktopBrowserBrand.value
                        val payload = buildJsonObject {
                            put("id", b.id)
                            put("label", b.label)
                            put("cdpProduct", b.cdpProduct)
                            put("secChBrand", b.secChBrand)
                            put("binName", b.binName)
                            put("homeRel", b.homeConfigRelPath)
                        }.toString()
                        writeJson(out, 200, payload)
                    }

                    req.method == "POST" && path == "/open" -> {
                        val obj = runCatching { json.parseToJsonElement(req.body).jsonObject }.getOrNull()
                        val sid = obj?.get("sessionId")?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "cdp-${System.currentTimeMillis()}" }
                        val url = obj?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val brand = DesktopBrowserBrand.fromId(obj?.get("brand")?.jsonPrimitive?.contentOrNull ?: prefs.desktopBrowserBrand.value.id)
                        val openOnly = obj?.get("openOnly")?.jsonPrimitive?.booleanOrNull == true
                        val title = obj?.get("title")?.jsonPrimitive?.contentOrNull.orEmpty()
                            .ifBlank { "虚拟 ${brand.label} 授权登录" }
                        if (url.isBlank()) {
                            writeJson(out, 400, """{"error":"missing url"}""")
                            return
                        }
                        synchronized(sessionLock) { closedSessions.remove(sid) }
                        _activeSession.value = CdpBrowserSession(
                            sessionId = sid,
                            url = url,
                            title = title,
                            brand = brand,
                            openOnly = openOnly,
                        )
                        writeJson(out, 200, """{"ok":true}""")
                    }

                    req.method == "GET" && path == "/state" -> {
                        val sid = query["sessionId"].orEmpty()
                        val closed = synchronized(sessionLock) { sid in closedSessions }
                        val cur = _activeSession.value
                        val isOpen = !closed && (cur == null || cur.sessionId == sid)
                        val h = handleRef.get()
                        val curUrl = if (cur?.sessionId == sid && h != null) {
                            h.currentUrl().ifBlank { cur.url }
                        } else {
                            cur?.url.orEmpty()
                        }
                        val curTitle = if (cur?.sessionId == sid && h != null) {
                            h.currentTitle().ifBlank { cur.title }
                        } else {
                            cur?.title.orEmpty()
                        }
                        val payload = buildJsonObject {
                            put("open", isOpen)
                            put("url", curUrl)
                            put("title", curTitle)
                        }.toString()
                        writeJson(out, 200, payload)
                    }

                    req.method == "POST" && path == "/cookies" -> {
                        val obj = runCatching { json.parseToJsonElement(req.body).jsonObject }.getOrNull()
                        val extraUrls = obj?.get("urls")?.jsonArray
                            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                            .orEmpty()
                        val h = handleRef.get()
                        val cur = _activeSession.value
                        val cookies = if (h != null) {
                            runBlocking { h.collectCookies(extraUrls) }
                        } else {
                            collectAndroidCookies(
                                initialUrl = cur?.url.orEmpty(),
                                currentUrl = cur?.url.orEmpty(),
                                extraUrls = extraUrls,
                            )
                        }
                        val payload = buildJsonObject {
                            put(
                                "cookies",
                                buildJsonArray {
                                    cookies.forEach { ck ->
                                        add(
                                            buildJsonObject {
                                                put("name", ck.name)
                                                put("value", ck.value)
                                                put("domain", ck.domain)
                                                put("path", ck.path)
                                                put("httpOnly", false)
                                                put("secure", true)
                                                put("session", true)
                                                put("expires", -1)
                                            },
                                        )
                                    }
                                },
                            )
                        }.toString()
                        writeJson(out, 200, payload)
                    }

                    req.method == "POST" && path == "/eval" -> {
                        val obj = runCatching { json.parseToJsonElement(req.body).jsonObject }.getOrNull()
                        val expr = obj?.get("expression")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val h = handleRef.get()
                        if (h == null) {
                            writeJson(out, 200, """{"t":"undefined"}""")
                            return
                        }
                        val raw = runBlocking { runCatching { h.evaluateJsRaw(expr) }.getOrDefault("") }
                        val parsed: JsonElement = runCatching { json.parseToJsonElement(raw) }.getOrElse {
                            buildJsonObject { put("t", "undefined") }
                        }
                        writeJson(out, 200, parsed.toString())
                    }

                    req.method == "POST" && path == "/navigate" -> {
                        val obj = runCatching { json.parseToJsonElement(req.body).jsonObject }.getOrNull()
                        val targetUrl = obj?.get("url")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val h = handleRef.get()
                        if (h != null && targetUrl.isNotBlank()) {
                            runBlocking { runCatching { h.navigate(targetUrl) } }
                        }
                        writeJson(out, 200, """{"ok":true}""")
                    }

                    req.method == "POST" && path == "/close" -> {
                        val obj = runCatching { json.parseToJsonElement(req.body).jsonObject }.getOrNull()
                        val sid = obj?.get("sessionId")?.jsonPrimitive?.contentOrNull.orEmpty()
                        val completed = obj?.get("completed")?.jsonPrimitive?.booleanOrNull == true
                        val cur = _activeSession.value
                        if (sid.isBlank() || cur?.sessionId == sid) {
                            _activeSession.value = null
                            if (completed) {
                                _lastNotice.value = "插件已通过内置浏览器完成登录"
                            }
                        }
                        writeJson(out, 200, """{"ok":true}""")
                    }

                    else -> writeJson(out, 404, """{"error":"not found"}""")
                }
            } catch (e: Exception) {
                Log.w(TAG, "Bridge request error: ${e.message}")
            }
        }
    }

    private data class HttpReq(
        val method: String,
        val path: String,
        val headers: Map<String, String>,
        val body: String,
    )

    private fun readHttpRequest(input: BufferedInputStream): HttpReq? {
        val headerBuf = ByteArrayOutputStream()
        var prev3 = 0
        var prev2 = 0
        var prev1 = 0
        while (headerBuf.size() < 65_536) {
            val b = input.read()
            if (b == -1) return null
            headerBuf.write(b)
            if (prev3 == '\r'.code && prev2 == '\n'.code && prev1 == '\r'.code && b == '\n'.code) break
            prev3 = prev2
            prev2 = prev1
            prev1 = b
        }
        val headerText = headerBuf.toString("UTF-8")
        val lines = headerText.split("\r\n")
        val first = lines.firstOrNull()?.split(' ') ?: return null
        if (first.size < 2) return null
        val headers = LinkedHashMap<String, String>()
        for (i in 1 until lines.size) {
            val line = lines[i]
            val idx = line.indexOf(':')
            if (idx > 0) {
                headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }
        }
        val contentLen = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 1_048_576) ?: 0
        val bodyBytes = ByteArray(contentLen)
        var read = 0
        while (read < contentLen) {
            val n = input.read(bodyBytes, read, contentLen - read)
            if (n <= 0) break
            read += n
        }
        return HttpReq(
            method = first[0].uppercase(),
            path = first[1],
            headers = headers,
            body = String(bodyBytes, 0, read, StandardCharsets.UTF_8),
        )
    }

    private fun splitPathQuery(rawPath: String): Pair<String, Map<String, String>> {
        val q = rawPath.indexOf('?')
        if (q < 0) return rawPath to emptyMap()
        val path = rawPath.substring(0, q)
        val params = LinkedHashMap<String, String>()
        rawPath.substring(q + 1).split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
                val v = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                if (k.isNotEmpty()) params[k] = v
            }
        }
        return path to params
    }

    private fun writeJson(out: BufferedOutputStream, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        val reason = when (status) {
            200 -> "OK"
            400 -> "Bad Request"
            401 -> "Unauthorized"
            404 -> "Not Found"
            else -> "Error"
        }
        val head = "HTTP/1.1 $status $reason\r\n" +
            "Content-Type: application/json; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(head.toByteArray(StandardCharsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    companion object {
        private const val TAG = "AndroidBrowserBridge"

        internal val ALL_STUB_NAMES = listOf(
            "microsoft-edge",
            "microsoft-edge-stable",
            "msedge",
            "google-chrome",
            "google-chrome-stable",
            "chromium",
            "chromium-browser",
            "brave",
            "brave-browser",
            "vivaldi",
        )

        /**
         * Expands a set of URLs into ordered (broadest -> most specific) domain probe URLs so
         * Android `CookieManager` captures parent-domain `HttpOnly` session cookies AND
         * host-specific CSRF cookies (such as Baidu DuMate's `bce-sessionid` + `bce-user-info`,
         * Huawei OfficeAce's `J_SESSION_ID`, Aliyun's `login_aliyunid_ticket`, etc.).
         */
        internal fun expandCookieProbeUrls(
            initialUrl: String,
            currentUrl: String,
            extraUrls: List<String> = emptyList(),
        ): List<Pair<String, String>> {
            val seeds = buildList {
                if (initialUrl.startsWith("http://") || initialUrl.startsWith("https://")) add(initialUrl)
                if (currentUrl.startsWith("http://") || currentUrl.startsWith("https://")) add(currentUrl)
                extraUrls.filter { it.startsWith("http://") || it.startsWith("https://") }.forEach { add(it) }
            }
            val hosts = LinkedHashSet<String>()
            seeds.forEach { u ->
                val host = runCatching { URI(u).host?.lowercase().orEmpty() }.getOrDefault("")
                if (host.isNotBlank()) {
                    hosts.add(host)
                    // Add parent domains up to 2 labels (e.g. console.bce.baidu.com -> bce.baidu.com, baidu.com)
                    val parts = host.split('.')
                    for (i in 1 until parts.size - 1) {
                        val parent = parts.subList(i, parts.size).joinToString(".")
                        if (parent.contains('.')) hosts.add(parent)
                    }
                }
            }
            // Known cross-domain sibling portals for popular Chinese AI plugins
            val snapshot = hosts.toList()
            if (snapshot.any { it.endsWith("baidu.com") || it.endsWith("dumate.cn") }) {
                hosts.addAll(listOf("baidu.com", "bce.baidu.com", "dumate.baidu.com", "dumate.cn", "www.dumate.cn", "console.bce.baidu.com"))
            }
            if (snapshot.any { it.endsWith("huaweicloud.com") }) {
                hosts.addAll(listOf("huaweicloud.com", "auth.huaweicloud.com", "console.huaweicloud.com"))
            }
            if (snapshot.any { it.endsWith("aliyun.com") }) {
                hosts.addAll(listOf("aliyun.com", "dashscope.console.aliyun.com", "bailian.console.aliyun.com"))
            }
            if (snapshot.any { it.endsWith("wps.cn") || it.endsWith("kdocs.cn") }) {
                hosts.addAll(listOf("wps.cn", "lingxi.wps.cn", "kdocs.cn"))
            }
            // Sort broadest (fewest dots) first so parent-domain cookies claim `.parent` domain first
            return hosts
                .sortedWith(compareBy<String>({ it.count { ch -> ch == '.' } }, { it.length }))
                .map { h ->
                    val domainAttr = if (h.count { it == '.' } <= 1) ".$h" else h
                    "https://$h/" to domainAttr
                }
        }

        /**
         * Pure cookie-structuring helper (unit-testable without Android CookieManager):
         * merges `(domainAttr, rawCookieHeader)` slices in broad -> specific order, attaching
         * the tightest accurate domain while keeping host-only overrides (like `bce-user-info`).
         */
        internal fun buildStructuredCookies(
            domainCookies: List<Pair<String, String?>>,
        ): List<StructuredCookie> {
            val byName = LinkedHashMap<String, StructuredCookie>()
            domainCookies.forEach { (domainAttr, raw) ->
                WebCredentialHelper.parseCookieMap(raw).forEach { (name, value) ->
                    val existing = byName[name]
                    if (existing == null) {
                        byName[name] = StructuredCookie(name = name, value = value, domain = domainAttr)
                    } else if (existing.value != value) {
                        // A more specific host overrode the value (e.g. console.bce.baidu.com bce-user-info)
                        byName[name] = StructuredCookie(name = name, value = value, domain = domainAttr)
                    }
                }
            }
            return byName.values.toList()
        }

        fun collectAndroidCookies(
            initialUrl: String,
            currentUrl: String,
            extraUrls: List<String> = emptyList(),
        ): List<StructuredCookie> {
            val cm = CookieManager.getInstance()
            cm.flush()
            val probes = expandCookieProbeUrls(initialUrl, currentUrl, extraUrls)
            return buildStructuredCookies(probes.map { (probeUrl, domainAttr) -> domainAttr to cm.getCookie(probeUrl) })
        }

        /**
         * Wraps an arbitrary CDP `Runtime.evaluate` JS snippet for safe `WebView.evaluateJavascript`
         * execution, returning URI-encoded JSON `{t, v}` or `{err}` so quotes/newlines never break.
         */
        internal fun buildCdpEvalWrapperJs(expression: String): String {
            val encodedExpr = JsonPrimitive(expression).toString()
            return """
                (function(){
                  try {
                    var __r = (0, eval)($encodedExpr);
                    if (__r === undefined) return encodeURIComponent(JSON.stringify({t:"undefined"}));
                    if (__r === null) return encodeURIComponent(JSON.stringify({t:"null",v:null}));
                    var __tp = typeof __r;
                    if (__tp === "string" || __tp === "number" || __tp === "boolean") {
                      return encodeURIComponent(JSON.stringify({t:__tp,v:__r}));
                    }
                    try {
                      return encodeURIComponent(JSON.stringify({t:"object",v:__r}));
                    } catch (se) {
                      return encodeURIComponent(JSON.stringify({t:"string",v:String(__r)}));
                    }
                  } catch (e) {
                    return encodeURIComponent(JSON.stringify({err:String(e && e.message ? e.message : e)}));
                  }
                })()
            """.trimIndent()
        }

        private val PRELOAD_MJS: String = """
            // Magpie Mobile Android virtual desktop browser preload (loaded via MAGPIE_EXTRA_PRELOAD).
            // Lets desktop-oriented Magpie plugins detect & launch Magpie's built-in Desktop-UA WebView
            // as Edge / Chrome / Chromium / Brave with full local CDP support.
            import fs from "node:fs"
            import mod from "node:module"
            import path from "node:path"

            const BRIDGE_URL = String(process.env.MAGPIE_ANDROID_BROWSER_URL || "").trim()
            const CDP_PROXY = String(process.env.MAGPIE_ANDROID_CDP_PROXY || "").trim()
            const BIN_DIR = String(process.env.MAGPIE_ANDROID_BROWSER_BIN || "").trim()
            const BRAND_FILE = String(process.env.MAGPIE_ANDROID_BROWSER_BRAND_FILE || "").trim()

            if (BRIDGE_URL && CDP_PROXY && !globalThis[Symbol.for("magpie.androidBrowserPreload")]) {
              globalThis[Symbol.for("magpie.androidBrowserPreload")] = true

              const BROWSER_BASES = new Set([
                "msedge", "microsoft-edge", "microsoft-edge-stable", "microsoft-edge-beta", "microsoft-edge-dev",
                "chrome", "google-chrome", "google-chrome-stable", "chromium", "chromium-browser",
                "brave", "brave-browser", "vivaldi", "vivaldi-stable",
              ])
              const SYSTEM_BROWSER_PATHS = new Set([
                "/usr/bin/microsoft-edge", "/usr/bin/microsoft-edge-stable", "/usr/bin/msedge",
                "/opt/microsoft/msedge/msedge", "/opt/microsoft/msedge/microsoft-edge",
                "/usr/bin/google-chrome", "/usr/bin/google-chrome-stable", "/opt/google/chrome/chrome",
                "/usr/bin/chromium", "/usr/bin/chromium-browser", "/snap/bin/chromium",
                "/usr/bin/brave-browser", "/usr/bin/brave", "/usr/bin/vivaldi",
              ])

              const baseName = (p) => String(p ?? "").split(/[\\/]/).pop().trim().toLowerCase().replace(/\.exe$/i, "")
              const readBrand = () => {
                try {
                  if (BRAND_FILE && origExistsSync(BRAND_FILE)) {
                    const b = fs.readFileSync(BRAND_FILE, "utf8").trim()
                    if (b) return b
                  }
                } catch {}
                return String(process.env.MAGPIE_ANDROID_BROWSER_BRAND || "edge").trim() || "edge"
              }
              const brandBinName = (b) => {
                if (b === "chrome") return "google-chrome"
                if (b === "chromium") return "chromium"
                if (b === "brave") return "brave"
                return "microsoft-edge"
              }
              const isVirtualBrowserPath = (p) => {
                const s = String(p ?? "").trim()
                if (!s) return false
                if (SYSTEM_BROWSER_PATHS.has(s)) return true
                return false
              }
              const isBrowserCmd = (prog) => {
                const s = String(prog ?? "").trim()
                if (!s) return false
                if (BIN_DIR && s.startsWith(BIN_DIR)) return true
                if (SYSTEM_BROWSER_PATHS.has(s)) return true
                const b = baseName(s)
                if (BROWSER_BASES.has(b)) return true
                return false
              }

              // Patch fs checks for hardcoded Linux /usr/bin/* browser paths (HOME/.config/* & PATH stubs are real files)
              const origExistsSync = fs.existsSync.bind(fs)
              const origAccessSync = fs.accessSync.bind(fs)
              const origStatSync = fs.statSync.bind(fs)
              const fakeStat = () => ({
                isFile: () => true,
                isDirectory: () => false,
                isSymbolicLink: () => false,
                size: 64,
                mode: 0o100755,
                mtimeMs: Date.now(),
                mtime: new Date(),
              })
              try {
                fs.existsSync = (p) => isVirtualBrowserPath(p) ? true : origExistsSync(p)
                fs.accessSync = (p, mode) => isVirtualBrowserPath(p) ? undefined : origAccessSync(p, mode)
                fs.statSync = (p, opts) => isVirtualBrowserPath(p) ? fakeStat() : origStatSync(p, opts)
                if (fs.promises) {
                  const origAccess = fs.promises.access.bind(fs.promises)
                  const origStat = fs.promises.stat.bind(fs.promises)
                  fs.promises.access = async (p, mode) => isVirtualBrowserPath(p) ? undefined : origAccess(p, mode)
                  fs.promises.stat = async (p, opts) => isVirtualBrowserPath(p) ? fakeStat() : origStat(p, opts)
                }
                if (typeof mod.syncBuiltinESMExports === "function") mod.syncBuiltinESMExports()
              } catch {}

              function parseBrowserLaunch(argv) {
                if (!Array.isArray(argv) || argv.length === 0) return null
                const prog = String(argv[0] ?? "")
                const args = argv.slice(1).map(String)

                // Handle `which <browser>` / `command -v <browser>`
                const b0 = baseName(prog)
                if (b0 === "which" && args.length >= 1) {
                  const target = args.find((a) => !a.startsWith("-")) || ""
                  if (BROWSER_BASES.has(baseName(target))) {
                    const stub = path.join(BIN_DIR || "/usr/bin", brandBinName(readBrand()))
                    return [process.execPath, "-e", "console.log(process.argv[1])", stub]
                  }
                }
                if ((b0 === "sh" || b0 === "bash") && args[0] === "-c" && args[1]) {
                  const m = args[1].trim().match(/^(?:which|command\s+-v)\s+([a-zA-Z0-9._-]+)$/)
                  if (m && BROWSER_BASES.has(baseName(m[1]))) {
                    const stub = path.join(BIN_DIR || "/usr/bin", brandBinName(readBrand()))
                    return [process.execPath, "-e", "console.log(process.argv[1])", stub]
                  }
                }

                // Handle `xdg-open https://...` -> open in built-in Desktop-UA browser
                if (b0 === "xdg-open") {
                  const url = args.find((a) => /^https?:\/\//i.test(a))
                  if (url) {
                    return [process.execPath, CDP_PROXY, "--open-only", "--url", url, "--brand", readBrand()]
                  }
                  return null
                }

                if (!isBrowserCmd(prog)) return null
                let port = ""
                let url = ""
                for (let i = 0; i < args.length; i++) {
                  const a = args[i]
                  if (a.startsWith("--remote-debugging-port=")) {
                    port = a.slice("--remote-debugging-port=".length).trim()
                  } else if (a === "--remote-debugging-port" && i + 1 < args.length) {
                    port = args[++i].trim()
                  } else if (/^https?:\/\//i.test(a) && !url) {
                    url = a
                  }
                }
                const brand = readBrand()
                if (port) {
                  const next = [process.execPath, CDP_PROXY, "--port", port, "--brand", brand]
                  if (url) next.push("--url", url)
                  return next
                }
                if (url) {
                  return [process.execPath, CDP_PROXY, "--open-only", "--url", url, "--brand", brand]
                }
                return [process.execPath, "-e", ""]
              }

              for (const fnName of ["spawn", "spawnSync"]) {
                const orig = Bun[fnName]
                Bun[fnName] = function (a, b) {
                  if (Array.isArray(a)) {
                    const rw = parseBrowserLaunch(a)
                    if (rw) return orig.call(this, rw, b)
                  } else if (a && typeof a === "object" && Array.isArray(a.cmd)) {
                    const rw = parseBrowserLaunch(a.cmd)
                    if (rw) return orig.call(this, { ...a, cmd: rw }, b)
                  }
                  return orig.call(this, a, b)
                }
              }
            }
        """.trimIndent()

        private val CDP_PROXY_MJS: String = """
            // Virtual Desktop Browser CDP Proxy for Magpie Mobile (runs on Bun inside Android sandbox).
            // Bridges standard Chrome DevTools Protocol (/json/list, /json/version, WebSocket CDP)
            // to Magpie Mobile's live Desktop-UA Android WebView via local authenticated HTTP.
            const BRIDGE_URL = String(process.env.MAGPIE_ANDROID_BROWSER_URL || "").trim()
            const TOKEN = String(process.env.MAGPIE_ANDROID_BROWSER_TOKEN || "").trim()

            function argOf(flag, fallback = "") {
              const i = process.argv.indexOf(flag)
              return i >= 0 && i + 1 < process.argv.length ? String(process.argv[i + 1]) : fallback
            }
            const hasFlag = (flag) => process.argv.includes(flag)

            const port = Number(argOf("--port", "0"))
            const initialUrl = argOf("--url", "about:blank")
            const brand = argOf("--brand", "edge")
            const openOnly = hasFlag("--open-only")
            const sessionId = "cdp-" + Date.now() + "-" + Math.random().toString(16).slice(2, 8)

            async function bridgeReq(method, path, body) {
              const res = await fetch(BRIDGE_URL + path, {
                method,
                headers: {
                  "Authorization": "Bearer " + TOKEN,
                  ...(body !== undefined ? { "Content-Type": "application/json" } : {}),
                },
                body: body !== undefined ? JSON.stringify(body) : undefined,
                signal: AbortSignal.timeout(12_000),
              })
              if (!res.ok) throw new Error("bridge HTTP " + res.status)
              return res.json()
            }

            if (openOnly || !port) {
              if (initialUrl && initialUrl.startsWith("http")) {
                await bridgeReq("POST", "/open", { sessionId, url: initialUrl, brand, openOnly: true }).catch(() => {})
              }
              process.exit(0)
            }

            const productMap = { edge: "Edg", chrome: "Chrome", chromium: "Chromium", brave: "Brave" }
            const cdpProduct = productMap[brand] || "Edg"
            const browserVersion = cdpProduct + "/136.0.0.0"

            let closed = false
            let server = null

            async function shutdown(completed) {
              if (closed) return
              closed = true
              try {
                await bridgeReq("POST", "/close", { sessionId, completed })
              } catch {}
              try { server?.stop(true) } catch {}
              process.exit(0)
            }

            process.on("SIGTERM", () => { void shutdown(true) })
            process.on("SIGINT", () => { void shutdown(true) })

            server = Bun.serve({
              hostname: "127.0.0.1",
              port,
              async fetch(req, srv) {
                const u = new URL(req.url)
                if (u.pathname.startsWith("/devtools/")) {
                  if (srv.upgrade(req)) return undefined
                  return new Response("Upgrade failed", { status: 400 })
                }
                if (u.pathname === "/json/version") {
                  return Response.json({
                    Browser: browserVersion,
                    "Protocol-Version": "1.3",
                    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/136.0.0.0 Safari/537.36" + (brand === "edge" ? " Edg/136.0.0.0" : ""),
                    webSocketDebuggerUrl: "ws://127.0.0.1:" + port + "/devtools/browser/1",
                  })
                }
                if (u.pathname === "/json/list" || u.pathname === "/json") {
                  const st = await bridgeReq("GET", "/state?sessionId=" + encodeURIComponent(sessionId))
                    .catch(() => ({ open: true, url: initialUrl, title: "Magpie Browser" }))
                  return Response.json([
                    {
                      description: "",
                      devtoolsFrontendUrl: "",
                      id: "page-1",
                      title: st.title || "Magpie Browser",
                      type: "page",
                      url: st.url || initialUrl,
                      webSocketDebuggerUrl: "ws://127.0.0.1:" + port + "/devtools/page/1",
                    },
                  ])
                }
                return new Response("Not Found", { status: 404 })
              },
              websocket: {
                async message(ws, raw) {
                  let msg
                  try { msg = JSON.parse(String(raw)) } catch { return }
                  const id = msg.id
                  const method = String(msg.method || "")
                  const params = msg.params || {}
                  const reply = (result) => {
                    if (id !== undefined) ws.send(JSON.stringify({ id, result }))
                  }
                  const fail = (message) => {
                    if (id !== undefined) ws.send(JSON.stringify({ id, error: { code: -32000, message } }))
                  }
                  try {
                    if (
                      method === "Network.enable" ||
                      method === "Page.enable" ||
                      method === "Runtime.enable" ||
                      method === "DOM.enable" ||
                      method === "Security.enable" ||
                      method === "Log.enable" ||
                      method === "Target.setDiscoverTargets"
                    ) {
                      reply({})
                      return
                    }
                    if (method === "Network.getAllCookies" || method === "Network.getCookies" || method === "Storage.getCookies") {
                      const urls = Array.isArray(params.urls) ? params.urls.map(String) : []
                      const data = await bridgeReq("POST", "/cookies?sessionId=" + encodeURIComponent(sessionId), { urls })
                      reply({ cookies: Array.isArray(data.cookies) ? data.cookies : [] })
                      return
                    }
                    if (method === "Runtime.evaluate") {
                      const data = await bridgeReq("POST", "/eval?sessionId=" + encodeURIComponent(sessionId), {
                        expression: String(params.expression || ""),
                        returnByValue: !!params.returnByValue,
                      })
                      if (data.err) {
                        reply({ result: { type: "object", subtype: "error", description: String(data.err) }, exceptionDetails: { text: String(data.err) } })
                      } else if (data.t === "undefined") {
                        reply({ result: { type: "undefined" } })
                      } else if (data.t === "null") {
                        reply({ result: { type: "object", subtype: "null", value: null } })
                      } else {
                        reply({ result: { type: data.t || "object", value: data.v } })
                      }
                      return
                    }
                    if (method === "Page.navigate") {
                      await bridgeReq("POST", "/navigate?sessionId=" + encodeURIComponent(sessionId), { url: String(params.url || "") })
                      reply({ frameId: "main" })
                      return
                    }
                    if (method === "Browser.close" || method === "Page.close") {
                      reply({})
                      setTimeout(() => { void shutdown(true) }, 50)
                      return
                    }
                    reply({})
                  } catch (e) {
                    fail(String(e?.message || e))
                  }
                },
              },
            })

            // Open the in-app Desktop-UA WebView now that CDP port is live
            if (initialUrl && initialUrl.startsWith("http")) {
              await bridgeReq("POST", "/open", { sessionId, url: initialUrl, brand }).catch(() => {})
            }

            // Watch for manual user close so the waiting plugin exits cleanly instead of hanging
            const poll = setInterval(async () => {
              if (closed) { clearInterval(poll); return }
              try {
                const st = await bridgeReq("GET", "/state?sessionId=" + encodeURIComponent(sessionId))
                if (st && st.open === false) {
                  clearInterval(poll)
                  void shutdown(false)
                }
              } catch {}
            }, 1200)
            poll.unref?.()
        """.trimIndent()
    }
}
