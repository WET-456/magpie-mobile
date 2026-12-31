package com.magpie.mobile.data

import com.magpie.mobile.core.MagpieDaemonManager
import com.magpie.mobile.core.MagpiePreferences
import com.magpie.mobile.core.RunMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.net.URLEncoder
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class MagpieApiException(val code: Int, override val message: String) : IOException(message)

/**
 * HTTP client for Magpie's embedded web UI API (`/api/...`) and gateway client API (`/v1/magpie/...`).
 *
 * Auth & CSRF rules (verified against internal/gui/web.go):
 * - Local mode: sends `Cookie: magpie_web_<port>=<key>` directly.
 * - Remote mode: bootstraps session cookie via `GET <base>/?k=<key>` (followRedirects=false).
 * - Never sends `Origin`, `Sec-Fetch-Site`, or `X-Magpie-Had` headers.
 */
class MagpieApiClient(
    private val prefs: MagpiePreferences,
    private val daemon: MagpieDaemonManager,
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val cookieStore = ConcurrentHashMap<String, List<Cookie>>()

    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            cookieStore[url.host] = cookies
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> = cookieStore[url.host].orEmpty()
    }

    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val noRedirectClient = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    // Dedicated long-poll client (server waits up to 25s on /api/gateway/trace?wait=1).
    private val longPollClient: OkHttpClient by lazy {
        client.newBuilder().readTimeout(40, TimeUnit.SECONDS).build()
    }

    @Volatile
    private var lastRemoteBootstrap: String = ""

    /** The embedded web UI's base URL (no trailing slash); icons resolve against it. */
    fun webBaseUrl(): String = daemon.activeWebUrl().trimEnd('/')

    private fun gwBaseUrl(): String =
        if (prefs.runMode.value == RunMode.REMOTE && prefs.remoteUrl.isNotBlank()) prefs.remoteUrl.trimEnd('/')
        else daemon.localGatewayUrl().trimEnd('/')

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun localCookieHeader(): String = "magpie_web_${daemon.activeWebPort()}=${daemon.activeWebKey()}"

    /** Blocking form for OkHttp interceptors (Coil loads images on its own IO threads). */
    private fun ensureRemoteSessionBlocking() {
        if (prefs.runMode.value != RunMode.REMOTE) return
        val base = webBaseUrl()
        val key = daemon.activeWebKey()
        if (base.isBlank() || key.isBlank()) return
        val stamp = "$base|$key"
        if (lastRemoteBootstrap == stamp) return
        val req = Request.Builder().url("$base/?k=${enc(key)}").get().build()
        noRedirectClient.newCall(req).execute().use { resp ->
            if (resp.code == 303 || resp.isSuccessful) lastRemoteBootstrap = stamp
            else throw MagpieApiException(resp.code, "Remote sign-in failed (${resp.code})")
        }
    }

    /**
     * OkHttp client for Coil's image loader: shares the API client's cookie jar and connection
     * pool, signing only Magpie's own web origin so both `/icons/...` and `/api/icons/...` load.
     */
    val imageHttpClient: OkHttpClient by lazy {
        client.newBuilder()
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val base = webBaseUrl()
                if (base.isBlank() || !req.url.toString().startsWith("$base/")) return@addInterceptor chain.proceed(req)
                if (prefs.runMode.value == RunMode.REMOTE) {
                    runCatching { ensureRemoteSessionBlocking() }
                    chain.proceed(req)
                } else {
                    chain.proceed(req.newBuilder().header("Cookie", localCookieHeader()).build())
                }
            }
            .build()
    }

    fun resetRemoteSession() {
        lastRemoteBootstrap = ""
        cookieStore.clear()
    }

    private fun authRequestBuilder(url: String): Request.Builder =
        Request.Builder().url(url).apply {
            if (prefs.runMode.value != RunMode.REMOTE) header("Cookie", localCookieHeader())
        }

    /** Cancels the underlying OkHttp Call immediately when the coroutine is cancelled. */
    private suspend fun executeCancellable(httpClient: OkHttpClient, req: Request): String =
        suspendCancellableCoroutine { cont ->
            val call = httpClient.newCall(req)
            cont.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (!cont.isCancelled) cont.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    response.use { resp ->
                        val body = resp.body?.string().orEmpty()
                        if (!cont.isCancelled) {
                            if (resp.isSuccessful) cont.resume(body)
                            else cont.resumeWithException(parseError(resp.code, body))
                        }
                    }
                }
            })
        }

    private suspend fun getText(path: String, useLongPoll: Boolean = false): String {
        withContext(Dispatchers.IO) { ensureRemoteSessionBlocking() }
        val req = authRequestBuilder("${webBaseUrl()}$path").get().build()
        return executeCancellable(if (useLongPoll) longPollClient else client, req)
    }

    private suspend fun postText(path: String, payload: String = "{}"): String = withContext(Dispatchers.IO) {
        ensureRemoteSessionBlocking()
        val req = authRequestBuilder("${webBaseUrl()}$path")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw parseError(resp.code, body)
            body
        }
    }

    private suspend inline fun <reified T> getJson(path: String, useLongPoll: Boolean = false): T =
        json.decodeFromString(getText(path, useLongPoll))

    private suspend inline fun <reified T> postJson(path: String, payload: String = "{}"): T =
        json.decodeFromString(postText(path, payload))

    private suspend inline fun <reified T> postJson(path: String, block: JsonObjectBuilder.() -> Unit): T =
        postJson(path, buildJsonObject(block).toString())

    private suspend fun postEmpty(path: String, block: JsonObjectBuilder.() -> Unit) {
        postText(path, buildJsonObject(block).toString())
    }

    private fun parseError(code: Int, body: String): MagpieApiException {
        val msg = runCatching {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.content
        }.getOrNull()
        return MagpieApiException(code, msg?.takeIf { it.isNotBlank() } ?: body.take(240).ifBlank { "HTTP $code" })
    }

    // ---- Remote URL Parser ----

    /** Accepts pasted `http(s)://host:port/?k=<key>` links or bare `host:port`. */
    fun parseRemoteLink(input: String): Pair<String, String>? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "http://$trimmed"
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        val key = parsed.queryParameter("k").orEmpty()
        val base = parsed.newBuilder().query(null).fragment(null).encodedPath("/").build().toString().trimEnd('/')
        return base to key
    }

    // ---- /api/providers & /api/provider/* ----

    suspend fun getProviders(): ProvidersResponse = getJson("/api/providers")

    suspend fun saveProvider(payload: JsonObject): ProvidersResponse = postJson("/api/provider/save", payload.toString())

    suspend fun deleteProvider(id: String): ProvidersResponse = postJson("/api/provider/delete") { put("id", id) }

    suspend fun toggleProvider(id: String, on: Boolean): ProvidersResponse =
        postJson("/api/provider/${if (on) "on" else "off"}") { put("id", id) }

    suspend fun testProvider(id: String): ProviderTestResponse = postJson("/api/provider/test") { put("id", id) }

    /** Sends a live connectivity test targeting a single model on provider [id]. */
    suspend fun testProviderModel(id: String, modelId: String): ProviderTestResponse =
        postJson("/api/provider/test") {
            put("id", id)
            put("test", buildJsonArray { add(JsonPrimitive(modelId)) })
        }

    /**
     * Full read-modify-write save for any provider (plugin, subscription, preset, or custom relay)
     * preserving existing endpoints/metadata while applying model picks, `modelPrefs`, and limits.
     */
    suspend fun saveProviderConfig(
        base: ProviderItem,
        name: String = base.name,
        displayName: String? = null,
        apiKey: String = "",
        chat: String = base.chat,
        responses: String = base.responses,
        anthropic: String = base.anthropic,
        gemini: String = base.gemini,
        modelsURL: String = base.modelsURL,
        balanceURL: String = base.balanceURL,
        models: List<String>? = null,
        byHand: List<String>? = null,
        noModels: Boolean? = null,
        bestInFamily: Boolean? = null,
        freeOnly: Boolean? = null,
        listOff: Boolean? = null,
        unlisted: Boolean = base.unlisted,
        unredacted: Boolean = base.unredacted,
        countFree: Boolean = base.countFree,
        proxy: String? = null,
        priceRate: Double? = null,
        maxConcurrency: Int? = null,
        clearMaxConcurrency: Boolean = false,
        maxRPM: Int? = null,
        firstToken: Int? = null,
        replayReasoning: Boolean? = null,
        passErrors: Boolean? = null,
        streamOff: Boolean? = null,
        streamOnly: Boolean? = null,
        http1: Boolean? = null,
        insecureTLS: Boolean? = null,
        contexts: Map<String, Int>? = null,
        outputs: Map<String, Int>? = null,
        compacts: Map<String, Int>? = null,
        modelPrefs: Map<String, JsonObject>? = null,
    ): ProvidersResponse = postJson("/api/provider/save") {
        put("id", base.id)
        put("name", name.ifBlank { base.name.ifBlank { base.id } })
        if (base.preset.isNotBlank()) put("preset", base.preset)
        if (base.icon.isNotBlank()) put("icon", base.icon)
        if (apiKey.isNotBlank()) put("key", apiKey.trim())
        if (chat.isNotBlank()) put("chat", chat.trim())
        if (responses.isNotBlank()) put("responses", responses.trim())
        if (anthropic.isNotBlank()) put("anthropic", anthropic.trim())
        if (gemini.isNotBlank()) put("gemini", gemini.trim())
        if (modelsURL.isNotBlank()) put("modelsURL", modelsURL.trim())
        if (balanceURL.isNotBlank()) put("balanceURL", balanceURL.trim())
        if (base.headers.isNotEmpty()) put("headers", buildJsonObject { base.headers.forEach { (k, v) -> put(k, v) } })
        put("unlisted", unlisted)
        put("unredacted", unredacted)
        put("countFree", countFree)
        put("searches", base.searches)
        put("models", buildJsonArray { (models ?: base.chosen).forEach { add(JsonPrimitive(it)) } })
        byHand?.let { list -> put("byHand", buildJsonArray { list.forEach { add(JsonPrimitive(it)) } }) }
        displayName?.let { put("displayName", it.trim()) }
        noModels?.let { put("noModels", it) }
        bestInFamily?.let { put("bestInFamily", it) }
        freeOnly?.let { put("freeOnly", it) }
        listOff?.let { put("listOff", it) }
        proxy?.let { put("proxy", it.trim()) }
        priceRate?.let { put("priceRate", it) }
        if (clearMaxConcurrency) put("maxConcurrency", JsonNull) else maxConcurrency?.let { put("maxConcurrency", it) }
        maxRPM?.let { put("maxRPM", it) }
        firstToken?.let { put("firstToken", it) }
        replayReasoning?.let { put("replayReasoning", it) }
        passErrors?.let { put("passErrors", it) }
        streamOff?.let { put("streamOff", it) }
        streamOnly?.let { put("streamOnly", it) }
        http1?.let { put("http1", it) }
        insecureTLS?.let { put("insecureTLS", it) }
        contexts?.let { map -> put("contexts", buildJsonObject { map.forEach { (k, v) -> if (v > 0) put(k, v) } }) }
        outputs?.let { map -> put("outputs", buildJsonObject { map.forEach { (k, v) -> if (v > 0) put(k, v) } }) }
        compacts?.let { map -> put("compacts", buildJsonObject { map.forEach { (k, v) -> if (v > 0) put(k, v) } }) }
        if (!modelPrefs.isNullOrEmpty()) put("modelPrefs", buildJsonObject { modelPrefs.forEach { (k, v) -> put(k, v) } })
    }

    suspend fun checkProviderBalance(id: String): ProviderBalanceResponse = postJson("/api/provider/balance") { put("id", id) }

    suspend fun refreshProviderModels(id: String): ProviderModelsResponse = postJson("/api/provider/models") { put("id", id) }

    // ---- Multi-account & multi-key management (/api/login/*, /api/keys/*, /api/provider/account*, check-in) ----

    /**
     * Go `GET /api/login/usage?agent=<agent>` returns `map[string]SubscriptionQuota` keyed by raw login user
     * (preserving raw key even when `NamedBy` replaces `.user` with an alias). Tolerates array or null.
     */
    suspend fun getLoginUsage(agent: String): List<SubscriptionQuotaItem> {
        val raw = getText("/api/login/usage?agent=${enc(agent)}").trim()
        if (raw.isEmpty() || raw == "null") return emptyList()
        return when (val el = json.parseToJsonElement(raw)) {
            is JsonObject -> el.entries.mapNotNull { (key, value) ->
                if (value !is JsonObject) return@mapNotNull null
                val item = json.decodeFromJsonElement<SubscriptionQuotaItem>(value)
                item.copy(accountKey = key, user = item.user.ifBlank { key }, provider = item.provider.ifBlank { agent })
            }
            is JsonArray -> json.decodeFromJsonElement(el)
            else -> emptyList()
        }
    }

    suspend fun loginAction(action: String, agent: String, user: String, first: Boolean = false, hours: Double = 0.0): ProvidersResponse =
        postJson("/api/login/$action") {
            put("agent", agent)
            put("user", user)
            if (first) put("first", true)
            if (hours > 0.0) put("hours", hours)
        }

    suspend fun setAccountName(providerId: String, account: String, alias: String): ProvidersResponse =
        postJson("/api/provider/accountname") {
            put("id", providerId)
            put("account", account)
            put("alias", alias.trim())
        }

    suspend fun setAccountConcurrency(providerId: String, account: String, limit: Int): ProvidersResponse =
        postJson("/api/provider/accountconcurrency") {
            put("id", providerId)
            put("account", account)
            put("limit", limit.coerceAtLeast(0))
        }

    suspend fun setAccountCap(providerId: String, account: String, capPercent: Double): ProvidersResponse =
        postJson("/api/provider/accountcap") {
            put("id", providerId)
            put("account", account)
            put("cap", capPercent.coerceIn(0.0, 100.0))
        }

    suspend fun setProviderRouting(providerId: String, routing: String): ProvidersResponse =
        postJson("/api/provider/route") {
            put("id", providerId)
            put("routing", routing)
        }

    suspend fun checkinAccount(by: String, key: String): CheckinResultItem =
        postJson("/api/usage/checkin-account") {
            put("by", by)
            put("key", key)
        }

    suspend fun checkinRelay(providerId: String): List<CheckinResultItem> =
        postJson("/api/usage/relay-checkin") { put("provider", providerId) }

    suspend fun setAccountDailyCheckin(key: String, on: Boolean) =
        postEmpty("/api/settings/checkin-account") {
            put("key", key)
            put("on", on)
        }

    suspend fun getPluginCounts(): PluginCountsResponse = getJson("/api/plugins/counts")

    suspend fun likePlugin(name: String, on: Boolean): PluginLikeResponse =
        postJson("/api/plugins/like") {
            put("name", name)
            put("on", on)
        }

    suspend fun keysAction(
        action: String,
        providerId: String,
        ref: String = "",
        name: String = "",
        key: String = "",
        protocol: String = "",
    ): ProvidersResponse = postJson("/api/keys/$action") {
        put("id", providerId)
        if (ref.isNotBlank()) put("ref", ref)
        if (name.isNotBlank()) put("name", name.trim())
        if (key.isNotBlank()) put("key", key.trim())
        if (protocol.isNotBlank()) put("protocol", protocol)
    }

    suspend fun getPluginPages(): List<PluginPageItem> = getJson("/api/plugin-pages")

    // ---- /api/signin ----

    suspend fun startSignIn(agent: String, site: String? = null): SignInState =
        postJson("/api/signin") {
            put("agent", agent)
            put("away", true)
            if (!site.isNullOrBlank()) put("site", site)
        }

    suspend fun pollSignIn(id: String): SignInState = getJson("/api/signin/${enc(id)}")

    suspend fun submitSignInCallback(id: String, callbackUrlOrCode: String) =
        postEmpty("/api/signin/${enc(id)}/callback") { put("url", callbackUrlOrCode) }

    suspend fun cancelSignIn(id: String) {
        postText("/api/signin/${enc(id)}/cancel", "{}")
    }

    // ---- /api/groups ----

    suspend fun getGroups(): GroupsResponse = getJson("/api/groups")

    suspend fun saveGroup(payload: JsonObject): GroupsResponse = postJson("/api/groups/save", payload.toString())

    suspend fun deleteGroup(id: String): GroupsResponse = postJson("/api/groups/delete") { put("id", id) }

    /** Note: Go route is /api/groups/switch (not /toggle). */
    suspend fun switchGroup(id: String, on: Boolean): GroupsResponse =
        postJson("/api/groups/switch") {
            put("id", id)
            put("on", on)
        }

    // ---- /api/gateway/trace & /history & /route & /api/context ----

    suspend fun getTrace(after: Long = 0, wait: Boolean = false, owners: Int? = null): TraceResponse {
        val qs = buildString {
            append("?after=").append(after)
            if (wait) append("&wait=1")
            if (owners != null) append("&owners=").append(owners)
        }
        return getJson("/api/gateway/trace$qs", useLongPoll = wait)
    }

    suspend fun getRouteHistory(day: String? = null): RouteHistoryResponse =
        getJson("/api/gateway/history${if (day.isNullOrBlank()) "" else "?day=${enc(day)}"}")

    suspend fun getRouteDetail(id: Long, day: String): RouteItem =
        getJson("/api/gateway/route?id=$id&day=${enc(day)}")

    suspend fun getContext(days: Int = 1): ContextResponse =
        getJson("/api/context?days=${days.coerceIn(1, 30)}")

    suspend fun getContextSession(agent: String, id: String, from: String? = null, to: String? = null): ContextSession? {
        val qs = buildString {
            append("?agent=").append(enc(agent)).append("&id=").append(enc(id))
            if (!from.isNullOrBlank()) append("&from=").append(enc(from))
            if (!to.isNullOrBlank()) append("&to=").append(enc(to))
        }
        return getJson<ContextSessionResponse>("/api/context/session$qs").session
    }

    // ---- /api/caller-keys (*-key suffix!) ----

    suspend fun getCallerKeys(): CallerKeysResponse = getJson("/api/caller-keys")

    suspend fun addCallerKey(name: String): CallerKeysResponse =
        postJson("/api/caller-keys/add-key") { put("name", name) }

    suspend fun toggleCallerKey(keyId: String, on: Boolean): CallerKeysResponse =
        postJson("/api/caller-keys/${if (on) "on-key" else "off-key"}") { put("key", keyId) }

    suspend fun removeCallerKey(keyId: String): CallerKeysResponse =
        postJson("/api/caller-keys/remove-key") { put("key", keyId) }

    suspend fun copyCallerKey(keyId: String): String =
        postJson<CallerKeysResponse>("/api/caller-keys/copy-key") { put("key", keyId) }.secret

    suspend fun setCallerKeyAlias(keyId: String, from: String, to: String): CallerKeysResponse =
        postJson("/api/caller-keys/aliases-key") {
            put("key", keyId)
            put("aliases", buildJsonObject { if (to.isNotBlank()) put(from, to) })
        }

    suspend fun ensureCallerKeyForAgent(agentId: String, displayName: String): Pair<String, String> {
        val savedId = prefs.agentCallerKeyId(agentId)
        val savedSecret = prefs.agentCallerKeySecret(agentId)
        if (savedId.isNotBlank() && savedSecret.isNotBlank()) return savedId to savedSecret
        val keyName = "mobile-$agentId"
        val existing = runCatching { getCallerKeys().keys.firstOrNull { it.name == keyName } }.getOrNull()
        if (existing != null) {
            val secret = runCatching { copyCallerKey(existing.id) }.getOrDefault("")
            if (secret.isNotBlank()) {
                prefs.setAgentCallerKey(agentId, existing.id, secret)
                return existing.id to secret
            }
        }
        val created = addCallerKey(keyName)
        val id = (created.keys.firstOrNull { it.name == keyName } ?: created.keys.lastOrNull())?.id.orEmpty()
        val secret = created.secret
        if (id.isNotBlank() && secret.isNotBlank()) prefs.setAgentCallerKey(agentId, id, secret)
        return id to secret
    }

    // ---- /api/usage, /requests, /quotas ----

    suspend fun getUsage(period: String = "7d"): UsageResponse =
        getJson("/api/usage?period=$period&tz=${enc(TimeZone.getDefault().id)}")

    suspend fun getUsageRequests(period: String = "7d", offset: Int = 0, limit: Int = 50): UsageRequestsResponse =
        getJson("/api/usage/requests?period=$period&tz=${enc(TimeZone.getDefault().id)}&offset=$offset&limit=$limit")

    suspend fun getQuotas(asked: Boolean = false): List<SubscriptionQuotaItem> =
        getJson("/api/usage/quotas${if (asked) "?asked=1" else "?open=1"}")

    suspend fun refreshQuota(provider: String, user: String? = null): List<SubscriptionQuotaItem> {
        val qs = buildString {
            append("?provider=").append(enc(provider))
            if (!user.isNullOrBlank()) append("&user=").append(enc(user))
        }
        return postJson("/api/usage/quotas/refresh$qs")
    }

    // ---- /api/masking/summary ----

    /** Always sends ?days= because omitting defaults to 1 day. */
    suspend fun getMaskingSummary(days: Int = 7): MaskingSummaryResponse =
        getJson("/api/masking/summary?days=${days.coerceIn(1, 30)}")

    suspend fun previewMasking(text: String): MaskingPreviewResponse =
        postJson("/api/masking/preview") { put("text", text) }

    // ---- /api/plugins ----

    suspend fun getPlugins(): PluginsResponse = getJson("/api/plugins")

    suspend fun getPluginListings(wait: Boolean = false): PluginListingsResponse =
        getJson("/api/plugins/listings${if (wait) "?wait=1" else ""}")

    suspend fun setPluginMirror(on: Boolean): Boolean {
        val obj = json.parseToJsonElement(postText("/api/plugins/mirror", buildJsonObject { put("on", on) }.toString())).jsonObject
        return obj["mirror"]?.jsonPrimitive?.booleanOrNull ?: on
    }

    /** What npm says of the named packages (version, publisher, weekly downloads, icon). Go takes <= 100 names. */
    suspend fun getPluginNpm(names: Collection<String>, wait: Boolean = false): PluginNpmResponse {
        val list = names.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(100)
        if (list.isEmpty()) return PluginNpmResponse()
        val qs = "/api/plugins/npm?${if (wait) "wait=1&" else ""}names=${enc(list.joinToString(","))}"
        return getJson(qs)
    }

    suspend fun pluginOp(
        op: String,
        spec: String = "",
        off: Boolean? = null,
        seen: Int? = null,
        value: String? = null,
        options: JsonObject? = null,
        clearOptions: Boolean = false,
    ): PluginsResponse = postJson("/api/plugins/$op") {
        if (spec.isNotBlank()) put("spec", spec)
        if (off != null) put("off", off)
        if (seen != null) put("seen", seen)
        if (value != null) put("value", value)
        if (clearOptions) put("options", JsonNull) else if (options != null) put("options", options)
    }

    suspend fun getPluginUpdates(): PluginUpdatesResponse = getJson("/api/plugins/updates")

    suspend fun checkPluginUpdates(spec: String = ""): PluginCheckResponse =
        postJson("/api/plugins/check") { if (spec.isNotBlank()) put("spec", spec) }

    suspend fun updateAllPlugins(): PluginsResponse = pluginOp("update")

    suspend fun getPluginProgress(): PluginProgressResponse = getJson("/api/plugins/progress")

    suspend fun setPluginAutoUpdate(spec: String, value: String): PluginsResponse =
        pluginOp("autoupdate", spec = spec, value = value)

    suspend fun getPluginGithub(wait: Boolean = false, again: Boolean = false): PluginGithubResponse =
        getJson("/api/plugins/github${when { again -> "?again=1"; wait -> "?wait=1"; else -> "" }}")

    suspend fun searchPluginsNpm(query: String): PluginSearchResponse {
        val q = query.trim()
        return if (q.isEmpty()) PluginSearchResponse() else getJson("/api/plugins/search?q=${enc(q)}")
    }

    suspend fun getPluginPage(name: String, lang: String = "zh-CN"): PluginPageResponse =
        getJson("/api/plugins/page?name=${enc(name)}&lang=${enc(lang)}")

    suspend fun getBuiltinPlugins(): List<BuiltinPluginItem> = getJson("/api/plugins/builtin")

    suspend fun setBuiltinPlugin(id: String, on: Boolean): List<BuiltinPluginItem> =
        postJson("/api/plugins/builtin") {
            put("id", id)
            put("on", on)
        }

    suspend fun setPluginProviderOption(providerPid: String, key: String, on: Boolean) =
        postEmpty("/api/settings/plugin-option") {
            put("provider", providerPid)
            put("key", key)
            put("on", on)
        }

    suspend fun setPluginToolsOn(pluginName: String, on: Boolean) =
        postEmpty("/api/library/servers/plugin-on") {
            put("name", pluginName)
            put("on", on)
        }

    suspend fun promptPluginSignIn(
        providerPid: String,
        method: Int = 0,
        inputs: Map<String, String> = emptyMap(),
        key: String = "",
        value: String = "",
    ): PluginPromptResponse = postJson("/api/plugin-signin/prompt") {
        put("provider", providerPid)
        put("method", method)
        put("inputs", buildJsonObject { inputs.forEach { (k, v) -> put(k, v) } })
        if (key.isNotBlank()) {
            put("key", key)
            put("value", value)
        }
    }

    suspend fun startPluginSignIn(
        providerPid: String,
        method: Int = 0,
        inputs: Map<String, String> = emptyMap(),
        key: String? = null,
    ): SignInState = postJson("/api/plugin-signin") {
        put("provider", providerPid)
        put("method", method)
        if (inputs.isNotEmpty()) put("inputs", buildJsonObject { inputs.forEach { (k, v) -> put(k, v) } })
        if (!key.isNullOrBlank()) put("key", key)
    }

    // ---- /api/settings (ALWAYS full read-modify-write!) ----

    suspend fun getSettings(): SettingsSummary = parseSettingsSummary(json.parseToJsonElement(getText("/api/settings")).jsonObject)

    /** Fetches full /api/settings JSON, merges [changes], and POSTs the full object back. */
    suspend fun updateSettings(changes: Map<String, JsonElement>): SettingsSummary {
        val current = json.parseToJsonElement(getText("/api/settings")).jsonObject
        val merged = JsonObject(current.toMutableMap().apply { changes.forEach { (k, v) -> put(k, v) } })
        return parseSettingsSummary(json.parseToJsonElement(postText("/api/settings", merged.toString())).jsonObject)
    }

    suspend fun setLanSharing(on: Boolean): SettingsSummary =
        parseSettingsSummary(json.parseToJsonElement(postText("/api/settings/lan", buildJsonObject { put("on", on) }.toString())).jsonObject)

    suspend fun setGatewayPort(port: Int): Int {
        val resp = json.parseToJsonElement(postText("/api/settings/port", buildJsonObject { put("port", port) }.toString())).jsonObject
        return resp["port"]?.jsonObject?.get("port")?.jsonPrimitive?.intOrNull ?: port
    }

    private fun parseSettingsSummary(obj: JsonObject): SettingsSummary =
        json.decodeFromJsonElement<SettingsSummary>(obj).copy(raw = obj)

    // ---- /api/davsync, /api/backup/export ----

    suspend fun getDavSync(): DavSyncView = getJson("/api/davsync")

    suspend fun saveDavSync(
        url: String,
        user: String,
        password: String,
        passphrase: String,
        endpoint: String = "",
        region: String = "",
    ): DavSyncView = postJson("/api/davsync/save") {
        put("url", url.trim())
        if (user.isNotBlank()) put("user", user.trim())
        if (password.isNotBlank()) put("password", password)
        put("passphrase", passphrase)
        if (endpoint.isNotBlank()) put("endpoint", endpoint.trim())
        if (region.isNotBlank()) put("region", region.trim())
        put("keys", true)
        put("agents", false)
    }

    suspend fun disableDavSync(): DavSyncView = postJson("/api/davsync/off")

    suspend fun triggerDavSyncNow(): DavSyncView = postJson("/api/davsync/now")

    suspend fun exportBackup(passphrase: String): BackupExportResponse =
        postJson("/api/backup/export") {
            put("pass", passphrase)
            put("keys", true)
            put("library", true)
            put("skills", true)
            put("mcp", true)
            put("memory", true)
            put("usage", true)
        }

    // ---- GET /v1/models live probe (verify real agent connectivity & exposed model IDs) ----

    suspend fun probeGatewayModels(gatewayUrl: String, apiKey: String): GatewayProbeResult =
        withContext(Dispatchers.IO) {
            val base = gatewayUrl.trimEnd('/').ifBlank { gwBaseUrl() }
            val startNs = System.nanoTime()
            val req = Request.Builder()
                .url("$base/v1/models")
                .header("Authorization", "Bearer ${apiKey.ifBlank { "magpie" }}")
                .header("Cache-Control", "no-cache, no-store")
                .header("Pragma", "no-cache")
                .get()
                .build()
            runCatching {
                client.newCall(req).execute().use { resp ->
                    val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        return@withContext GatewayProbeResult(false, elapsedMs, emptyList(), "HTTP ${resp.code}: ${text.take(140)}")
                    }
                    val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                    val ids = root?.get("data")?.jsonArray?.mapNotNull { el ->
                        (el as? JsonObject)?.get("id")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    }.orEmpty()
                    GatewayProbeResult(true, elapsedMs, ids)
                }
            }.getOrElse { err ->
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                GatewayProbeResult(false, elapsedMs, emptyList(), err.message ?: "无法连接本机网关")
            }
        }

    // ---- POST /v1/magpie/agent-config (for Termux CLI agents) ----

    suspend fun generateAgentConfig(agent: String, gatewayUrl: String, callerKey: String, model: String = ""): AgentConfigResponse =
        withContext(Dispatchers.IO) {
            val payload = buildJsonObject {
                put("agent", agent)
                put("url", gatewayUrl.trimEnd('/'))
                put("key", callerKey)
                if (model.isNotBlank()) put("model", model)
            }
            val req = Request.Builder()
                .url("${gwBaseUrl()}/v1/magpie/agent-config")
                .header("Authorization", "Bearer $callerKey")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw parseError(resp.code, text)
                val parsed = runCatching { json.parseToJsonElement(text) }.getOrNull()
                val obj = parsed as? JsonObject
                val files = obj?.get("files")?.jsonArray?.mapNotNull { el ->
                    val fo = el as? JsonObject ?: return@mapNotNull null
                    val path = fo["path"]?.jsonPrimitive?.content.orEmpty()
                    if (path.isBlank()) null else AgentConfigFile(path, fo["content"]?.jsonPrimitive?.content.orEmpty())
                }.orEmpty()
                val notes = obj?.get("notes")?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
                AgentConfigResponse(files = files, notes = notes, raw = parsed)
            }
        }
}
