package com.magpie.mobile.core

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class MagpieDaemonManager(
    private val context: Context,
    private val prefs: MagpiePreferences,
    private val browserBridge: AndroidBrowserBridge? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val logRing = ArrayDeque<String>(MAX_LOG_LINES)

    private val _status = MutableStateFlow(
        DaemonStatus(
            phase = DaemonPhase.STOPPED,
            gatewayUrl = localGatewayUrl(),
            webUrl = localWebUrl(),
            webPort = prefs.webPort,
            webKey = prefs.webKey,
            hasBun = hasBundledBun(),
            isRemote = prefs.runMode.value == RunMode.REMOTE,
        )
    )
    val status: StateFlow<DaemonStatus> = _status.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private var process: Process? = null
    private var monitorJob: Job? = null
    private var stopRequested = false
    private var restartAttempt = 0

    @Volatile
    var activeSystemProxy: String = ""
        private set

    @Volatile
    var unexpectedExitCount: Int = 0
        private set

    fun currentSystemProxy(): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return ""
        val proxy = cm.defaultProxy ?: return ""
        val host = proxy.host
        return if (!host.isNullOrBlank() && proxy.port > 0) "http://$host:${proxy.port}" else ""
    }

    private val probeClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(2, TimeUnit.SECONDS)
        .build()

    fun hasBundledBun(): Boolean {
        val bun = File(context.applicationInfo.nativeLibraryDir, "libmagpie_bun.so")
        return bun.exists() && bun.canExecute()
    }

    fun localGatewayUrl(): String = "http://127.0.0.1:${prefs.gatewayPort}"
    fun localWebUrl(): String = "http://127.0.0.1:${prefs.webPort}"

    fun activeWebUrl(): String =
        if (prefs.runMode.value == RunMode.REMOTE && prefs.remoteUrl.isNotBlank()) prefs.remoteUrl else localWebUrl()

    fun activeWebPort(): Int {
        if (prefs.runMode.value == RunMode.REMOTE && prefs.remoteUrl.isNotBlank()) {
            return runCatching { java.net.URI(prefs.remoteUrl).port }
                .getOrNull()
                ?.takeIf { it > 0 }
                ?: if (prefs.remoteUrl.startsWith("https://")) 443 else 80
        }
        return prefs.webPort
    }

    fun activeWebKey(): String =
        if (prefs.runMode.value == RunMode.REMOTE && prefs.remoteUrl.isNotBlank()) prefs.remoteKey else prefs.webKey

    fun startIfNeeded() {
        if (prefs.runMode.value == RunMode.REMOTE) {
            stop()
            _status.value = DaemonStatus(
                phase = DaemonPhase.RUNNING,
                gatewayUrl = prefs.remoteUrl,
                webUrl = prefs.remoteUrl,
                webPort = activeWebPort(),
                webKey = prefs.remoteKey,
                hasBun = false,
                isRemote = true,
            )
            return
        }
        synchronized(lock) {
            if (process?.isAlive == true || monitorJob?.isActive == true) return
            stopRequested = false
            restartAttempt = 0
            monitorJob = scope.launch { runLoop() }
        }
    }

    fun restart() {
        appendLog("[android] restarting Magpie daemon...")
        stop()
        startIfNeeded()
    }

    fun stop() {
        val toKill: Process?
        synchronized(lock) {
            stopRequested = true
            monitorJob?.cancel()
            monitorJob = null
            toKill = process
            process = null
        }
        runCatching {
            toKill?.destroy()
            if (toKill?.waitFor(2, TimeUnit.SECONDS) == false) {
                toKill.destroyForcibly()
            }
        }
        _status.value = _status.value.copy(
            phase = DaemonPhase.STOPPED,
            error = null,
        )
    }

    fun clearLogs() {
        synchronized(logRing) {
            logRing.clear()
            _logs.value = emptyList()
        }
    }

    fun appendLog(line: String) {
        Log.d(TAG, line)
        synchronized(logRing) {
            if (logRing.size >= MAX_LOG_LINES) logRing.removeFirst()
            logRing.addLast(line)
            _logs.value = logRing.toList()
        }
    }

    private suspend fun runLoop() {
        while (scope.isActive && !stopRequested) {
            val gwPort = prefs.gatewayPort
            val webPort = prefs.webPort
            val webKey = prefs.webKey
            val gwUrl = "http://127.0.0.1:$gwPort"
            val webUrl = "http://127.0.0.1:$webPort"
            val bunFile = File(context.applicationInfo.nativeLibraryDir, "libmagpie_bun.so")
            val bunEnabled = bunFile.exists()

            _status.value = DaemonStatus(
                phase = DaemonPhase.STARTING,
                gatewayUrl = gwUrl,
                webUrl = webUrl,
                webPort = webPort,
                webKey = webKey,
                hasBun = bunEnabled,
                isRemote = false,
            )

            val coreBin = File(context.applicationInfo.nativeLibraryDir, "libmagpie.so")
            if (!coreBin.exists()) {
                val msg = "Core binary missing: ${coreBin.absolutePath}"
                appendLog("[android] ERROR: $msg")
                _status.value = _status.value.copy(phase = DaemonPhase.ERROR, error = msg)
                return
            }

            val proc = try {
                startProcess(coreBin, bunFile, bunEnabled, webPort, webKey)
            } catch (e: Exception) {
                val msg = e.message ?: e.javaClass.simpleName
                appendLog("[android] ERROR starting libmagpie.so: $msg")
                _status.value = _status.value.copy(phase = DaemonPhase.ERROR, error = msg)
                delay(backoffMs())
                continue
            }

            synchronized(lock) { process = proc }

            val stdoutJob = scope.launch {
                runCatching {
                    BufferedReader(InputStreamReader(proc.inputStream)).useLines { lines ->
                        lines.forEach { appendLog(it) }
                    }
                }
            }

            val ready = waitUntilReady(webUrl, webPort, webKey, proc)
            if (ready) {
                restartAttempt = 0
                _status.value = _status.value.copy(
                    phase = DaemonPhase.RUNNING,
                    error = null,
                    startedAtMillis = System.currentTimeMillis(),
                )
                appendLog("[android] gateway ready at $gwUrl (web=$webUrl, bun=${if (bunEnabled) "bundled" else "none"})")
            }

            val exitCode = runCatching { proc.waitFor() }.getOrDefault(-1)
            stdoutJob.cancel()
            synchronized(lock) {
                if (process === proc) process = null
            }

            if (stopRequested) break

            unexpectedExitCount++
            val err = "Core exited with code $exitCode"
            appendLog("[android] $err (unexpected #$unexpectedExitCount — 若在后台发生，请在系统设置开启「无限制电池 + 锁定后台」)")
            _status.value = _status.value.copy(phase = DaemonPhase.ERROR, error = err)
            val wait = backoffMs()
            appendLog("[android] retrying in ${wait / 1000}s...")
            delay(wait)
        }
    }

    private fun startProcess(
        coreBin: File,
        bunFile: File,
        bunEnabled: Boolean,
        webPort: Int,
        webKey: String,
    ): Process {
        val homeDir = File(context.filesDir, "home").apply { mkdirs() }
        val configDir = File(context.filesDir, "config").apply { mkdirs() }
        val stateDir = File(context.filesDir, "state").apply { mkdirs() }
        val cacheDir = File(context.cacheDir, "magpie").apply { mkdirs() }
        val tmpDir = File(context.cacheDir, "tmp").apply { mkdirs() }

        val webBindHost = if (prefs.lanWebAccess) "0.0.0.0" else "127.0.0.1"
        val pb = ProcessBuilder(
            coreBin.absolutePath,
            "serve",
            "--web=$webBindHost:$webPort",
        )
        pb.directory(homeDir)
        pb.redirectErrorStream(true)

        val env = pb.environment()
        env["HOME"] = homeDir.absolutePath
        env["XDG_CONFIG_HOME"] = configDir.absolutePath
        env["XDG_DATA_HOME"] = File(context.filesDir, "data").apply { mkdirs() }.absolutePath
        env["XDG_CACHE_HOME"] = cacheDir.absolutePath
        env["XDG_STATE_HOME"] = stateDir.absolutePath
        env["TMPDIR"] = tmpDir.absolutePath
        // Go core's settings.json owns gateway port and LAN binding (default 127.0.0.1:3425)
        // so POST /api/settings/port and POST /api/settings/lan work live without MAGPIE_ADDR overriding them.
        env.remove("MAGPIE_ADDR")
        env["MAGPIE_WEB_KEY"] = webKey
        env["MAGPIE_ANDROID_APP"] = "1"
        env["BROWSER"] = "none"
        val budgets = computeAndroidMemoryBudgets(deviceTotalRamBytes())
        env["GOMEMLIMIT"] = "${budgets.goMemLimitMiB}MiB"
        env["MAGPIE_BUN_HEAVY_MB"] = budgets.bunHeavyMb.toString()
        env["BUN_CONFIG_DNS_TIME_TO_LIVE_SECONDS"] = "120"
        env["MAGPIE_BUN"] = if (bunEnabled) bunFile.absolutePath else "none"

        // Wire virtual desktop browser (Edge / Chrome / Chromium / Brave) + local CDP bridge so
        // plugins that probe for a desktop browser automatically open Magpie's in-app WebView.
        browserBridge?.let { bridge ->
            val brand = prefs.desktopBrowserBrand.value
            bridge.syncVirtualBrowserFiles(homeDir, brand)
            val stubPath = bridge.activeStubFile(brand).absolutePath
            val binPath = bridge.binDir().absolutePath
            val curPath = env["PATH"].orEmpty().ifBlank { "/system/bin:/vendor/bin" }
            env["PATH"] = "$binPath:$curPath"
            env["MAGPIE_EXTRA_PRELOAD"] = bridge.preloadScriptFile().absolutePath
            env["MAGPIE_ANDROID_CDP_PROXY"] = bridge.cdpProxyScriptFile().absolutePath
            env["MAGPIE_ANDROID_BROWSER_BIN"] = binPath
            env["MAGPIE_ANDROID_BROWSER_BRAND"] = brand.id
            env["MAGPIE_ANDROID_BROWSER_BRAND_FILE"] = File(bridge.preloadScriptFile().parentFile, "active-brand.txt").absolutePath
            if (bridge.baseUrl.isNotBlank()) {
                env["MAGPIE_ANDROID_BROWSER_URL"] = bridge.baseUrl
                env["MAGPIE_ANDROID_BROWSER_TOKEN"] = bridge.authToken
            }
            env["CHROME_PATH"] = stubPath
            env["PUPPETEER_EXECUTABLE_PATH"] = stubPath
            env["PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH"] = stubPath
            env["XINGCHI_BROWSER"] = stubPath
        }

        val caPath = AndroidCaExporter.ensureBundle(context)
        if (!caPath.isNullOrBlank()) {
            env["SSL_CERT_FILE"] = caPath
            env["NODE_USE_SYSTEM_CA"] = "1"
            // Bun 1.5.0 loads SSL_CERT_FILE via NODE_USE_SYSTEM_CA=1; avoid setting
            // NODE_EXTRA_CA_CERTS to the same file so Bun doesn't parse ~150+ certs twice.
            env.remove("NODE_EXTRA_CA_CERTS")
        }

        // Propagate Android Wi-Fi/VPN system HTTP proxy if configured.
        val proxyUrl = currentSystemProxy()
        activeSystemProxy = proxyUrl
        if (proxyUrl.isNotBlank()) {
            env["HTTP_PROXY"] = proxyUrl
            env["HTTPS_PROXY"] = proxyUrl
            env["http_proxy"] = proxyUrl
            env["https_proxy"] = proxyUrl
            env["NO_PROXY"] = "127.0.0.1,localhost"
            env["no_proxy"] = "127.0.0.1,localhost"
            appendLog("[android] using system proxy $proxyUrl")
        }

        appendLog("[android] launching ${coreBin.name} serve --web=$webBindHost:$webPort (MAGPIE_BUN=${env["MAGPIE_BUN"]})")
        return pb.start()
    }

    private suspend fun waitUntilReady(webUrl: String, webPort: Int, webKey: String, proc: Process): Boolean {
        val cookie = "magpie_web_$webPort=$webKey"
        repeat(60) {
            if (!proc.isAlive || stopRequested) return false
            try {
                val req = Request.Builder()
                    .url("$webUrl/api/settings")
                    .header("Cookie", cookie)
                    .get()
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        return true
                    }
                }
            } catch (_: Exception) {
                // Still booting
            }
            delay(250)
        }
        return false
    }

    private fun deviceTotalRamBytes(): Long = runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return@runCatching 0L
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        info.totalMem
    }.getOrDefault(0L)

    private fun backoffMs(): Long {
        val steps = longArrayOf(1000L, 2000L, 5000L, 10000L, 20000L)
        val idx = restartAttempt.coerceAtMost(steps.lastIndex)
        restartAttempt++
        return steps[idx]
    }

    companion object {
        private const val TAG = "MagpieDaemon"
        private const val MAX_LOG_LINES = 300
    }
}

internal data class AndroidMemoryBudgets(
    val goMemLimitMiB: Int,
    val bunHeavyMb: Int,
)

/**
 * Scales Go's GOMEMLIMIT and Bun's recycle threshold with device RAM so flagship phones
 * (8-24 GB RAM) don't thrash GC or recycle warm Bun plugin hosts during long conversations.
 */
internal fun computeAndroidMemoryBudgets(totalRamBytes: Long): AndroidMemoryBudgets {
    val totalGiB = totalRamBytes / (1024L * 1024L * 1024L)
    return when {
        totalGiB >= 10L -> AndroidMemoryBudgets(goMemLimitMiB = 512, bunHeavyMb = 512)
        totalGiB >= 6L -> AndroidMemoryBudgets(goMemLimitMiB = 384, bunHeavyMb = 384)
        else -> AndroidMemoryBudgets(goMemLimitMiB = 256, bunHeavyMb = 280)
    }
}
