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
import com.magpie.mobile.core.DesktopBrowserBrand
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

/** Builds a Windows desktop User-Agent aligned to this WebView engine's real Chromium major version and chosen brand. */
internal fun buildDesktopChromeUa(
    context: Context,
    brand: DesktopBrowserBrand = DesktopBrowserBrand.EDGE,
): String {
    val major = engineChromeMajor(context)
    val base = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$major.0.0.0 Safari/537.36"
    return if (brand == DesktopBrowserBrand.EDGE) "$base Edg/$major.0.0.0" else base
}

/**
 * Aligns `Sec-CH-UA`, `Sec-CH-UA-Mobile`, `Sec-CH-UA-Platform`, and `navigator.userAgentData` with
 * [userAgent] and [brand] via `androidx.webkit` `USER_AGENT_METADATA`, preventing login portals
 * from seeing `"Android WebView"` / `"Android"` while UA says Windows Edge/Chrome.
 */
internal fun WebSettings.alignClientHintsWith(
    userAgent: String,
    brand: DesktopBrowserBrand = DesktopBrowserBrand.EDGE,
) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
    runCatching {
        val major = Regex("""Chrome/(\d+)""").find(userAgent)?.groupValues?.getOrNull(1) ?: "136"
        val full = "$major.0.0.0"
        val brandEntries = buildList {
            if (brand.secChBrand != "Chromium") add(Triple(brand.secChBrand, major, full))
            add(Triple("Chromium", major, full))
            add(Triple("Not_A Brand", "24", "24.0.0.0"))
        }
        val brands = brandEntries.map { (bName, bMajor, bFull) ->
            UserAgentMetadata.BrandVersion.Builder()
                .setBrand(bName)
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
/**
 * Two clean, non-overlapping sign-in browser tracks:
 * - [PLUGIN_DRIVEN]: the plugin itself launches a desktop browser via our virtual Edge/Chrome CDP bridge
 *   (e.g. `magpie-dumate-plus`, OfficeAce, Xingchi, Penguin Go).
 * - [APP_DRIVEN]: the plugin does NOT launch a browser itself; Magpie Mobile opens its built-in
 *   Desktop-UA browser (auto-capture/poll + always-available manual button) and keeps manual paste.
 */
enum class SignInBrowserTrack {
    PLUGIN_DRIVEN,
    APP_DRIVEN,
}

data class PluginWebLoginProfile(
    val loginUrl: String,
    val cookieDomains: List<String> = emptyList(),
    val requiredCookieKeys: List<String> = emptyList(),
    /** Passes when ANY one of these cookie keys is present and non-empty (e.g. DuMate `bce-sessionid` / `bce-long-term-sessionid`). */
    val anyRequiredCookieKeys: List<String> = emptyList(),
    /** Extra cookies preferred during auto-detect (e.g. `bce-user-info` for DuMate CSRF/check-in) so we wait for redirect off `login.*` to settle. */
    val preferredCookieKeys: List<String> = emptyList(),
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
        signInUrl: String = "",
    ): PluginWebLoginProfile? {
        val hay = "$pid $spec $hintText $signInUrl".lowercase()
        val effectiveSignInUrl = signInUrl.takeIf { it.startsWith("http://") || it.startsWith("https://") }.orEmpty()
        return when {
            hay.contains("dumate") || hay.contains("百度搭子") || hay.contains("搭子") ||
                hay.contains("bce.baidu.com") || hay.contains("dumate.cn") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank {
                        "https://login.bce.baidu.com/?from=oa_dumate&redirect=https%3A%2F%2Fconsole.bce.baidu.com%2F"
                    },
                    cookieDomains = listOf(
                        "https://baidu.com/",
                        "https://bce.baidu.com/",
                        "https://dumate.baidu.com/",
                        "https://www.dumate.cn/",
                        "https://console.bce.baidu.com/",
                    ),
                    anyRequiredCookieKeys = listOf("bce-sessionid", "bce-long-term-sessionid"),
                    preferredCookieKeys = listOf("bce-user-info"),
                    preferWideDesktop = false,
                )

            hay.contains("comate") || hay.contains("文心快码") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank { "https://comate.baidu.com/" },
                    cookieDomains = listOf(
                        "https://baidu.com/",
                        "https://bce.baidu.com/",
                        "https://comate.baidu.com/",
                    ),
                    anyRequiredCookieKeys = listOf("bce-sessionid", "BDUSS"),
                )

            hay.contains("qwen-token-plan") || hay.contains("qianwen") || hay.contains("千问") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank { "https://bailian.console.aliyun.com/" },
                    cookieDomains = listOf(
                        "https://aliyun.com/",
                        "https://dashscope.console.aliyun.com/",
                        "https://bailian.console.aliyun.com/",
                    ),
                    requiredCookieKeys = listOf("login_aliyunid_ticket"),
                    preferWideDesktop = false,
                )

            hay.contains("gemini-web") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank { "https://gemini.google.com/app" },
                    cookieDomains = listOf("https://google.com/", "https://gemini.google.com/"),
                    requiredCookieKeys = listOf("__Secure-1PSID"),
                )

            hay.contains("stepfun") || hay.contains("stepcode") || hay.contains("阶跃") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank { "https://platform.stepfun.com/" },
                    cookieDomains = listOf("https://stepfun.com/", "https://platform.stepfun.com/"),
                )

            hay.contains("kimi") || hay.contains("moonshot") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank { "https://kimi.moonshot.cn/" },
                    cookieDomains = listOf("https://moonshot.cn/", "https://kimi.moonshot.cn/"),
                    localStorageKeys = listOf("access_token", "refresh_token"),
                )

            hay.contains("doubao") || hay.contains("豆包") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank { "https://www.doubao.com/" },
                    cookieDomains = listOf("https://doubao.com/", "https://www.doubao.com/"),
                    requiredCookieKeys = listOf("sessionid"),
                )

            hay.contains("zcode") || hay.contains("bigmodel") || hay.contains("z.ai") ->
                PluginWebLoginProfile(
                    loginUrl = effectiveSignInUrl.ifBlank { "https://open.bigmodel.cn/" },
                    cookieDomains = listOf("https://z.ai/", "https://zchat.z.ai/", "https://open.bigmodel.cn/"),
                )

            keysUrl.startsWith("http://") || keysUrl.startsWith("https://") ->
                PluginWebLoginProfile(loginUrl = keysUrl, cookieDomains = listOf(keysUrl))

            else -> null
        }
    }

    /** Returns true if a prompt/instruction looks like it expects a browser Cookie or web token. */
    fun looksLikeWebCredentialPrompt(key: String, message: String): Boolean {
        val hay = "$key $message".lowercase()
        return hay.contains("cookie") ||
            hay.contains("session") ||
            hay.contains("token") ||
            hay.contains("凭证") ||
            hay.contains("登录态") ||
            hay.contains("开发者工具") ||
            hay.contains("devtools") ||
            hay.contains("request headers") ||
            hay.contains("请求标头") ||
            hay.contains("请求头") ||
            hay.contains("f12") ||
            hay.contains("bce-sessionid") ||
            hay.contains("bduss")
    }

    /**
     * Returns true when an OAuth `method: "code"` sign-in flow actually expects browser Cookies / web
     * credentials (such as Baidu DuMate's browser login that redirects straight to the homepage after login).
     */
    fun shouldUseCredentialCapture(
        pasteCode: Boolean,
        instructions: String,
        methodLabel: String = "",
        profile: PluginWebLoginProfile? = null,
    ): Boolean {
        if (!pasteCode) return false
        return looksLikeWebCredentialPrompt("", "$instructions $methodLabel") || profile != null
    }

    /**
     * Classifies a sign-in session into either [SignInBrowserTrack.PLUGIN_DRIVEN] (plugin launches
     * our virtual desktop browser via CDP) or [SignInBrowserTrack.APP_DRIVEN] (app opens built-in
     * browser / manual paste). Note that some paste-cookie methods set `opened = true` solely to
     * suppress desktop auto-open while still requiring `pasteCode`, so paste methods stay [APP_DRIVEN].
     */
    fun resolveBrowserTrack(
        opened: Boolean,
        pasteCode: Boolean,
        pasteCallback: Boolean,
        pasteKey: Boolean,
        url: String = "",
        deviceCode: String = "",
        hasActiveCdpSession: Boolean = false,
    ): SignInBrowserTrack {
        if (hasActiveCdpSession) return SignInBrowserTrack.PLUGIN_DRIVEN
        val wantsManualInput = pasteCode || pasteCallback || pasteKey || deviceCode.isNotBlank()
        return if (!wantsManualInput && (opened || url.isBlank())) {
            SignInBrowserTrack.PLUGIN_DRIVEN
        } else {
            SignInBrowserTrack.APP_DRIVEN
        }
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
        """(session|sessid|sid|token|ticket|auth|jwt|sso|psid|passport|login|skey|uin|uid|userid|credential|bduss|stoken|wps_sid)""",
        RegexOption.IGNORE_CASE,
    )

    private val LOGIN_HOST_PREFIXES = listOf("login.", "passport.", "accounts.", "sso.", "auth.", "signin.")

    fun parseCookieMap(raw: String?): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        if (raw.isNullOrBlank()) return out
        val parts = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        for (ch in raw) {
            when {
                ch == '"' -> {
                    inQuotes = !inQuotes
                    cur.append(ch)
                }
                ch == ';' && !inQuotes -> {
                    parts.add(cur.toString())
                    cur.setLength(0)
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) parts.add(cur.toString())
        parts.forEach { part ->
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

    internal fun isLikelyLoginPortalUrl(rawUrl: String): Boolean {
        val host = Regex("""^https?://([^/:?#]+)""", RegexOption.IGNORE_CASE)
            .find(rawUrl.trim())?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
        if (host.isEmpty()) return false
        return LOGIN_HOST_PREFIXES.any { host.startsWith(it) }
    }

    /**
     * Cheap pre-check before hitting Go/Bun validation (mirrors YunX `isPlausible`):
     * - If [requiredKeys] are configured, ALL must exist with non-empty values.
     * - If [anyRequiredKeys] are configured, AT LEAST ONE must exist with a non-empty value.
     * - If still sitting on a `login.*` / `passport.*` portal host and either [preferredKeys] haven't
     *   settled yet (e.g. DuMate's `bce-user-info` CSRF cookie) or the cookie hasn't changed from a
     *   stale [baselineCookie], hold off auto-submit until the portal redirects to the homepage.
     * - Otherwise, at least one newly added/changed cookie must look like a real auth/session key
     *   (never anonymous visitor/analytics/WAF cookies).
     */
    fun isCookiePlausible(
        candidate: String,
        baselineCookie: String,
        requiredKeys: List<String> = emptyList(),
        anyRequiredKeys: List<String> = emptyList(),
        preferredKeys: List<String> = emptyList(),
        currentUrl: String = "",
    ): Boolean {
        val nowMap = parseCookieMap(candidate)
        if (nowMap.isEmpty()) return false
        fun hasKey(key: String): Boolean =
            nowMap.entries.any { (k, v) -> k.equals(key, ignoreCase = true) && v.isNotBlank() }

        val hasStrictCriteria = requiredKeys.isNotEmpty() || anyRequiredKeys.isNotEmpty()
        if (hasStrictCriteria) {
            val allOk = requiredKeys.all(::hasKey)
            val anyOk = anyRequiredKeys.isEmpty() || anyRequiredKeys.any(::hasKey)
            if (!allOk || !anyOk) return false
            if (currentUrl.isNotBlank() && isLikelyLoginPortalUrl(currentUrl)) {
                val baseMap = parseCookieMap(baselineCookie)
                val anyStrictChanged = (requiredKeys + anyRequiredKeys).any { req ->
                    val curVal = nowMap.entries.firstOrNull { it.key.equals(req, ignoreCase = true) }?.value
                    val oldVal = baseMap.entries.firstOrNull { it.key.equals(req, ignoreCase = true) }?.value
                    !curVal.isNullOrBlank() && curVal != oldVal
                }
                if (!anyStrictChanged) return false
                if (preferredKeys.isNotEmpty() && !preferredKeys.all(::hasKey)) return false
            }
            return true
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
