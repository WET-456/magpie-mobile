package com.magpie.mobile.data

import com.magpie.mobile.core.DaemonStatus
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
