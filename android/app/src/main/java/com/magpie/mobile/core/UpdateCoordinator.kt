package com.magpie.mobile.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.magpie.mobile.BuildConfig
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.data.PluginAutoUpdated
import com.magpie.mobile.data.PluginWaitingUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable
internal data class GithubReleaseAsset(
    val name: String = "",
    val size: Long = 0L,
    val browser_download_url: String = "",
)

@Serializable
internal data class GithubLatestRelease(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
    val published_at: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GithubReleaseAsset> = emptyList(),
)

data class AppReleaseInfo(
    val version: String,
    val tagName: String,
    val title: String,
    val notes: String,
    val htmlUrl: String,
    val apkName: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val sha256Url: String,
    val publishedAt: String,
)

sealed interface AppDownloadState {
    data object Idle : AppDownloadState
    data class Downloading(val bytesRead: Long, val totalBytes: Long) : AppDownloadState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data object Verifying : AppDownloadState
    data class Ready(val apkFile: File) : AppDownloadState
    data class Failed(val message: String) : AppDownloadState
}

data class UpdateCenterState(
    val appChecking: Boolean = false,
    val appRelease: AppReleaseInfo? = null,
    val appUpToDate: Boolean = false,
    val appLastCheckedAt: Long = 0L,
    val appError: String = "",
    val appDownload: AppDownloadState = AppDownloadState.Idle,
    val pluginChecking: Boolean = false,
    val pluginUpdatingAll: Boolean = false,
    val pluginUpdateDone: Int = 0,
    val pluginUpdateTotal: Int = 0,
    val waitingPlugins: List<PluginWaitingUpdate> = emptyList(),
    val recentAutoUpdated: List<PluginAutoUpdated> = emptyList(),
    val pluginLastCheckedAt: String = "",
    val pluginError: String = "",
) {
    val hasAppUpdate: Boolean get() = appRelease != null
    val pendingPluginCount: Int get() = waitingPlugins.size
    val hasAnyUpdate: Boolean get() = hasAppUpdate || pendingPluginCount > 0
}

/**
 * Coalesces rapid on/off switch flips onto a background scope after [debounceMs], ensuring
 * UI switch animations finish completely without main-thread contention and cancelling any
 * queued sync immediately if the user turns the toggle back off.
 */
internal class CoalescingToggleDispatcher(
    private val scope: CoroutineScope,
    private val debounceMs: Long = 350L,
) {
    private val lock = Any()
    private var pendingJob: Job? = null

    fun submit(
        enabled: Boolean,
        shouldStillRun: () -> Boolean = { enabled },
        action: suspend () -> Unit,
    ) {
        synchronized(lock) {
            pendingJob?.cancel()
            pendingJob = null
            if (!enabled) return
            pendingJob = scope.launch {
                delay(debounceMs)
                if (shouldStillRun()) {
                    action()
                }
            }
        }
    }
}

/**
 * Coordinates automatic & manual updates for both:
 * 1. **Magpie Mobile App** via GitHub Releases (`WET-456/magpie-mobile`), including SHA-256 verification
 *    and `FileProvider` package installation.
 * 2. **Installed Magpie Plugins** via embedded Go core (`/api/plugins/updates`, `/api/plugins/check`,
 *    `/api/plugins/update`, `/api/plugins/progress`, `/api/plugins/autoupdate`).
 */
class UpdateCoordinator(
    private val app: MagpieApplication,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val toggleDispatcher = CoalescingToggleDispatcher(scope, debounceMs = 350L)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
    private val downloadHttp = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val _state = MutableStateFlow(
        UpdateCenterState(appLastCheckedAt = app.prefs.lastAppUpdateCheckAt),
    )
    val state: StateFlow<UpdateCenterState> = _state.asStateFlow()

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        started = true

        // 1. Background app update check after startup settles (respects cooldown & toggle).
        scope.launch {
            delay(4500L)
            if (app.prefs.autoCheckAppUpdate.value) {
                val intervalMs = app.prefs.updateIntervalHours.value.coerceIn(1, 168) * 3_600_000L
                val elapsed = System.currentTimeMillis() - app.prefs.lastAppUpdateCheckAt
                if (elapsed >= intervalMs || app.prefs.lastAppUpdateCheckAt == 0L) {
                    checkAppUpdate(force = false)
                }
            }
        }

        // 2. Observe daemon readiness to hydrate plugin update state & run optional auto-update.
        scope.launch {
            var lastEpoch = -1L
            app.daemon.status.collect { st ->
                if (st.phase == DaemonPhase.RUNNING) {
                    val epoch = if (st.isRemote) 1L else st.startedAtMillis.coerceAtLeast(1L)
                    if (epoch != lastEpoch) {
                        lastEpoch = epoch
                        delay(3500L)
                        syncPluginUpdatesFromGateway(triggerCheckIfStale = true)
                    }
                }
            }
        }
    }

    suspend fun checkAppUpdate(force: Boolean = true): AppReleaseInfo? = withContext(Dispatchers.IO) {
        if (_state.value.appChecking) return@withContext _state.value.appRelease
        _state.update { it.copy(appChecking = true, appError = "") }
        try {
            val req = Request.Builder()
                .url(GITHUB_LATEST_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Magpie-Mobile/${BuildConfig.VERSION_NAME}")
                .build()
            val body = http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("GitHub API HTTP ${resp.code}")
                resp.body?.string().orEmpty()
            }
            val parsed = parseLatestRelease(body, BuildConfig.VERSION_NAME, json)
            val now = System.currentTimeMillis()
            app.prefs.lastAppUpdateCheckAt = now
            val skipped = app.prefs.skippedAppVersion
            val offer = if (parsed != null && (!force && parsed.version == skipped)) null else parsed
            _state.update {
                it.copy(
                    appChecking = false,
                    appRelease = offer,
                    appUpToDate = parsed == null,
                    appLastCheckedAt = now,
                    appError = "",
                )
            }
            offer
        } catch (t: Throwable) {
            Log.w(TAG, "App update check failed: ${t.message}")
            _state.update {
                it.copy(
                    appChecking = false,
                    appError = t.message ?: "检查应用更新失败",
                )
            }
            null
        }
    }

    fun skipVersion(version: String) {
        app.prefs.skippedAppVersion = version
        _state.update { it.copy(appRelease = null) }
    }

    fun downloadAndPrepareApk(release: AppReleaseInfo) {
        if (release.apkUrl.isBlank()) {
            _state.update { it.copy(appDownload = AppDownloadState.Failed("未找到正式版 APK 下载链接")) }
            return
        }
        if (_state.value.appDownload is AppDownloadState.Downloading || _state.value.appDownload is AppDownloadState.Verifying) {
            return
        }
        scope.launch {
            try {
                val dir = File(app.cacheDir, "updates").apply { mkdirs() }
                // Clean stale APKs from previous versions
                dir.listFiles()?.forEach { old -> if (old.isFile && old.name != release.apkName) old.delete() }
                val target = File(dir, release.apkName.ifBlank { "Magpie-Mobile-v${release.version}-release.apk" })
                val tmp = File(dir, "${target.name}.part")

                _state.update { it.copy(appDownload = AppDownloadState.Downloading(0L, release.apkSizeBytes)) }
                val req = Request.Builder()
                    .url(release.apkUrl)
                    .header("User-Agent", "Magpie-Mobile/${BuildConfig.VERSION_NAME}")
                    .build()
                downloadHttp.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("下载失败 (HTTP ${resp.code})")
                    val body = resp.body ?: error("响应体为空")
                    val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                    var readTotal = 0L
                    var lastEmit = 0L
                    body.byteStream().use { input ->
                        tmp.outputStream().use { out ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                readTotal += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 120L || readTotal == total) {
                                    lastEmit = now
                                    _state.update { it.copy(appDownload = AppDownloadState.Downloading(readTotal, total)) }
                                }
                            }
                        }
                    }
                }

                // Verify SHA-256 if SHA256SUMS.txt asset exists on the release
                if (release.sha256Url.isNotBlank()) {
                    _state.update { it.copy(appDownload = AppDownloadState.Verifying) }
                    val sumsText = runCatching {
                        val sReq = Request.Builder()
                            .url(release.sha256Url)
                            .header("User-Agent", "Magpie-Mobile/${BuildConfig.VERSION_NAME}")
                            .build()
                        http.newCall(sReq).execute().use { r -> if (r.isSuccessful) r.body?.string().orEmpty() else "" }
                    }.getOrDefault("")
                    val expected = parseSha256ForFile(sumsText, release.apkName)
                    if (!expected.isNullOrBlank()) {
                        val actual = sha256File(tmp)
                        if (!actual.equals(expected, ignoreCase = true)) {
                            tmp.delete()
                            error("APK SHA-256 校验不匹配，已中止安装")
                        }
                    }
                }

                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                _state.update { it.copy(appDownload = AppDownloadState.Ready(target)) }
            } catch (t: Throwable) {
                Log.w(TAG, "APK download failed: ${t.message}")
                _state.update { it.copy(appDownload = AppDownloadState.Failed(t.message ?: "下载失败")) }
            }
        }
    }

    /** Launches system package installer for a downloaded APK (prompts unknown-sources permission on API 26+ if needed). */
    fun launchApkInstall(context: Context, apkFile: File): Result<Unit> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            error("请先允许 Magpie 安装应用更新，返回后再点击安装")
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Instantly flips the global plugin auto-update preference in memory and schedules any
     * gateway sync off the main thread after the Switch animation settles.
     */
    fun setAutoUpdatePlugins(enabled: Boolean) {
        app.prefs.setAutoUpdatePlugins(enabled)
        toggleDispatcher.submit(
            enabled = enabled && app.daemon.status.value.phase == DaemonPhase.RUNNING,
            shouldStillRun = {
                app.prefs.autoUpdatePlugins.value && app.daemon.status.value.phase == DaemonPhase.RUNNING
            },
        ) {
            syncPluginUpdatesFromGateway(triggerCheckIfStale = false)
        }
    }

    /** Reads cached Go plugin updates (`GET /api/plugins/updates`) and optionally runs an active check + auto-update. */
    suspend fun syncPluginUpdatesFromGateway(triggerCheckIfStale: Boolean = false) = withContext(Dispatchers.IO) {
        if (app.daemon.status.value.phase != DaemonPhase.RUNNING) return@withContext
        val updates = safeSuspendCatching { app.api.getPluginUpdates() }.getOrNull()
        if (updates != null) {
            _state.update {
                it.copy(
                    waitingPlugins = updates.waiting,
                    recentAutoUpdated = updates.updated.takeLast(8).reversed(),
                    pluginLastCheckedAt = updates.checked,
                    pluginError = "",
                )
            }
        }

        if (triggerCheckIfStale && app.prefs.autoCheckAppUpdate.value) {
            val installedCount = app.pluginCatalog.snapshotInputs().installed.size
            if (installedCount > 0 && (updates == null || updates.checked.isBlank())) {
                checkPluginUpdatesNow(autoApplyIfEnabled = true)
                return@withContext
            }
        }

        if (app.prefs.autoUpdatePlugins.value && (updates?.waiting?.isNotEmpty() == true)) {
            updateAllPluginsNow(silent = true)
        }
    }

    /** Active check (`POST /api/plugins/check`), updates local plugin catalog & optionally auto-installs updates. */
    suspend fun checkPluginUpdatesNow(
        spec: String = "",
        autoApplyIfEnabled: Boolean = false,
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (app.daemon.status.value.phase != DaemonPhase.RUNNING) {
            return@withContext Result.failure(IllegalStateException("本机网关未运行"))
        }
        _state.update { it.copy(pluginChecking = true, pluginError = "") }
        try {
            val resp = app.api.checkPluginUpdates(spec)
            resp.state?.let { st ->
                app.pluginCatalog.submit { cur ->
                    cur.copy(
                        installed = st.plugins,
                        bunReady = st.bun,
                        bunVersion = st.bunVersion.ifBlank { cur.bunVersion },
                        chinaMirror = st.mirror,
                        loaded = true,
                    )
                }
            }
            val pending = safeSuspendCatching { app.api.getPluginUpdates() }.getOrNull()
            val waitingCount = pending?.waiting?.size ?: resp.plugins.count { it.status == "update" && !it.off }
            _state.update {
                it.copy(
                    pluginChecking = false,
                    waitingPlugins = pending?.waiting ?: it.waitingPlugins,
                    recentAutoUpdated = pending?.updated?.takeLast(8)?.reversed() ?: it.recentAutoUpdated,
                    pluginLastCheckedAt = resp.at.ifBlank { pending?.checked.orEmpty() },
                    pluginError = "",
                )
            }
            if (autoApplyIfEnabled && app.prefs.autoUpdatePlugins.value && waitingCount > 0) {
                updateAllPluginsNow(silent = true)
            }
            Result.success(waitingCount)
        } catch (t: Throwable) {
            _state.update { it.copy(pluginChecking = false, pluginError = t.message ?: "检查插件更新失败") }
            Result.failure(t)
        }
    }

    /** Runs Go core `POST /api/plugins/update` with live progress polling (`GET /api/plugins/progress`). */
    suspend fun updateAllPluginsNow(silent: Boolean = false): Result<Int> = withContext(Dispatchers.IO) {
        if (app.daemon.status.value.phase != DaemonPhase.RUNNING) {
            return@withContext Result.failure(IllegalStateException("本机网关未运行"))
        }
        if (_state.value.pluginUpdatingAll) return@withContext Result.success(0)
        val beforeWaiting = _state.value.waitingPlugins.size
        _state.update {
            it.copy(
                pluginUpdatingAll = true,
                pluginUpdateDone = 0,
                pluginUpdateTotal = beforeWaiting,
                pluginError = "",
            )
        }
        val pollJob = scope.launch {
            while (_state.value.pluginUpdatingAll) {
                safeSuspendCatching { app.api.getPluginProgress() }.onSuccess { prog ->
                    if (prog.total > 0) {
                        _state.update {
                            it.copy(pluginUpdateDone = prog.done, pluginUpdateTotal = prog.total)
                        }
                    }
                }
                delay(700L)
            }
        }
        try {
            val updatedState = app.catalogSync.runPluginMutation(affectsCatalog = true) {
                app.api.updateAllPlugins()
            }
            app.pluginCatalog.submit { cur ->
                cur.copy(
                    installed = updatedState.plugins,
                    subs = app.uiCache.pluginSubs,
                    pages = app.uiCache.pluginPages,
                )
            }
            val latestUpdates = safeSuspendCatching { app.api.getPluginUpdates() }.getOrNull()
            _state.update {
                it.copy(
                    pluginUpdatingAll = false,
                    waitingPlugins = latestUpdates?.waiting.orEmpty(),
                    recentAutoUpdated = latestUpdates?.updated?.takeLast(8)?.reversed() ?: it.recentAutoUpdated,
                    pluginLastCheckedAt = latestUpdates?.checked ?: it.pluginLastCheckedAt,
                    pluginError = "",
                )
            }
            Result.success(beforeWaiting)
        } catch (t: Throwable) {
            if (!silent) Log.w(TAG, "Update all plugins failed: ${t.message}")
            _state.update { it.copy(pluginUpdatingAll = false, pluginError = t.message ?: "批量更新插件失败") }
            Result.failure(t)
        } finally {
            pollJob.cancel()
        }
    }

    companion object {
        private const val TAG = "UpdateCoordinator"
        const val GITHUB_RELEASES_PAGE = "https://github.com/WET-456/magpie-mobile/releases/latest"
        private const val GITHUB_LATEST_API = "https://api.github.com/repos/WET-456/magpie-mobile/releases/latest"

        internal fun parseLatestRelease(
            rawJson: String,
            currentVersion: String,
            codec: Json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true },
        ): AppReleaseInfo? {
            val rel = codec.decodeFromString(GithubLatestRelease.serializer(), rawJson)
            if (rel.draft || rel.prerelease) return null
            val latestVer = rel.tag_name.trim().removePrefix("v").removePrefix("V")
            if (latestVer.isBlank() || !isNewerVersion(latestVer, currentVersion)) return null
            val apk = rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && !it.name.contains("lite", ignoreCase = true) }
                ?: rel.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }
            val sums = rel.assets.firstOrNull { it.name.equals("SHA256SUMS.txt", ignoreCase = true) }
            return AppReleaseInfo(
                version = latestVer,
                tagName = rel.tag_name.trim(),
                title = rel.name.ifBlank { "Magpie Mobile v$latestVer" },
                notes = rel.body.trim(),
                htmlUrl = rel.html_url.ifBlank { GITHUB_RELEASES_PAGE },
                apkName = apk?.name.orEmpty(),
                apkUrl = apk?.browser_download_url.orEmpty(),
                apkSizeBytes = apk?.size ?: 0L,
                sha256Url = sums?.browser_download_url.orEmpty(),
                publishedAt = rel.published_at,
            )
        }

        /** Semantic version comparator supporting optional `v` prefix and `-prerelease` suffix. */
        fun isNewerVersion(candidate: String, current: String): Boolean {
            fun parse(raw: String): Pair<List<Int>, String> {
                val clean = raw.trim().removePrefix("v").removePrefix("V")
                val dash = clean.indexOf('-')
                val core = if (dash >= 0) clean.substring(0, dash) else clean
                val pre = if (dash >= 0) clean.substring(dash + 1) else ""
                val nums = core.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
                return nums to pre
            }
            val (cNums, cPre) = parse(candidate)
            val (curNums, curPre) = parse(current)
            val len = maxOf(cNums.size, curNums.size)
            for (i in 0 until len) {
                val a = cNums.getOrElse(i) { 0 }
                val b = curNums.getOrElse(i) { 0 }
                if (a != b) return a > b
            }
            if (cPre.isEmpty() && curPre.isNotEmpty()) return true
            if (cPre.isNotEmpty() && curPre.isEmpty()) return false
            return cPre > curPre
        }

        fun parseSha256ForFile(sumsText: String, fileName: String): String? {
            if (sumsText.isBlank() || fileName.isBlank()) return null
            for (line in sumsText.lineSequence()) {
                val parts = line.trim().split(Regex("\\s+"), limit = 2)
                if (parts.size == 2 && parts[0].length == 64 && parts[1].trimStart('*') == fileName) {
                    return parts[0].lowercase()
                }
            }
            return null
        }

        private fun sha256File(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(32 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
