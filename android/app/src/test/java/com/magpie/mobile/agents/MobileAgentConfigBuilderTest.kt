package com.magpie.mobile.agents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Base64

class MobileAgentConfigBuilderTest {

    @Test
    fun dshGoQuickFieldsAndDeepLinksMatchProtocols() {
        val openaiFields = MobileAgentConfigBuilder.buildQuickFields(
            agentId = "dsh-go",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_test_123",
            model = "deepseek/deepseek-chat",
        )
        assertEquals("http://127.0.0.1:3425/v1", openaiFields.first { it.label == "Base URL" }.value)
        assertEquals("mgp_test_123", openaiFields.first { it.label == "API Key" }.value)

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
    fun botDropAndCustomQuickFieldsAndEnvSnippetAreAccurate() {
        val botFields = MobileAgentConfigBuilder.buildQuickFields(
            agentId = "botdrop",
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_oc_key",
            model = "openai/gpt-4o",
        )
        assertEquals("http://127.0.0.1:3425/v1", botFields.first { it.label == "Base URL" }.value)
        assertEquals("magpie/openai/gpt-4o", botFields.first { it.label == "主模型 (primary)" }.value)
        assertEquals("openai-completions", botFields.first { it.label == "Provider API 类型" }.value)

        val env = MobileAgentConfigBuilder.buildCustomEnvSnippet("http://127.0.0.1:3425/", "mgp_custom", "claude/sonnet")
        assertTrue(env.contains("OPENAI_BASE_URL=http://127.0.0.1:3425/v1"))
        assertTrue(env.contains("ANTHROPIC_BASE_URL=http://127.0.0.1:3425"))
        assertTrue(env.contains("MODEL=claude/sonnet"))
    }

    @Test
    fun rikkaHubQrPayloadMatchesAuthenticShareSheetV1Format() {
        val fields = MobileAgentConfigBuilder.buildQuickFields(
            agentId = "rikkahub",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_rk",
            model = "gemini/gemini-2.5-pro",
            protocol = AgentProtocol.OPENAI_RESPONSES,
        )
        assertTrue(fields.any { it.value.contains("/mcp/magpie/hub/rikkahub") })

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
        assertTrue(decoded.contains("\"modelId\":\"gemini/gemini-2.5-pro\""))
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

    @Test
    fun kelivoAllProtocolsPayloadGeneratesThreeValidV1Lines() {
        val payload = MobileAgentConfigBuilder.buildKelivoAllProtocolsSharePayload(
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_kl_all",
        )
        val lines = payload.lines().filter { it.isNotBlank() }
        assertEquals(3, lines.size)
        val decoded = lines.map { line ->
            assertTrue(line.startsWith("ai-provider:v1:"))
            String(Base64.getDecoder().decode(line.removePrefix("ai-provider:v1:")), StandardCharsets.UTF_8)
        }
        assertTrue(decoded[0].contains("\"type\":\"openai\"") && decoded[0].contains("\"baseUrl\":\"http://127.0.0.1:3425/v1\""))
        assertTrue(decoded[1].contains("\"type\":\"claude\"") && decoded[1].contains("\"apiKey\":\"mgp_kl_all\""))
        assertTrue(decoded[2].contains("\"type\":\"google\"") && decoded[2].contains("\"baseUrl\":\"http://127.0.0.1:3425/v1beta\""))
    }

    @Test
    fun mergeOpenClawJsonPreservesExistingProvidersAndChannels() {
        val existing = """
            {
              "channels": { "telegram": { "enabled": true } },
              "models": {
                "providers": {
                  "local": { "baseUrl": "http://127.0.0.1:11434/v1" }
                }
              }
            }
        """.trimIndent()
        val merged = MobileAgentConfigBuilder.mergeOpenClawJson(
            existingJson = existing,
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_botdrop",
            model = "deepseek/deepseek-chat",
            protocol = AgentProtocol.ANTHROPIC,
            exposedModels = listOf("deepseek/deepseek-chat", "openai/gpt-4o"),
        )
        assertTrue(merged.contains("\"telegram\""))
        assertTrue(merged.contains("\"local\""))
        assertTrue(merged.contains("\"mode\": \"merge\""))
        assertTrue(merged.contains("\"primary\": \"magpie/deepseek/deepseek-chat\""))
        assertTrue(merged.contains("\"api\": \"anthropic-messages\""))
        assertTrue(merged.contains("\"baseUrl\": \"http://127.0.0.1:3425\""))
        assertTrue(merged.contains("\"apiKey\": \"mgp_botdrop\""))
        assertTrue(merged.contains("\"openai/gpt-4o\""))
    }

    @Test
    fun buildTermuxAutoFilesAndPosixWriteScriptNormalizeAndRejectTraversal() {
        val fromGateway = MobileAgentConfigBuilder.buildTermuxAutoFiles(
            sub = TermuxSubAgent.CLAUDE,
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_t",
            gatewayFiles = mapOf("~/.claude/settings.json" to """{"ok":true}"""),
        )
        assertEquals(mapOf(".claude/settings.json" to """{"ok":true}"""), fromGateway)

        val fallback = MobileAgentConfigBuilder.buildTermuxAutoFiles(
            sub = TermuxSubAgent.CLAUDE,
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_t",
            model = "claude/sonnet",
        )
        assertTrue(fallback.containsKey(".claude/settings.json"))
        assertTrue(fallback.getValue(".claude/settings.json").contains("ANTHROPIC_API_KEY"))

        val script = MobileAgentConfigBuilder.buildPosixFilesWriteScript(
            mapOf(
                ".claude/settings.json" to """{"ok":true}""",
                "../escape.txt" to "bad",
            ),
        )
        assertTrue(script.contains("mkdir -p \"\$HOME/.claude\""))
        assertTrue(script.contains("base64 -d > \"\$HOME/.claude/settings.json\""))
        assertTrue(!script.contains("escape.txt"))
    }

    @Test
    fun dshBridgePackagerBuildsValidNpmStyleTgzWithBakedGatewayAndKey() {
        val patch = MobileAgentConfigBuilder.dshBridgePatch(
            "http://127.0.0.1:3425/",
            "mgp_key's_123",
            "opencode-zen-free/deepseek-v4.1-flash-free",
        )
        assertTrue(patch.contains("- insert:"))
        assertTrue(patch.contains("name: 'dsh-magpie-bridge'"))
        assertTrue(patch.contains("baseUrl: 'http://127.0.0.1:3425/v1'"))
        assertTrue(patch.contains("apiKey: 'mgp_key''s_123'"))
        assertTrue(patch.contains("defaultModel: 'opencode-zen-free/deepseek-v4.1-flash-free'"))

        val tgz = DshBridgePackager.buildTarGz(
            linkedMapOf(
                "package/package.json" to """{"name":"dsh-magpie-bridge"}""".toByteArray(StandardCharsets.UTF_8),
                "package/cordis.patch.yml" to patch.toByteArray(StandardCharsets.UTF_8),
                "package/lib/index.js" to "export const name = 'dsh-magpie-bridge'\n".toByteArray(StandardCharsets.UTF_8),
            ),
        )
        // Round-trip via GZIPInputStream and verify ustar headers + entry contents
        val tar = java.util.zip.GZIPInputStream(tgz.inputStream()).use { it.readBytes() }
        val parsed = linkedMapOf<String, String>()
        var offset = 0
        while (offset + 512 <= tar.size) {
            val header = tar.copyOfRange(offset, offset + 512)
            if (header.all { it == 0.toByte() }) break
            val entryName = header.copyOfRange(0, 100).takeWhile { it != 0.toByte() }.toByteArray().toString(StandardCharsets.UTF_8)
            val sizeStr = header.copyOfRange(124, 136).takeWhile { it != 0.toByte() && it != ' '.code.toByte() }.toByteArray().toString(StandardCharsets.US_ASCII)
            val magic = header.copyOfRange(257, 262).toString(StandardCharsets.US_ASCII)
            assertEquals("ustar", magic)
            val size = sizeStr.toInt(8)
            offset += 512
            val body = tar.copyOfRange(offset, offset + size).toString(StandardCharsets.UTF_8)
            parsed[entryName] = body
            offset += ((size + 511) / 512) * 512
        }
        assertEquals(
            listOf("package/package.json", "package/cordis.patch.yml", "package/lib/index.js"),
            parsed.keys.toList(),
        )
        assertTrue(parsed.getValue("package/cordis.patch.yml").contains("http://127.0.0.1:3425/v1"))
        assertTrue(parsed.getValue("package/cordis.patch.yml").contains("mgp_key''s_123"))
    }
}
