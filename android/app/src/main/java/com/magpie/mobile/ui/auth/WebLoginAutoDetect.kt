package com.magpie.mobile.ui.auth

import android.content.Context
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLDecoder
import kotlin.coroutines.resume

/** Poll interval for automatic post-login credential capture (aligned with YunX WebLoginAutoDetect). */
internal const val AUTO_DETECT_POLL_MS = 1_500L

/** Minimum interval between real backend validation requests while cookies settle. */
internal const val AUTO_DETECT_VALIDATE_THROTTLE_MS = 4_000L

/** Cooldown before retrying the exact same credential that previously failed validation. */
internal const val AUTO_DETECT_SAME_CREDENTIAL_RETRY_MS = 10_000L

private const val JS_EVAL_TIMEOUT_MS = 2_000L

@Volatile
private var cachedChromeMajor: String? = null

/**
 * Extracts the real Chromium major version of the device's Android WebView engine so our Desktop UA
 * and Sec-CH-UA Client Hints never advertise a stale/mismatched browser version (same anti-fingerprint
 * technique used by CYQawa/YunX `DiagnosticWebViewClient.kt`).
 */
internal fun engineChromeMajor(context: Context): String {
    cachedChromeMajor?.let { return it }
    val detected = runCatching {
        val defUa = WebSettings.getDefaultUserAgent(context)
        Regex("""Chrome/(\d+)""").find(defUa)?.groupValues?.getOrNull(1)
    }.getOrNull().orEmpty().ifBlank { "136" }
    cachedChromeMajor = detected
    return detected
}

/** Builds a Windows Chrome desktop User-Agent aligned to this WebView engine's real Chromium major version. */
internal fun buildDesktopChromeUa(context: Context): String {
    val major = engineChromeMajor(context)
    return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
}

/**
 * Aligns `Sec-CH-UA`, `Sec-CH-UA-Mobile`, `Sec-CH-UA-Platform`, and `navigator.userAgentData` with
 * [userAgent] via `androidx.webkit` `USER_AGENT_METADATA`, preventing login portals from seeing
 * `"Android WebView"` / `"Android"` while UA says Windows Chrome.
 */
internal fun WebSettings.alignClientHintsWith(userAgent: String) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
    runCatching {
        val major = Regex("""Chrome/(\d+)""").find(userAgent)?.groupValues?.getOrNull(1) ?: "136"
        val full = "$major.0.0.0"
        val brands = listOf(
            Triple("Google Chrome", major, full),
            Triple("Chromium", major, full),
            Triple("Not_A Brand", "24", "24.0.0.0"),
        ).map { (brand, bMajor, bFull) ->
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand(brand)
                .setMajorVersion(bMajor)
                .setFullVersion(bFull)
                .build()
        }
        val isAndroid = userAgent.contains("Android")
        val metadata = UserAgentMetadata.Builder()
            .setBrandVersionList(brands)
            .setFullVersion(full)
            .setPlatform(if (isAndroid) "Android" else "Windows")
            .setPlatformVersion(if (isAndroid) "14.0.0" else "10.0.0")
            .setArchitecture(if (isAndroid) "" else "x86")
            .setModel(if (isAndroid) "Pixel 8" else "")
            .setMobile(isAndroid || userAgent.contains("Mobile"))
            .setWow64(false)
            .build()
        WebSettingsCompat.setUserAgentMetadata(this, metadata)
    }
}

/** Best-effort suppression of Android WebView's `X-Requested-With` header where supported. */
internal fun WebSettings.suppressRequestedWithHeader() {
    runCatching {
        if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
            @Suppress("DEPRECATION")
            WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
        }
    }
}

/**
 * Evaluates JS inside [WebView] expecting `encodeURIComponent(str)` (or `''`) so JSON quotes,
 * semicolons, and newlines never corrupt `evaluateJavascript` JSON string callbacks (YunX `WebViewJs.kt`).
 */
internal suspend fun WebView.evaluateJsEncoded(script: String): String =
    withTimeoutOrNull(JS_EVAL_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            try {
                evaluateJavascript(script) { result ->
                    if (cont.isActive) cont.resume(decodeJsEncodedCallback(result))
                }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume("")
            }
        }
    }.orEmpty()

internal fun decodeJsEncodedCallback(result: String?): String {
    val raw = result?.trim().orEmpty()
    if (raw.isEmpty() || raw == "\"\"" || raw == "null" || raw == "undefined") return ""
    val unquoted = if (raw.length >= 2 && raw.startsWith("\"") && raw.endsWith("\"")) {
        raw.substring(1, raw.length - 1)
    } else {
        raw
    }
    if (unquoted.isBlank()) return ""
    return runCatching { URLDecoder.decode(unquoted, "UTF-8") }.getOrDefault("")
}

/**
 * YunX-style automatic web login detector:
 * Polls webpage credentials (cookies / localStorage token) every [AUTO_DETECT_POLL_MS], requires
 * [requiredStableSamples] identical plausible samples so multi-step cookie writes finish cleanly,
 * throttles backend validation, and auto-completes login with zero manual clicks.
 */
@Composable
internal fun rememberWebLoginAutoDetect(
    enabled: Boolean,
    sampleCredential: suspend () -> String?,
    isPlausible: (String) -> Boolean,
    validateAndSave: suspend (String) -> Boolean,
    isPaused: () -> Boolean = { false },
    onInFlightChange: (Boolean) -> Unit = {},
    onAutoSaved: (String) -> Unit,
    requiredStableSamples: Int = 2,
) {
    var finished by remember(enabled) { mutableStateOf(!enabled) }
    var lastValidateTs by remember(enabled) { mutableLongStateOf(0L) }
    var lastFailedCredential by remember(enabled) { mutableStateOf("") }
    var lastFailedTs by remember(enabled) { mutableLongStateOf(0L) }
    var lastCandidate by remember(enabled) { mutableStateOf("") }
    var stableCount by remember(enabled) { mutableIntStateOf(0) }
    val targetSamples = requiredStableSamples.coerceAtLeast(1)

    LaunchedEffect(enabled) {
        if (!enabled) return@LaunchedEffect
        while (!finished) {
            delay(AUTO_DETECT_POLL_MS)
            if (finished || isPaused()) continue
            val credential = try {
                sampleCredential()?.trim()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (credential.isNullOrBlank() || !isPlausible(credential)) {
                lastCandidate = ""
                stableCount = 0
                continue
            }

            if (credential == lastCandidate) {
                stableCount++
            } else {
                lastCandidate = credential
                stableCount = 1
            }
            if (stableCount < targetSamples) continue

            val now = System.currentTimeMillis()
            if (credential == lastFailedCredential && now - lastFailedTs < AUTO_DETECT_SAME_CREDENTIAL_RETRY_MS) {
                continue
            }
            if (now - lastValidateTs < AUTO_DETECT_VALIDATE_THROTTLE_MS) continue
            lastValidateTs = now

            finished = true
            onInFlightChange(true)
            val saved = try {
                validateAndSave(credential)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            onInFlightChange(false)

            if (saved) {
                onAutoSaved(credential)
            } else {
                lastFailedCredential = credential
                lastFailedTs = System.currentTimeMillis()
                finished = false
            }
        }
    }
}

/**
 * Known web login & cookie/token extraction profile for Magpie plugins that authenticate via
 * browser cookies or localStorage tokens instead of OAuth loopback/polling.
 */
data class PluginWebLoginProfile(
    val loginUrl: String,
    val cookieDomains: List<String> = emptyList(),
    val requiredCookieKeys: List<String> = emptyList(),
    val localStorageKeys: List<String> = emptyList(),
    val preferWideDesktop: Boolean = false,
)

object PluginWebLoginCatalog {
    /**
     * Resolves a known login URL and cookie extraction profile for a Magpie plugin subscription.
     */
    fun find(
        pid: String,
        spec: String = "",
        keysUrl: String = "",
        hintText: String = "",
    ): PluginWebLoginProfile? {
        val hay = "$pid $spec $hintText".lowercase()
        return when {
            hay.contains("qwen-token-plan") || hay.contains("qianwen") || hay.contains("千问") ->
                PluginWebLoginProfile(
                    loginUrl = "https://bailian.console.aliyun.com/",
                    cookieDomains = listOf(
                        "https://bailian.console.aliyun.com/",
                        "https://dashscope.console.aliyun.com/",
                        "https://aliyun.com/",
                    ),
                    requiredCookieKeys = listOf("login_aliyunid_ticket"),
                    preferWideDesktop = false,
                )

            hay.contains("gemini-web") ->
                PluginWebLoginProfile(
                    loginUrl = "https://gemini.google.com/app",
                    cookieDomains = listOf("https://gemini.google.com/", "https://google.com/"),
                    requiredCookieKeys = listOf("__Secure-1PSID"),
                )

            hay.contains("stepfun") || hay.contains("stepcode") || hay.contains("阶跃") ->
                PluginWebLoginProfile(
                    loginUrl = "https://platform.stepfun.com/",
                    cookieDomains = listOf("https://platform.stepfun.com/", "https://stepfun.com/"),
                )

            hay.contains("kimi") || hay.contains("moonshot") ->
                PluginWebLoginProfile(
                    loginUrl = "https://kimi.moonshot.cn/",
                    cookieDomains = listOf("https://kimi.moonshot.cn/", "https://moonshot.cn/"),
                    localStorageKeys = listOf("access_token", "refresh_token"),
                )

            hay.contains("doubao") || hay.contains("豆包") ->
                PluginWebLoginProfile(
                    loginUrl = "https://www.doubao.com/",
                    cookieDomains = listOf("https://www.doubao.com/", "https://doubao.com/"),
                    requiredCookieKeys = listOf("sessionid"),
                )

            hay.contains("zcode") || hay.contains("bigmodel") || hay.contains("z.ai") ->
                PluginWebLoginProfile(
                    loginUrl = "https://open.bigmodel.cn/",
                    cookieDomains = listOf("https://open.bigmodel.cn/", "https://zchat.z.ai/", "https://z.ai/"),
                )

            keysUrl.startsWith("http://") || keysUrl.startsWith("https://") ->
                PluginWebLoginProfile(loginUrl = keysUrl, cookieDomains = listOf(keysUrl))

            else -> null
        }
    }

    /** Returns true if a prompt's key or message looks like it expects a browser Cookie or web token. */
    fun looksLikeWebCredentialPrompt(key: String, message: String): Boolean {
        val hay = "$key $message".lowercase()
        return hay.contains("cookie") ||
            hay.contains("session") ||
            hay.contains("token") ||
            hay.contains("凭证") ||
            hay.contains("登录态") ||
            hay.contains("开发者工具")
    }
}

/**
 * Pure cookie helper (unit-testable on JVM without Android CookieManager):
 * merges `k=v; k2=v2` strings across multiple URLs, preserving the latest non-empty value per key.
 */
object WebCredentialHelper {
    private val NOISE_COOKIE_PREFIXES = listOf(
        "_ga", "_gid", "_gat", "_fbp", "hm_lvt_", "hm_lpvt_", "acw_tc", "acw_sc",
        "csrf", "xsrf", "_csrf", "lang", "locale", "i18n", "theme", "__cf_bm",
        "sajssdk", "sensorsdata", "cf_clearance", "device_id", "visitor", "guest",
    )

    private val AUTH_COOKIE_KEY_REGEX = Regex(
        """(session|sessid|sid|token|ticket|auth|jwt|sso|psid|passport|login|skey|uin|uid|userid|credential)""",
        RegexOption.IGNORE_CASE,
    )

    fun parseCookieMap(raw: String?): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        if (raw.isNullOrBlank()) return out
        raw.split(';').forEach { part ->
            val trimmed = part.trim()
            val eq = trimmed.indexOf('=')
            if (eq > 0) {
                val k = trimmed.substring(0, eq).trim()
                val v = trimmed.substring(eq + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) {
                    out[k] = v
                }
            }
        }
        return out
    }

    fun mergeCookieStrings(sources: List<String?>): String {
        val merged = LinkedHashMap<String, String>()
        sources.forEach { src ->
            parseCookieMap(src).forEach { (k, v) -> merged[k] = v }
        }
        return merged.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    /**
     * Cheap pre-check before hitting Go/Bun validation (mirrors YunX `isPlausible`):
     * - If [requiredKeys] are configured, ALL must exist with non-empty values.
     * - Otherwise, at least one newly added/changed cookie must look like a real auth/session key
     *   (never anonymous visitor/analytics/WAF cookies).
     */
    fun isCookiePlausible(
        candidate: String,
        baselineCookie: String,
        requiredKeys: List<String> = emptyList(),
    ): Boolean {
        val nowMap = parseCookieMap(candidate)
        if (nowMap.isEmpty()) return false
        if (requiredKeys.isNotEmpty()) {
            return requiredKeys.all { req ->
                nowMap.entries.any { (k, v) -> k.equals(req, ignoreCase = true) && v.isNotBlank() }
            }
        }
        if (candidate.length < 24) return false
        val baseMap = parseCookieMap(baselineCookie)
        return nowMap.entries.any { (k, v) ->
            val low = k.lowercase()
            val isNoise = NOISE_COOKIE_PREFIXES.any { low == it || low.startsWith(it) }
            !isNoise &&
                v.length >= 8 &&
                AUTH_COOKIE_KEY_REGEX.containsMatchIn(k) &&
                baseMap[k] != v
        }
    }

    /**
     * Adaptive desktop viewport alignment script (fixes overlap on responsive pages like `zchat.z.ai`
     * while keeping Desktop UA & Windows Client Hints intact).
     */
    val ADAPTIVE_VIEWPORT_JS: String = """
        (function(){try{
          var m=document.querySelector('meta[name="viewport"]');
          if(!m){
            m=document.createElement('meta');
            m.setAttribute('name','viewport');
            (document.head||document.documentElement).appendChild(m);
          }
          m.setAttribute('content','width=device-width, initial-scale=1.0, maximum-scale=3.0, user-scalable=yes');
          var s=document.getElementById('magpie-auth-fit');
          if(!s){
            s=document.createElement('style');
            s.id='magpie-auth-fit';
            (document.head||document.documentElement).appendChild(s);
          }
          s.textContent='html,body{max-width:100vw;overflow-x:auto !important;min-height:100% !important;-webkit-text-size-adjust:100% !important;}';
          window.dispatchEvent(new Event('resize'));
        }catch(e){}})()
    """.trimIndent()

    /**
     * Wide desktop viewport script (YunX `XunleiWebCredential.DESKTOP_RENDER_FIX_JS` pattern) for
     * fixed-width non-responsive desktop login pages that require zoom-to-fit.
     */
    val WIDE_DESKTOP_VIEWPORT_JS: String = """
        (function(){try{
          var m=document.querySelector('meta[name="viewport"]');
          if(!m){
            m=document.createElement('meta');
            m.setAttribute('name','viewport');
            (document.head||document.documentElement).appendChild(m);
          }
          m.setAttribute('content','width=960, initial-scale=0.4, maximum-scale=3.0, user-scalable=yes');
          var s=document.getElementById('magpie-auth-fit');
          if(!s){
            s=document.createElement('style');
            s.id='magpie-auth-fit';
            (document.head||document.documentElement).appendChild(s);
          }
          s.textContent='html,body{height:auto !important;overflow:visible !important;}';
          window.dispatchEvent(new Event('resize'));
        }catch(e){}})()
    """.trimIndent()

    /** Builds JS to read the first non-empty key from `localStorage` / `sessionStorage`, URI-encoded. */
    fun buildStorageReadJs(keys: List<String>): String {
        if (keys.isEmpty()) return "(function(){return ''})()"
        val escaped = keys.joinToString(",") { "'${it.replace("'", "\\'")}'" }
        return "(function(){try{var ks=[$escaped];for(var i=0;i<ks.length;i++){var v=localStorage.getItem(ks[i])||sessionStorage.getItem(ks[i]);if(v&&v.trim()){return encodeURIComponent(v.trim());}}return '';}catch(e){return '';}})()"
    }
}
