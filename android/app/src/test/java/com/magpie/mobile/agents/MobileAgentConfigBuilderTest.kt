package com.magpie.mobile.agents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

class MobileAgentConfigBuilderTest {

    @Test
    fun dshGoSnippetsIncludeNativeChannelCordisPatchAndDeepLinks() {
        val snippets = MobileAgentConfigBuilder.buildSnippets(
            agentId = "dsh-go",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_test_123",
            model = "deepseek/deepseek-chat",
        )
        assertEquals(2, snippets.size)
        assertTrue(snippets[0].content.contains("Base URL: http://127.0.0.1:3425/v1"))
        assertTrue(snippets[0].content.contains("API Key: mgp_test_123"))

        val yaml = snippets[1].content
        assertTrue(yaml.contains("dsh-magpie-connect"))
        assertTrue(yaml.contains("baseUrl: http://127.0.0.1:3425/v1"))
        assertTrue(yaml.contains("apiKey: mgp_test_123"))
        assertTrue(yaml.contains("searchMode: 'mcp'"))

        val links = MobileAgentConfigBuilder.deepLinksFor("dsh-go", "http://127.0.0.1:3425", "mgp_test_123")
        assertTrue(links.any { it.uri == "dshgo://open/models" })
        assertTrue(links.any { it.uri == "dshgo://open/agent-channels" })

        val anthropicFields = MobileAgentConfigBuilder.buildQuickFields(
            agentId = "dsh-go",
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_test_123",
            model = "claude/claude-sonnet-4",
            protocol = AgentProtocol.ANTHROPIC,
        )
        assertEquals("http://127.0.0.1:3425", anthropicFields.first { it.label == "Base URL" }.value)
    }

    @Test
    fun botDropSnippetUsesOpenClawJsonWithMergeMode() {
        val snippets = MobileAgentConfigBuilder.buildSnippets(
            agentId = "botdrop",
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_oc_key",
            model = "openai/gpt-4o",
        )
        assertEquals(2, snippets.size)
        assertTrue(snippets[0].content.contains("openclaw onboard --non-interactive"))
        assertTrue(snippets[0].content.contains("http://127.0.0.1:3425/v1"))
        assertTrue(snippets[1].title.contains("~/.openclaw/openclaw.json"))
        assertTrue(snippets[1].content.contains("\"mode\": \"merge\""))
        assertTrue(snippets[1].content.contains("\"primary\": \"magpie/openai/gpt-4o\""))
        assertTrue(snippets[1].content.contains("\"api\": \"openai-completions\""))
    }

    @Test
    fun termuxSnippetsCoverClaudeAndSkillsSync() {
        val snippets = MobileAgentConfigBuilder.buildSnippets(
            agentId = "termux",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_tx",
            model = "claude/claude-sonnet-4",
            termuxSub = TermuxSubAgent.CLAUDE,
        )
        assertEquals(2, snippets.size)
        assertTrue(snippets[0].content.contains("ANTHROPIC_BASE_URL=\"http://127.0.0.1:3425\""))
        assertTrue(snippets[0].content.contains("ANTHROPIC_API_KEY=\"mgp_tx\""))
        assertTrue(snippets[1].content.contains("/v1/magpie/skills/pull.sh"))
    }

    @Test
    fun rikkaHubQrPayloadMatchesAuthenticShareSheetV1Format() {
        val snippets = MobileAgentConfigBuilder.buildSnippets(
            agentId = "rikkahub",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_rk",
            model = "gemini/gemini-2.5-pro",
            protocol = AgentProtocol.OPENAI_RESPONSES,
        )
        assertTrue(snippets.any { it.content.contains("/mcp/magpie/hub/rikkahub") })

        val qr = MobileAgentConfigBuilder.buildQrPayload(
            agentId = "rikkahub",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_rk",
            model = "gemini/gemini-2.5-pro",
            protocol = AgentProtocol.OPENAI_RESPONSES,
        )
        assertTrue("Expected ai-provider:v1: prefix", qr.startsWith("ai-provider:v1:"))
        val decoded = String(
            Base64.getDecoder().decode(qr.removePrefix("ai-provider:v1:")),
            StandardCharsets.UTF_8,
        )
        assertTrue(decoded.contains("\"type\":\"openai\""))
        assertTrue(decoded.contains("\"baseUrl\":\"http://127.0.0.1:3425/v1\""))
        assertTrue(decoded.contains("\"apiKey\":\"mgp_rk\""))
        assertTrue(decoded.contains("\"useResponseApi\":true"))
    }

    @Test
    fun chatboxDeepLinkEncodesCustomProviderConfigSchema() {
        val uri = MobileAgentConfigBuilder.buildChatboxDeepLink(
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_cb",
            model = "deepseek/deepseek-chat",
            protocol = AgentProtocol.ANTHROPIC,
        )
        assertTrue(uri.startsWith("chatbox://provider/import?config="))
        val encoded = uri.substringAfter("config=")
        val b64 = URLDecoder.decode(encoded, "UTF-8")
        val decoded = String(Base64.getDecoder().decode(b64), StandardCharsets.UTF_8)
        assertTrue(decoded.contains("\"isCustom\":true"))
        assertTrue(decoded.contains("\"type\":\"anthropic\""))
        assertTrue(decoded.contains("\"apiHost\":\"http://127.0.0.1:3425\""))
        assertTrue(decoded.contains("\"apiPath\":\"/v1/messages\""))
        assertTrue(decoded.contains("\"apiKey\":\"mgp_cb\""))
        assertTrue(decoded.contains("\"modelId\":\"deepseek/deepseek-chat\""))
    }

    @Test
    fun kelivoQuickFieldsSupportAllFiveProtocols() {
        val protocols = MobileAgentConfigBuilder.supportedProtocols("kelivo")
        assertEquals(5, protocols.size)
        val ollama = MobileAgentConfigBuilder.buildQuickFields(
            agentId = "kelivo",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_kl",
            protocol = AgentProtocol.OLLAMA,
        )
        assertEquals("http://127.0.0.1:3425", ollama.first { it.label == "Base URL" }.value)
        val gemini = MobileAgentConfigBuilder.buildQuickFields(
            agentId = "kelivo",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_kl",
            protocol = AgentProtocol.GEMINI,
        )
        assertEquals("http://127.0.0.1:3425/v1beta", gemini.first { it.label == "Base URL" }.value)
    }
}
