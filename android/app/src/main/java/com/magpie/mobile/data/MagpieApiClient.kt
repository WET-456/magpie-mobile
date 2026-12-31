package com.magpie.mobile.data

import com.magpie.mobile.core.MagpieDaemonManager
import com.magpie.mobile.core.MagpiePreferences
import com.magpie.mobile.core.RunMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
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

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return cookieStore[url.host].orEmpty()
        }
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
        client.newBuilder()
            .readTimeout(40, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var lastRemoteBootstrap: String = ""

    /** The embedded web UI's base URL (no trailing slash); icons resolve against it. */
    fun webBaseUrl(): String = daemon.activeWebUrl().trimEnd('/')
    private fun gwBaseUrl(): String =
        if (prefs.runMode.value == RunMode.REMOTE && prefs.remoteUrl.isNotBlank()) prefs.remoteUrl.trimEnd('/')
        else daemon.localGatewayUrl().trimEnd('/')

    @Suppress("RedundantSuspendModifier")
    private suspend fun ensureRemoteSession() = ensureRemoteSessionBlocking()

    /** Blocking form for OkHttp interceptors (Coil loads images on its own IO threads). */
    private fun ensureRemoteSessionBlocking() {
        if (prefs.runMode.value != RunMode.REMOTE) return
        val base = webBaseUrl()
        val key = daemon.activeWebKey()
        if (base.isBlank() || key.isBlank()) return
        val stamp = "$base|$key"
        if (lastRemoteBootstrap == stamp) return
        val encoded = URLEncoder.encode(key, "UTF-8")
        val req = Request.Builder()
            .url("$base/?k=$encoded")
            .get()
            .build()
        noRedirectClient.newCall(req).execute().use { resp ->
            if (resp.code == 303 || resp.isSuccessful) {
                lastRemoteBootstrap = stamp
            } else {
                throw MagpieApiException(resp.code, "Remote sign-in failed (${resp.code})")
            }
        }
    }

    /**
     * OkHttp client for Coil's image loader: shares the API client's cookie jar and connection
     * pool, and signs requests to Magpie's own web origin the same way the API does, so both
     * bundled `/icons/...` and authenticated `/api/icons/...` load. Other hosts get no cookie.
     */
    val imageHttpClient: OkHttpClient by lazy {
        client.newBuilder()
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val base = webBaseUrl()
                val sameOrigin = base.isNotBlank() && req.url.toString().startsWith("$base/")
                if (!sameOrigin) return@addInterceptor chain.proceed(req)
                if (prefs.runMode.value == RunMode.REMOTE) {
                    runCatching { ensureRemoteSessionBlocking() }
                    chain.proceed(req)
                } else {
                    val port = daemon.activeWebPort()
                    val key = daemon.activeWebKey()
                    chain.proceed(req.newBuilder().header("Cookie", "magpie_web_$port=$key").build())
                }
            }
            .build()
    }

    fun resetRemoteSession() {
        lastRemoteBootstrap = ""
        cookieStore.clear()
    }

    private fun authRequestBuilder(url: String): Request.Builder {
        val builder = Request.Builder().url(url)
        if (prefs.runMode.value != RunMode.REMOTE) {
            val port = daemon.activeWebPort()
            val key = daemon.activeWebKey()
            builder.header("Cookie", "magpie_web_$port=$key")
        }
        return builder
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
        withContext(Dispatchers.IO) { ensureRemoteSession() }
        val req = authRequestBuilder("${webBaseUrl()}$path").get().build()
        return executeCancellable(if (useLongPoll) longPollClient else client, req)
    }

    private suspend fun postText(path: String, payload: String = "{}"): String = withContext(Dispatchers.IO) {
        ensureRemoteSession()
        val req = authRequestBuilder("${webBaseUrl()}$path")
            .post(payload.toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw parseError(resp.code, body)
            body
        }
    }

    private fun parseError(code: Int, body: String): MagpieApiException {
        val msg = runCatching {
            val obj = json.parseToJsonElement(body).jsonObject
            obj["error"]?.jsonPrimitive?.content
        }.getOrNull()
        return MagpieApiException(code, msg?.takeIf { it.isNotBlank() } ?: body.take(240).ifBlank { "HTTP $code" })
    }

    // ---- Remote URL Parser ----

    /**
     * Accepts pasted `http(s)://host:port/?k=<key>` links or bare `host:port`.
     */
    fun parseRemoteLink(input: String): Pair<String, String>? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "http://$trimmed"
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        val key = parsed.queryParameter("k").orEmpty()
        val base = parsed.newBuilder().query(null).fragment(null).encodedPath("/").build().toString().trimEnd('/')
        return base to key
    }

    // ---- /api/state (with shareOptions resolution) ----

    suspend fun getState(): StateResponse {
        val raw = json.decodeFromString(StateResponse.serializer(), getText("/api/state"))
        return resolveSharedOptions(raw)
    }

    private fun resolveSharedOptions(state: StateResponse): StateResponse {
        if (state.optionLists.isEmpty() || state.options.isEmpty()) return state
        val resolvedAgents = state.agents.map { agent ->
            val fields = agent.fields.map { f ->
                if (f.options != null || f.list <= 0 || f.list > state.optionLists.size) f
                else {
                    val indices = state.optionLists[f.list - 1]
                    val opts = indices.mapNotNull { idx ->
                        state.options.getOrNull(idx)?.let { opt ->
                            if (opt.fastFor == "*") opt.copy(fastFor = agent.id) else opt
                        }
                    }
                    f.copy(options = opts)
                }
            }
            agent.copy(fields = fields)
        }
        return state.copy(agents = resolvedAgents)
    }

    // ---- /api/providers & /api/provider/* ----

    suspend fun getProviders(): ProvidersResponse =
        json.decodeFromString(ProvidersResponse.serializer(), getText("/api/providers"))

    suspend fun saveProvider(payload: JsonObject): ProvidersResponse =
        json.decodeFromString(ProvidersResponse.serializer(), postText("/api/provider/save", payload.toString()))

    suspend fun deleteProvider(id: String): ProvidersResponse =
        json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/provider/delete", buildJsonObject { put("id", id) }.toString())
        )

    suspend fun toggleProvider(id: String, on: Boolean): ProvidersResponse {
        val action = if (on) "on" else "off"
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/provider/$action", buildJsonObject { put("id", id) }.toString())
        )
    }

    suspend fun testProvider(id: String): ProviderTestResponse =
        json.decodeFromString(
            ProviderTestResponse.serializer(),
            postText("/api/provider/test", buildJsonObject { put("id", id) }.toString())
        )

    /** Sends a live connectivity test targeting a single model on provider [id]. */
    suspend fun testProviderModel(id: String, modelId: String): ProviderTestResponse {
        val payload = buildJsonObject {
            put("id", id)
            put("test", buildJsonArray { add(JsonPrimitive(modelId)) })
        }
        return json.decodeFromString(
            ProviderTestResponse.serializer(),
            postText("/api/provider/test", payload.toString()),
        )
    }

    /**
     * Full read-modify-write save for any provider (plugin, subscription, preset, or custom relay)
     * preserving existing endpoints/metadata while applying model exposure picks, by-hand custom
     * model IDs, per-model `modelPrefs`, `contexts`, `outputs`, `compacts`, and provider-level options.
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
    ): ProvidersResponse {
        val payload = buildJsonObject {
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
            if (base.headers.isNotEmpty()) {
                put("headers", buildJsonObject { base.headers.forEach { (k, v) -> put(k, v) } })
            }
            put("unlisted", unlisted)
            put("unredacted", unredacted)
            put("countFree", countFree)
            put("searches", base.searches)
            val chosenModels = models ?: base.chosen
            if (chosenModels.isNotEmpty()) {
                put("models", buildJsonArray { chosenModels.forEach { add(JsonPrimitive(it)) } })
            } else {
                put("models", buildJsonArray {})
            }
            if (byHand != null) {
                put("byHand", buildJsonArray { byHand.forEach { add(JsonPrimitive(it)) } })
            }
            displayName?.let { put("displayName", it.trim()) }
            noModels?.let { put("noModels", it) }
            bestInFamily?.let { put("bestInFamily", it) }
            freeOnly?.let { put("freeOnly", it) }
            listOff?.let { put("listOff", it) }
            proxy?.let { put("proxy", it.trim()) }
            priceRate?.let { put("priceRate", it) }
            if (clearMaxConcurrency) {
                put("maxConcurrency", JsonNull)
            } else if (maxConcurrency != null) {
                put("maxConcurrency", maxConcurrency)
            }
            maxRPM?.let { put("maxRPM", it) }
            firstToken?.let { put("firstToken", it) }
            replayReasoning?.let { put("replayReasoning", it) }
            passErrors?.let { put("passErrors", it) }
            streamOff?.let { put("streamOff", it) }
            streamOnly?.let { put("streamOnly", it) }
            http1?.let { put("http1", it) }
            insecureTLS?.let { put("insecureTLS", it) }
            contexts?.let { map ->
                put("contexts", buildJsonObject { map.forEach { (k, v) -> if (v > 0) put(k, v) } })
            }
            outputs?.let { map ->
                put("outputs", buildJsonObject { map.forEach { (k, v) -> if (v > 0) put(k, v) } })
            }
            compacts?.let { map ->
                put("compacts", buildJsonObject { map.forEach { (k, v) -> if (v > 0) put(k, v) } })
            }
            if (!modelPrefs.isNullOrEmpty()) {
                put("modelPrefs", buildJsonObject { modelPrefs.forEach { (k, v) -> put(k, v) } })
            }
        }
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/provider/save", payload.toString()),
        )
    }

    suspend fun checkProviderBalance(id: String): ProviderBalanceResponse =
        json.decodeFromString(
            ProviderBalanceResponse.serializer(),
            postText("/api/provider/balance", buildJsonObject { put("id", id) }.toString())
        )

    suspend fun refreshProviderModels(id: String): ProviderModelsResponse =
        json.decodeFromString(
            ProviderModelsResponse.serializer(),
            postText("/api/provider/models", buildJsonObject { put("id", id) }.toString())
        )

    // ---- Multi-account & multi-key management (/api/login/*, /api/keys/*, /api/provider/account*, check-in) ----

    /**
     * Go `GET /api/login/usage?agent=<agent>` (`internal/gui/providers.go:5090`) returns a JSON
     * object `map[string]SubscriptionQuota` keyed by raw login user (preserving the raw key even
     * when `NamedBy` replaces `.user` with an alias). Also tolerates a JSON array or null.
     */
    suspend fun getLoginUsage(agent: String): List<SubscriptionQuotaItem> {
        val raw = getText("/api/login/usage?agent=${URLEncoder.encode(agent, "UTF-8")}").trim()
        if (raw.isEmpty() || raw == "null") return emptyList()
        val el = json.parseToJsonElement(raw)
        return when (el) {
            is JsonObject -> el.entries.mapNotNull { (key, value) ->
                if (value !is JsonObject) return@mapNotNull null
                val item = json.decodeFromJsonElement(SubscriptionQuotaItem.serializer(), value)
                item.copy(
                    accountKey = key,
                    user = item.user.ifBlank { key },
                    provider = item.provider.ifBlank { agent },
                )
            }
            is JsonArray -> json.decodeFromJsonElement(
                kotlinx.serialization.builtins.ListSerializer(SubscriptionQuotaItem.serializer()),
                el,
            )
            else -> emptyList()
        }
    }

    /** Go handler is `POST /api/usage/quotas/refresh?provider=<id>[&user=<user>]` (`internal/gui/usage.go:506`). */
    suspend fun refreshAccountQuota(providerId: String, user: String = ""): List<SubscriptionQuotaItem> {
        val qs = buildString {
            append("?provider=").append(URLEncoder.encode(providerId, "UTF-8"))
            if (user.isNotBlank()) append("&user=").append(URLEncoder.encode(user, "UTF-8"))
        }
        return json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(SubscriptionQuotaItem.serializer()),
            postText("/api/usage/quotas/refresh$qs"),
        )
    }

    suspend fun loginAction(
        action: String,
        agent: String,
        user: String,
        first: Boolean = false,
        hours: Double = 0.0,
    ): ProvidersResponse {
        val body = buildJsonObject {
            put("agent", agent)
            put("user", user)
            if (first) put("first", true)
            if (hours > 0.0) put("hours", hours)
        }
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/login/$action", body.toString()),
        )
    }

    suspend fun setAccountName(providerId: String, account: String, alias: String): ProvidersResponse {
        val body = buildJsonObject {
            put("id", providerId)
            put("account", account)
            put("alias", alias.trim())
        }
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/provider/accountname", body.toString()),
        )
    }

    suspend fun setAccountConcurrency(providerId: String, account: String, limit: Int): ProvidersResponse {
        val body = buildJsonObject {
            put("id", providerId)
            put("account", account)
            put("limit", limit.coerceAtLeast(0))
        }
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/provider/accountconcurrency", body.toString()),
        )
    }

    suspend fun setAccountCap(providerId: String, account: String, capPercent: Double): ProvidersResponse {
        val body = buildJsonObject {
            put("id", providerId)
            put("account", account)
            put("cap", capPercent.coerceIn(0.0, 100.0))
        }
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/provider/accountcap", body.toString()),
        )
    }

    suspend fun setProviderRouting(providerId: String, routing: String): ProvidersResponse {
        val body = buildJsonObject {
            put("id", providerId)
            put("routing", routing)
        }
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/provider/route", body.toString()),
        )
    }

    suspend fun checkinAccount(by: String, key: String): CheckinResultItem {
        val body = buildJsonObject {
            put("by", by)
            put("key", key)
        }
        return json.decodeFromString(
            CheckinResultItem.serializer(),
            postText("/api/usage/checkin-account", body.toString()),
        )
    }

    suspend fun checkinRelay(providerId: String): List<CheckinResultItem> {
        val body = buildJsonObject { put("provider", providerId) }
        return json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(CheckinResultItem.serializer()),
            postText("/api/usage/relay-checkin", body.toString()),
        )
    }

    suspend fun setAccountDailyCheckin(key: String, on: Boolean) {
        val body = buildJsonObject {
            put("key", key)
            put("on", on)
        }
        postText("/api/settings/checkin-account", body.toString())
    }

    suspend fun getPluginCounts(): PluginCountsResponse =
        json.decodeFromString(PluginCountsResponse.serializer(), getText("/api/plugins/counts"))

    suspend fun likePlugin(name: String, on: Boolean): PluginLikeResponse {
        val body = buildJsonObject {
            put("name", name)
            put("on", on)
        }
        return json.decodeFromString(
            PluginLikeResponse.serializer(),
            postText("/api/plugins/like", body.toString()),
        )
    }

    suspend fun keysAction(
        action: String,
        providerId: String,
        ref: String = "",
        name: String = "",
        key: String = "",
        protocol: String = "",
    ): ProvidersResponse {
        val body = buildJsonObject {
            put("id", providerId)
            if (ref.isNotBlank()) put("ref", ref)
            if (name.isNotBlank()) put("name", name.trim())
            if (key.isNotBlank()) put("key", key.trim())
            if (protocol.isNotBlank()) put("protocol", protocol)
        }
        return json.decodeFromString(
            ProvidersResponse.serializer(),
            postText("/api/keys/$action", body.toString()),
        )
    }

    suspend fun getPluginPages(): List<PluginPageItem> =
        json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(PluginPageItem.serializer()),
            getText("/api/plugin-pages"),
        )

    // ---- /api/signin ----

    suspend fun startSignIn(agent: String, site: String? = null): SignInState {
        val body = buildJsonObject {
            put("agent", agent)
            put("away", true)
            if (!site.isNullOrBlank()) put("site", site)
        }
        return json.decodeFromString(SignInState.serializer(), postText("/api/signin", body.toString()))
    }

    suspend fun pollSignIn(id: String): SignInState =
        json.decodeFromString(SignInState.serializer(), getText("/api/signin/${URLEncoder.encode(id, "UTF-8")}"))

    suspend fun submitSignInCallback(id: String, callbackUrlOrCode: String) {
        postText(
            "/api/signin/${URLEncoder.encode(id, "UTF-8")}/callback",
            buildJsonObject { put("url", callbackUrlOrCode) }.toString()
        )
    }

    suspend fun cancelSignIn(id: String) {
        postText("/api/signin/${URLEncoder.encode(id, "UTF-8")}/cancel", "{}")
    }

    // ---- /api/groups ----

    suspend fun getGroups(): GroupsResponse =
        json.decodeFromString(GroupsResponse.serializer(), getText("/api/groups"))

    suspend fun saveGroup(payload: JsonObject): GroupsResponse =
        json.decodeFromString(GroupsResponse.serializer(), postText("/api/groups/save", payload.toString()))

    suspend fun deleteGroup(id: String): GroupsResponse =
        json.decodeFromString(
            GroupsResponse.serializer(),
            postText("/api/groups/delete", buildJsonObject { put("id", id) }.toString())
        )

    /** Note: Go route is /api/groups/switch (not /toggle). */
    suspend fun switchGroup(id: String, on: Boolean): GroupsResponse =
        json.decodeFromString(
            GroupsResponse.serializer(),
            postText("/api/groups/switch", buildJsonObject { put("id", id); put("on", on) }.toString())
        )

    suspend fun pinGroup(id: String, on: Boolean): GroupsResponse =
        json.decodeFromString(
            GroupsResponse.serializer(),
            postText("/api/groups/pin", buildJsonObject { put("id", id); put("on", on) }.toString())
        )

    // ---- /api/gateway/trace & /history & /route & /api/context ----

    suspend fun getTrace(after: Long = 0, wait: Boolean = false, owners: Int? = null): TraceResponse {
        val qs = buildString {
            append("?after=").append(after)
            if (wait) append("&wait=1")
            if (owners != null) append("&owners=").append(owners)
        }
        return json.decodeFromString(TraceResponse.serializer(), getText("/api/gateway/trace$qs", useLongPoll = wait))
    }

    suspend fun getRouteHistory(day: String? = null): RouteHistoryResponse {
        val qs = if (day.isNullOrBlank()) "" else "?day=${URLEncoder.encode(day, "UTF-8")}"
        return json.decodeFromString(RouteHistoryResponse.serializer(), getText("/api/gateway/history$qs"))
    }

    suspend fun getRouteDetail(id: Long, day: String): RouteItem =
        json.decodeFromString(
            RouteItem.serializer(),
            getText("/api/gateway/route?id=$id&day=${URLEncoder.encode(day, "UTF-8")}")
        )

    suspend fun getContext(days: Int = 1): ContextResponse =
        json.decodeFromString(ContextResponse.serializer(), getText("/api/context?days=${days.coerceIn(1, 30)}"))

    suspend fun getContextSession(
        agent: String,
        id: String,
        from: String? = null,
        to: String? = null,
    ): ContextSession? {
        val qs = buildString {
            append("?agent=").append(URLEncoder.encode(agent, "UTF-8"))
            append("&id=").append(URLEncoder.encode(id, "UTF-8"))
            if (!from.isNullOrBlank()) append("&from=").append(URLEncoder.encode(from, "UTF-8"))
            if (!to.isNullOrBlank()) append("&to=").append(URLEncoder.encode(to, "UTF-8"))
        }
        val resp = json.decodeFromString(ContextSessionResponse.serializer(), getText("/api/context/session$qs"))
        return resp.session
    }

    // ---- /api/caller-keys (*-key suffix!) ----

    suspend fun getCallerKeys(): CallerKeysResponse =
        json.decodeFromString(CallerKeysResponse.serializer(), getText("/api/caller-keys"))

    suspend fun addCallerKey(name: String): CallerKeysResponse =
        json.decodeFromString(
            CallerKeysResponse.serializer(),
            postText("/api/caller-keys/add-key", buildJsonObject { put("name", name) }.toString())
        )

    suspend fun toggleCallerKey(keyId: String, on: Boolean): CallerKeysResponse {
        val action = if (on) "on-key" else "off-key"
        return json.decodeFromString(
            CallerKeysResponse.serializer(),
            postText("/api/caller-keys/$action", buildJsonObject { put("key", keyId) }.toString())
        )
    }

    suspend fun removeCallerKey(keyId: String): CallerKeysResponse =
        json.decodeFromString(
            CallerKeysResponse.serializer(),
            postText("/api/caller-keys/remove-key", buildJsonObject { put("key", keyId) }.toString())
        )

    suspend fun copyCallerKey(keyId: String): String {
        val resp = json.decodeFromString(
            CallerKeysResponse.serializer(),
            postText("/api/caller-keys/copy-key", buildJsonObject { put("key", keyId) }.toString())
        )
        return resp.secret
    }

    suspend fun setCallerKeyAlias(keyId: String, from: String, to: String): CallerKeysResponse {
        val body = buildJsonObject {
            put("key", keyId)
            put("aliases", buildJsonObject {
                if (to.isNotBlank()) put(from, to)
            })
        }
        return json.decodeFromString(
            CallerKeysResponse.serializer(),
            postText("/api/caller-keys/aliases-key", body.toString())
        )
    }

    suspend fun ensureCallerKeyForAgent(agentId: String, displayName: String): Pair<String, String> {
        val savedId = prefs.agentCallerKeyId(agentId)
        val savedSecret = prefs.agentCallerKeySecret(agentId)
        if (savedId.isNotBlank() && savedSecret.isNotBlank()) {
            return savedId to savedSecret
        }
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
        val item = created.keys.firstOrNull { it.name == keyName }
            ?: created.keys.lastOrNull()
        val id = item?.id.orEmpty()
        val secret = created.secret
        if (id.isNotBlank() && secret.isNotBlank()) {
            prefs.setAgentCallerKey(agentId, id, secret)
        }
        return id to secret
    }

    // ---- /api/usage, /requests, /quotas ----

    suspend fun getUsage(period: String = "7d"): UsageResponse {
        val tz = URLEncoder.encode(TimeZone.getDefault().id, "UTF-8")
        return json.decodeFromString(
            UsageResponse.serializer(),
            getText("/api/usage?period=$period&tz=$tz")
        )
    }

    suspend fun getUsageRequests(period: String = "7d", offset: Int = 0, limit: Int = 50): UsageRequestsResponse {
        val tz = URLEncoder.encode(TimeZone.getDefault().id, "UTF-8")
        return json.decodeFromString(
            UsageRequestsResponse.serializer(),
            getText("/api/usage/requests?period=$period&tz=$tz&offset=$offset&limit=$limit")
        )
    }

    suspend fun getQuotas(asked: Boolean = false): List<SubscriptionQuotaItem> {
        val qs = if (asked) "?asked=1" else "?open=1"
        return json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(SubscriptionQuotaItem.serializer()),
            getText("/api/usage/quotas$qs")
        )
    }

    suspend fun refreshQuota(provider: String, user: String? = null): List<SubscriptionQuotaItem> {
        val sb = StringBuilder("/api/usage/quotas/refresh?provider=")
            .append(URLEncoder.encode(provider, "UTF-8"))
        if (!user.isNullOrBlank()) {
            sb.append("&user=").append(URLEncoder.encode(user, "UTF-8"))
        }
        return json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(SubscriptionQuotaItem.serializer()),
            postText(sb.toString(), "{}")
        )
    }

    // ---- /api/sessions ----

    suspend fun getSessions(limit: Int = 100): SessionsResponse =
        json.decodeFromString(SessionsResponse.serializer(), getText("/api/sessions?limit=$limit"))

    // ---- /api/masking/summary ----

    /** Always sends ?days= because omitting defaults to 1 day. */
    suspend fun getMaskingSummary(days: Int = 7): MaskingSummaryResponse =
        json.decodeFromString(MaskingSummaryResponse.serializer(), getText("/api/masking/summary?days=${days.coerceIn(1, 30)}"))

    suspend fun previewMasking(text: String): MaskingPreviewResponse =
        json.decodeFromString(
            MaskingPreviewResponse.serializer(),
            postText("/api/masking/preview", buildJsonObject { put("text", text) }.toString()),
        )

    // ---- /api/plugins ----

    suspend fun getPlugins(): PluginsResponse =
        json.decodeFromString(PluginsResponse.serializer(), getText("/api/plugins"))

    suspend fun getPluginListings(wait: Boolean = false): PluginListingsResponse {
        val qs = if (wait) "?wait=1" else ""
        return json.decodeFromString(PluginListingsResponse.serializer(), getText("/api/plugins/listings$qs"))
    }

    suspend fun setPluginMirror(on: Boolean): Boolean {
        val obj = json.parseToJsonElement(
            postText("/api/plugins/mirror", buildJsonObject { put("on", on) }.toString())
        ).jsonObject
        return obj["mirror"]?.jsonPrimitive?.booleanOrNull ?: on
    }

    /**
     * What npm says of the named packages (version, publisher, weekly downloads, icon), as
     * desktop plugins.js's askNPM reads it. Go takes at most 100 names per call.
     */
    suspend fun getPluginNpm(names: Collection<String>, wait: Boolean = false): PluginNpmResponse {
        val list = names.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(100)
        if (list.isEmpty()) return PluginNpmResponse()
        val qs = StringBuilder("/api/plugins/npm?")
        if (wait) qs.append("wait=1&")
        qs.append("names=").append(URLEncoder.encode(list.joinToString(","), "UTF-8"))
        return json.decodeFromString(PluginNpmResponse.serializer(), getText(qs.toString()))
    }

    suspend fun pluginOp(
        op: String,
        spec: String = "",
        off: Boolean? = null,
        seen: Int? = null,
        value: String? = null,
        options: JsonObject? = null,
        clearOptions: Boolean = false,
    ): PluginsResponse {
        val body = buildJsonObject {
            if (spec.isNotBlank()) put("spec", spec)
            if (off != null) put("off", off)
            if (seen != null) put("seen", seen)
            if (value != null) put("value", value)
            if (clearOptions) put("options", JsonNull)
            else if (options != null) put("options", options)
        }
        return json.decodeFromString(PluginsResponse.serializer(), postText("/api/plugins/$op", body.toString()))
    }

    /** GET /api/plugins/updates — cached waiting updates & recent automatic plugin updates. */
    suspend fun getPluginUpdates(): PluginUpdatesResponse =
        json.decodeFromString(PluginUpdatesResponse.serializer(), getText("/api/plugins/updates"))

    /** POST /api/plugins/check — actively checks npm & GitHub for installed plugin updates. */
    suspend fun checkPluginUpdates(spec: String = ""): PluginCheckResponse {
        val body = buildJsonObject {
            if (spec.isNotBlank()) put("spec", spec)
        }
        return json.decodeFromString(PluginCheckResponse.serializer(), postText("/api/plugins/check", body.toString()))
    }

    /** POST /api/plugins/update — upgrades all installed plugins that have updates available. */
    suspend fun updateAllPlugins(): PluginsResponse =
        pluginOp("update")

    /** GET /api/plugins/progress — done/total progress while updating plugins. */
    suspend fun getPluginProgress(): PluginProgressResponse =
        json.decodeFromString(PluginProgressResponse.serializer(), getText("/api/plugins/progress"))

    /** POST /api/plugins/autoupdate — sets per-plugin auto-update mode ("on", "off", or ""). */
    suspend fun setPluginAutoUpdate(spec: String, value: String): PluginsResponse =
        pluginOp("autoupdate", spec = spec, value = value)

    /** POST /api/appearance/wallpaper — syncs custom background image / visibility / opacity with Go core. */
    suspend fun uploadWallpaper(base64Bytes: String) {
        val body = buildJsonObject { put("data", base64Bytes) }
        postText("/api/appearance/wallpaper", body.toString())
    }

    suspend fun setWallpaperShow(show: Int) {
        val body = buildJsonObject { put("show", show) }
        postText("/api/appearance/wallpaper", body.toString())
    }

    suspend fun setWallpaperOff(off: Boolean) {
        val body = buildJsonObject { put("off", off) }
        postText("/api/appearance/wallpaper", body.toString())
    }

    suspend fun removeWallpaper() {
        val body = buildJsonObject { put("remove", true) }
        postText("/api/appearance/wallpaper", body.toString())
    }

    /** GET /api/plugins/github — community repositories tagged `magpie-plugin` on GitHub. */
    suspend fun getPluginGithub(wait: Boolean = false, again: Boolean = false): PluginGithubResponse {
        val qs = when {
            again -> "?again=1"
            wait -> "?wait=1"
            else -> ""
        }
        return json.decodeFromString(PluginGithubResponse.serializer(), getText("/api/plugins/github$qs"))
    }

    /** GET /api/plugins/search?q=… — live npm search across magpie, opencode and pi-package plugins. */
    suspend fun searchPluginsNpm(query: String): PluginSearchResponse {
        val q = query.trim()
        if (q.isEmpty()) return PluginSearchResponse()
        return json.decodeFromString(
            PluginSearchResponse.serializer(),
            getText("/api/plugins/search?q=${URLEncoder.encode(q, "UTF-8")}"),
        )
    }

    /** GET /api/plugins/page?name=…&lang=… — README markdown and last-updated timestamp. */
    suspend fun getPluginPage(name: String, lang: String = "zh-CN"): PluginPageResponse =
        json.decodeFromString(
            PluginPageResponse.serializer(),
            getText("/api/plugins/page?name=${URLEncoder.encode(name, "UTF-8")}&lang=${URLEncoder.encode(lang, "UTF-8")}"),
        )

    /** GET /api/plugins/builtin — Magpie's 15 built-in core plugins. */
    suspend fun getBuiltinPlugins(): List<BuiltinPluginItem> =
        json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(BuiltinPluginItem.serializer()),
            getText("/api/plugins/builtin"),
        )

    /** POST /api/plugins/builtin — toggle a built-in core plugin on or off. */
    suspend fun setBuiltinPlugin(id: String, on: Boolean): List<BuiltinPluginItem> =
        json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(BuiltinPluginItem.serializer()),
            postText("/api/plugins/builtin", buildJsonObject { put("id", id); put("on", on) }.toString()),
        )

    /** POST /api/settings/plugin-option — toggle a boolean option declared by a subscription plugin. */
    suspend fun setPluginProviderOption(providerPid: String, key: String, on: Boolean) {
        postText(
            "/api/settings/plugin-option",
            buildJsonObject {
                put("provider", providerPid)
                put("key", key)
                put("on", on)
            }.toString(),
        )
    }

    /** POST /api/library/servers/plugin-on — expose or hide an MCP tool plugin's tools for all agents. */
    suspend fun setPluginToolsOn(pluginName: String, on: Boolean) {
        postText(
            "/api/library/servers/plugin-on",
            buildJsonObject {
                put("name", pluginName)
                put("on", on)
            }.toString(),
        )
    }

    suspend fun promptPluginSignIn(
        providerPid: String,
        method: Int = 0,
        inputs: Map<String, String> = emptyMap(),
        key: String = "",
        value: String = "",
    ): PluginPromptResponse {
        val body = buildJsonObject {
            put("provider", providerPid)
            put("method", method)
            put("inputs", buildJsonObject {
                inputs.forEach { (k, v) -> put(k, v) }
            })
            if (key.isNotBlank()) {
                put("key", key)
                put("value", value)
            }
        }
        return json.decodeFromString(PluginPromptResponse.serializer(), postText("/api/plugin-signin/prompt", body.toString()))
    }

    suspend fun startPluginSignIn(
        providerPid: String,
        method: Int = 0,
        inputs: Map<String, String> = emptyMap(),
        key: String? = null,
    ): SignInState {
        val body = buildJsonObject {
            put("provider", providerPid)
            put("method", method)
            if (inputs.isNotEmpty()) {
                put("inputs", buildJsonObject {
                    inputs.forEach { (k, v) -> put(k, v) }
                })
            }
            if (!key.isNullOrBlank()) put("key", key)
        }
        return json.decodeFromString(SignInState.serializer(), postText("/api/plugin-signin", body.toString()))
    }

    // ---- /api/settings (ALWAYS full read-modify-write!) ----

    suspend fun getSettings(): SettingsSummary {
        val obj = json.parseToJsonElement(getText("/api/settings")).jsonObject
        return parseSettingsSummary(obj)
    }

    /**
     * Fetches the full /api/settings JSON object, merges [changes], and POSTs the full object
     * back so Go never resets omitted fields to zero values.
     */
    suspend fun updateSettings(changes: Map<String, JsonElement>): SettingsSummary {
        val current = json.parseToJsonElement(getText("/api/settings")).jsonObject
        val merged = JsonObject(current.toMutableMap().apply {
            for ((k, v) in changes) put(k, v)
        })
        val updated = json.parseToJsonElement(postText("/api/settings", merged.toString())).jsonObject
        return parseSettingsSummary(updated)
    }

    suspend fun setLanSharing(on: Boolean): SettingsSummary {
        val updated = json.parseToJsonElement(
            postText("/api/settings/lan", buildJsonObject { put("on", on) }.toString())
        ).jsonObject
        return parseSettingsSummary(updated)
    }

    suspend fun setGatewayPort(port: Int): Int {
        val resp = json.parseToJsonElement(
            postText("/api/settings/port", buildJsonObject { put("port", port) }.toString())
        ).jsonObject
        return resp["port"]?.jsonObject?.get("port")?.jsonPrimitive?.intOrNull ?: port
    }

    suspend fun setGatewayMode(mode: String): SettingsSummary {
        val updated = json.parseToJsonElement(
            postText("/api/settings/gateway-mode", buildJsonObject { put("mode", mode) }.toString())
        ).jsonObject
        return parseSettingsSummary(updated)
    }

    private fun parseSettingsSummary(obj: JsonObject): SettingsSummary {
        val lanURLs = (obj["lanURLs"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
        return SettingsSummary(
            version = obj["version"]?.jsonPrimitive?.content.orEmpty(),
            gateway = obj["gateway"]?.jsonPrimitive?.content.orEmpty(),
            publicURL = obj["publicURL"]?.jsonPrimitive?.content.orEmpty(),
            lan = obj["lan"]?.jsonPrimitive?.booleanOrNull ?: false,
            lanURLs = lanURLs,
            port = obj["port"]?.jsonPrimitive?.intOrNull ?: 0,
            theme = obj["theme"]?.jsonPrimitive?.content.orEmpty(),
            lang = obj["lang"]?.jsonPrimitive?.content.orEmpty(),
            redact = obj["redact"]?.jsonPrimitive?.booleanOrNull ?: false,
            maskingOff = obj["maskingOff"]?.jsonPrimitive?.booleanOrNull ?: false,
            gatewayMode = obj["gatewayMode"]?.jsonPrimitive?.content.orEmpty(),
            gatewayOn = obj["gatewayOn"]?.jsonPrimitive?.booleanOrNull ?: false,
            currency = obj["currency"]?.jsonPrimitive?.content ?: "usd",
            raw = obj,
        )
    }

    // ---- /api/davsync, /api/backup/export, /api/library ----

    suspend fun getDavSync(): DavSyncView =
        json.decodeFromString(DavSyncView.serializer(), getText("/api/davsync"))

    suspend fun saveDavSync(
        url: String,
        user: String,
        password: String,
        passphrase: String,
        endpoint: String = "",
        region: String = "",
    ): DavSyncView {
        val body = buildJsonObject {
            put("url", url.trim())
            if (user.isNotBlank()) put("user", user.trim())
            if (password.isNotBlank()) put("password", password)
            put("passphrase", passphrase)
            if (endpoint.isNotBlank()) put("endpoint", endpoint.trim())
            if (region.isNotBlank()) put("region", region.trim())
            put("keys", true)
            put("agents", false)
        }
        return json.decodeFromString(DavSyncView.serializer(), postText("/api/davsync/save", body.toString()))
    }

    suspend fun disableDavSync(): DavSyncView =
        json.decodeFromString(DavSyncView.serializer(), postText("/api/davsync/off", "{}"))

    suspend fun triggerDavSyncNow(): DavSyncView =
        json.decodeFromString(DavSyncView.serializer(), postText("/api/davsync/now", "{}"))

    suspend fun exportBackup(passphrase: String): BackupExportResponse {
        val body = buildJsonObject {
            put("pass", passphrase)
            put("keys", true)
            put("library", true)
            put("skills", true)
            put("mcp", true)
            put("memory", true)
            put("usage", true)
        }
        return json.decodeFromString(BackupExportResponse.serializer(), postText("/api/backup/export", body.toString()))
    }

    suspend fun getLibrarySummary(): LibrarySummary {
        val obj = json.parseToJsonElement(getText("/api/library")).jsonObject
        val instr = (obj["instructions"] as? JsonArray)?.size ?: (obj["instruction"]?.takeIf { it !is JsonNull }?.let { 1 } ?: 0)
        val mcp = (obj["servers"] as? JsonArray)?.size ?: (obj["mcp"] as? JsonArray)?.size ?: 0
        val skills = (obj["skills"] as? JsonArray)?.size ?: 0
        val routerOn = obj["router"]?.jsonPrimitive?.booleanOrNull ?: obj["mcpRouter"]?.jsonPrimitive?.booleanOrNull ?: false
        val skillRouterOn = obj["skillRouter"]?.jsonPrimitive?.booleanOrNull ?: false
        val memoryCount = runCatching {
            val mem = json.parseToJsonElement(getText("/api/memory")).jsonObject
            (mem["items"] as? JsonArray)?.size ?: (mem["entries"] as? JsonArray)?.size ?: 0
        }.getOrDefault(0)
        val artifactsCount = runCatching {
            val art = json.parseToJsonElement(getText("/api/artifacts")).jsonObject
            (art["artifacts"] as? JsonArray)?.size ?: (art["items"] as? JsonArray)?.size ?: 0
        }.getOrDefault(0)
        return LibrarySummary(
            instructionsCount = instr,
            mcpCount = mcp,
            skillsCount = skills,
            memoryCount = memoryCount,
            artifactsCount = artifactsCount,
            routerOn = routerOn,
            skillRouterOn = skillRouterOn,
        )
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
                        return@withContext GatewayProbeResult(
                            ok = false,
                            latencyMs = elapsedMs,
                            models = emptyList(),
                            error = "HTTP ${resp.code}: ${text.take(140)}",
                        )
                    }
                    val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                    val ids = root?.get("data")?.jsonArray?.mapNotNull { el ->
                        (el as? JsonObject)?.get("id")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                    } ?: emptyList()
                    GatewayProbeResult(ok = true, latencyMs = elapsedMs, models = ids)
                }
            }.getOrElse { err ->
                val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                GatewayProbeResult(
                    ok = false,
                    latencyMs = elapsedMs,
                    models = emptyList(),
                    error = err.message ?: "无法连接本机网关",
                )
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
                val files = (parsed as? JsonObject)?.get("files")?.jsonArray?.mapNotNull { el ->
                    val fo = el as? JsonObject ?: return@mapNotNull null
                    val path = fo["path"]?.jsonPrimitive?.content.orEmpty()
                    val content = fo["content"]?.jsonPrimitive?.content.orEmpty()
                    if (path.isBlank()) null else AgentConfigFile(path, content)
                } ?: emptyList()
                val notes = (parsed as? JsonObject)?.get("notes")?.jsonArray?.mapNotNull {
                    (it as? JsonPrimitive)?.content
                } ?: emptyList()
                AgentConfigResponse(files = files, notes = notes, raw = parsed)
            }
        }
}
