package com.magpie.mobile.data

import com.magpie.mobile.core.MagpieDaemonManager
import com.magpie.mobile.core.MagpiePreferences
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.lang.reflect.Proxy
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo

class MagpieApiClientTest {
    private lateinit var server: MockWebServer
    private lateinit var api: MagpieApiClient
    private val map = mutableMapOf<String, Any?>()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        val sp = fakeSharedPrefs(map)
        val ctx: Context = object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = sp
            override fun getApplicationInfo(): ApplicationInfo = ApplicationInfo().apply { nativeLibraryDir = "" }
        }
        val prefs = MagpiePreferences(ctx).apply {
            webPort = server.port
            webKey = "0123456789abcdef0123456789abcdef"
        }
        val daemon = MagpieDaemonManager(ctx, prefs)
        api = MagpieApiClient(prefs, daemon)
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun sendsCookieAndOmitsCsrfAndDeltaHeaders() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"requests":12,"n":34,"distinct":5,"kinds":[],"by":{},"values":[]}"""))
        val res = api.getMaskingSummary(7)
        assertEquals(34, res.n)
        val req = server.takeRequest()
        assertEquals("/api/masking/summary?days=7", req.path)
        assertEquals("magpie_web_${server.port}=0123456789abcdef0123456789abcdef", req.getHeader("Cookie"))
        assertNull(req.getHeader("Origin"))
        assertNull(req.getHeader("Sec-Fetch-Site"))
        assertNull(req.getHeader("X-Magpie-Had"))
    }

    @Test
    fun updateSettingsDoesReadModifyWrite() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"theme":"dark","lang":"zh","redact":false,"port":3425,"lan":false,"currency":"cny"}"""))
        server.enqueue(MockResponse().setBody("""{"theme":"dark","lang":"zh","redact":true,"port":3425,"lan":false,"currency":"cny"}"""))
        val updated = api.updateSettings(mapOf("redact" to JsonPrimitive(true)))
        assertTrue(updated.redact)
        assertEquals("dark", updated.theme)
        assertEquals("cny", updated.currency)
        val getReq = server.takeRequest()
        assertEquals("GET", getReq.method)
        assertEquals("/api/settings", getReq.path)
        val postReq = server.takeRequest()
        assertEquals("POST", postReq.method)
        assertEquals("/api/settings", postReq.path)
        val body = postReq.body.readUtf8()
        assertTrue(body.contains("\"theme\":\"dark\""))
        assertTrue(body.contains("\"currency\":\"cny\""))
        assertTrue(body.contains("\"redact\":true"))
    }

    @Test
    fun callerKeyAndGroupRoutesUseExactGoPaths() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"keys":[{"id":"k1","name":"mobile-dsh-go","off":false,"masked":"mgp_***"}],"secret":"mgp_secret_1"}"""))
        val added = api.addCallerKey("mobile-dsh-go")
        assertEquals("mgp_secret_1", added.secret)
        assertEquals("/api/caller-keys/add-key", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""{"groups":[],"models":[],"found":false,"ofOne":false}"""))
        api.switchGroup("g1", false)
        val gr = server.takeRequest()
        assertEquals("/api/groups/switch", gr.path)
        assertTrue(gr.body.readUtf8().contains("\"on\":false"))
    }

    @Test
    fun signInPostsAwayTrueToRootSignInPath() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"id":"s1","agent":"copilot","url":"https://github.com/login/device","code":"ABCD-1234","state":"waiting"}"""))
        val st = api.startSignIn("copilot")
        assertEquals("ABCD-1234", st.code)
        val req = server.takeRequest()
        assertEquals("/api/signin", req.path)
        val body = req.body.readUtf8()
        assertTrue(body.contains("\"agent\":\"copilot\""))
        assertTrue(body.contains("\"away\":true"))
    }

    @Test
    fun maskingPreviewAndPluginPromptHitExactRoutes() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"text":"Contact {{EMAIL_1}}","hits":[{"kind":"EMAIL","by":"builtin","placeholder":"{{EMAIL_1}}","len":17}],"off":false}"""))
        val prev = api.previewMasking("Contact alice@example.com")
        assertEquals("Contact {{EMAIL_1}}", prev.text)
        assertEquals(1, prev.hits.size)
        assertEquals("/api/masking/preview", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""{"prompt":{"type":"text","key":"cookie","message":"Paste Cookie"},"inputs":{}}"""))
        val pr = api.promptPluginSignIn("kiro", method = 0)
        assertEquals("cookie", pr.prompt?.key)
        assertEquals("/api/plugin-signin/prompt", server.takeRequest().path)
    }

    @Test
    fun pluginNpmAsksNamesAndParsesIconPublisherWeekly() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """{"npm":{"@magpie-community/opencode-kiro-auth":{"version":"0.4.2","description":"Kiro","publisher":"magpie-community","license":"MIT","weekly":1234,"icon":"file:3f9a.png","needs":"1.2.0","banRisk":"low"}},"stale":true}"""
            )
        )
        val res = api.getPluginNpm(listOf("@magpie-community/opencode-kiro-auth", "opencode-foo", "opencode-foo", " "))
        val meta = res.npm.getValue("@magpie-community/opencode-kiro-auth")
        assertEquals("0.4.2", meta.version)
        assertEquals("magpie-community", meta.publisher)
        assertEquals(1234L, meta.weekly)
        assertEquals("file:3f9a.png", meta.icon)
        assertEquals("1.2.0", meta.needs)
        assertTrue(res.stale)
        val req = server.takeRequest()
        assertEquals("GET", req.method)
        assertEquals("/api/plugins/npm", req.requestUrl?.encodedPath)
        assertEquals("@magpie-community/opencode-kiro-auth,opencode-foo", req.requestUrl?.queryParameter("names"))

        server.enqueue(MockResponse().setBody("""{"npm":{}}"""))
        api.getPluginNpm(listOf("a"), wait = true)
        assertEquals("1", server.takeRequest().requestUrl?.queryParameter("wait"))
        // nothing to ask: no request at all
        assertTrue(api.getPluginNpm(emptyList()).npm.isEmpty())

        server.enqueue(MockResponse().setBody("""{"listings":[],"stale":false}"""))
        api.getPluginListings(wait = true)
        assertEquals("/api/plugins/listings?wait=1", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""{"mirror":true}"""))
        assertTrue(api.setPluginMirror(true))
        val mirrorReq = server.takeRequest()
        assertEquals("/api/plugins/mirror", mirrorReq.path)
        assertTrue(mirrorReq.body.readUtf8().contains("\"on\":true"))

        // GitHub magpie-plugin repos, npm search, built-in plugins, options & held scan report
        server.enqueue(MockResponse().setBody("""{"repos":[{"spec":"github:alice/p1","repo":"alice/p1","owner":"alice","stars":18,"kind":"tools"}],"topic":"magpie-plugin"}"""))
        val gh = api.getPluginGithub()
        assertEquals(1, gh.repos.size)
        assertEquals(18, gh.repos[0].stars)
        assertEquals("/api/plugins/github", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""{"hits":[{"package":"opencode-custom-auth","version":"1.0.0","weekly":88}]}"""))
        val hits = api.searchPluginsNpm("custom")
        assertEquals("opencode-custom-auth", hits.hits.single().`package`)
        assertEquals("/api/plugins/search?q=custom", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""[{"id":"warmups","name":"Warm-up and check-in","on":true,"inUse":0}]"""))
        val builtins = api.getBuiltinPlugins()
        assertEquals("warmups", builtins.single().id)
        assertEquals("/api/plugins/builtin", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""{"held":{"spec":"github:bob/risky","report":{"findings":[{"kind":"exec","level":"warn","file":"index.js","line":3,"text":"child_process"}]}}}"""))
        val heldResp = api.pluginOp("add", spec = "github:bob/risky")
        assertEquals("github:bob/risky", heldResp.held?.spec)
        assertEquals(1, heldResp.held?.report?.findings?.size)
        assertEquals("/api/plugins/add", server.takeRequest().path)

        server.enqueue(MockResponse().setBody("""{"plugins":[]}"""))
        api.pluginOp("options", spec = "@magpie-community/middleware-word-guard", clearOptions = true)
        val clearReq = server.takeRequest()
        assertEquals("/api/plugins/options", clearReq.path)
        assertTrue(clearReq.body.readUtf8().contains("\"options\":null"))
    }

    @Test
    fun pluginEntryAndQuotaCarryIcons() {
        val plugins = api.json.decodeFromString(
            PluginsResponse.serializer(),
            """{"plugins":[{"spec":"@x/y@1.0.0","icon":"file:abc.svg","providers":["y"],"isPrivacy":true}],"bun":true}""",
        )
        assertEquals("file:abc.svg", plugins.plugins[0].icon)
        assertTrue(plugins.plugins[0].isPrivacy)
        val quotas = api.json.decodeFromString(
            kotlinx.serialization.builtins.ListSerializer(SubscriptionQuotaItem.serializer()),
            """[{"provider":"codex","name":"ChatGPT","icon":"codex-color","windows":[]}]""",
        )
        assertEquals("codex-color", quotas[0].icon)
    }

    @Test
    fun getProvidersParsesSignedInPluginAccountAndModelDisabledPattern() = runBlocking {
        server.enqueue(
            MockResponse().setBody(
                """
                {
                  "providers": [
                    {
                      "id": "opencode-zen-free",
                      "name": "OpenCode Zen Free",
                      "icon": "file:808e1ca7659cb52e.ico",
                      "ready": true,
                      "exposed": 9,
                      "account": {
                        "user": "Signed in",
                        "agent": "opencode-zen-free",
                        "agentName": "OpenCode Zen Free",
                        "agentIcon": "file:808e1ca7659cb52e.ico",
                        "builtin": "opencode-zen-free"
                      },
                      "move": {
                        "package": "@magpie-community/opencode-zen-free-auth",
                        "state": "failed",
                        "error": "network offline",
                        "why": {"code": "offline", "args": {"pkg": "zen"}}
                      },
                      "models": [
                        {"id": "big-pickle", "name": "Big Pickle", "on": true, "free": true, "context": 160000},
                        {"id": "preview-x", "name": "Preview X", "on": true, "disabled": "*preview*"}
                      ]
                    }
                  ],
                  "presets": [],
                  "plugins": [
                    {
                      "id": "opencode-zen-free",
                      "pid": "opencode-zen-free",
                      "name": "OpenCode Zen Free",
                      "spec": "@magpie-community/opencode-zen-free-auth@latest",
                      "signedIn": true,
                      "single": true,
                      "models": 9,
                      "methods": [{"type": "api", "label": "Zen Free", "keyless": true}]
                    }
                  ]
                }
                """.trimIndent()
            )
        )
        val resp = api.getProviders()
        val p = resp.providers.single()
        assertEquals("opencode-zen-free", p.account?.builtin)
        assertEquals("offline", p.move?.why?.code)
        assertEquals(false, p.models[0].disabled)
        assertEquals(true, p.models[1].disabled)
        assertTrue(resp.plugins.single().signedIn)
    }

    @Test
    fun imageClientSignsOnlyMagpieOrigin() {
        server.enqueue(MockResponse().setBody("<svg/>"))
        val url = "${api.webBaseUrl()}/icons/openai.svg"
        api.imageHttpClient.newCall(okhttp3.Request.Builder().url(url).build()).execute().close()
        val req = server.takeRequest()
        assertEquals("/icons/openai.svg", req.path)
        assertEquals("magpie_web_${server.port}=0123456789abcdef0123456789abcdef", req.getHeader("Cookie"))

        // the same server reached by another host name is another origin: no cookie
        server.enqueue(MockResponse().setBody("<svg/>"))
        api.imageHttpClient.newCall(
            okhttp3.Request.Builder().url("http://localhost:${server.port}/icons/openai.svg").build()
        ).execute().close()
        assertNull(server.takeRequest().getHeader("Cookie"))
    }

    @Test
    fun probeGatewayModelsParsesExposedModelsAndHandlesAuthError() = runBlocking {
        val base = "http://127.0.0.1:${server.port}"
        server.enqueue(
            MockResponse().setBody(
                """{"object":"list","data":[{"id":"deepseek/deepseek-chat"},{"id":"openai/gpt-4o"}]}""",
            ),
        )
        val ok = api.probeGatewayModels(base, "mgp_probe_key")
        assertTrue(ok.ok)
        assertEquals(listOf("deepseek/deepseek-chat", "openai/gpt-4o"), ok.models)
        assertTrue(ok.latencyMs >= 1L)
        val req1 = server.takeRequest()
        assertEquals("/v1/models", req1.path)
        assertEquals("Bearer mgp_probe_key", req1.getHeader("Authorization"))

        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"invalid api key"}"""))
        val fail = api.probeGatewayModels(base, "bad_key")
        assertEquals(false, fail.ok)
        assertTrue(fail.models.isEmpty())
        assertTrue(fail.error.contains("HTTP 401"))
    }

    private fun fakeSharedPrefs(store: MutableMap<String, Any?>): SharedPreferences {
        val editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "putString", "putInt", "putBoolean" -> {
                    store[args[0] as String] = args[1]
                    proxy
                }
                "remove" -> {
                    store.remove(args[0] as String)
                    proxy
                }
                "apply", "commit" -> if (method.name == "commit") true else null
                else -> proxy
            }
        } as SharedPreferences.Editor

        return Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getString" -> store[args[0] as String] as? String ?: args[1]
                "getInt" -> store[args[0] as String] as? Int ?: args[1]
                "getBoolean" -> store[args[0] as String] as? Boolean ?: args[1]
                "edit" -> editor
                else -> null
            }
        } as SharedPreferences
    }
}
