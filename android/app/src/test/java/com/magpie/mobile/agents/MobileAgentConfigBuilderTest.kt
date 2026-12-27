package com.magpie.mobile.agents

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileAgentConfigBuilderTest {

    @Test
    fun dshGoSnippetContainsCordisPatchAndGatewayUrl() {
        val snippets = MobileAgentConfigBuilder.buildSnippets(
            agentId = "dsh-go",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_test_123",
            model = "deepseek/deepseek-chat",
        )
        assertTrue(snippets.isNotEmpty())
        val yaml = snippets.first().content
        assertTrue(yaml.contains("dsh-magpie-connect"))
        assertTrue(yaml.contains("baseUrl: http://127.0.0.1:3425/v1"))
        assertTrue(yaml.contains("apiKey: mgp_test_123"))
        assertTrue(yaml.contains("searchMode: 'mcp'"))
    }

    @Test
    fun botDropSnippetContainsOpenClawOnboardAndJson5() {
        val snippets = MobileAgentConfigBuilder.buildSnippets(
            agentId = "botdrop",
            gatewayUrl = "http://127.0.0.1:3425/",
            apiKey = "mgp_oc_key",
            model = "openai/gpt-4o",
        )
        assertEquals(2, snippets.size)
        assertTrue(snippets[0].content.contains("openclaw onboard --non-interactive"))
        assertTrue(snippets[0].content.contains("http://127.0.0.1:3425/v1"))
        assertTrue(snippets[1].content.contains("\"magpie/openai/gpt-4o\""))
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
    fun rikhaHubAndCustomIncludeMcpRouterAndQrPayload() {
        val snippets = MobileAgentConfigBuilder.buildSnippets(
            agentId = "rikkahub",
            gatewayUrl = "http://127.0.0.1:3425",
            apiKey = "mgp_rk",
            model = "gemini/gemini-2.5-pro",
        )
        assertTrue(snippets.any { it.content.contains("/mcp/magpie/hub/rikkahub") })
        val qr = MobileAgentConfigBuilder.buildQrPayload("rikkahub", "http://127.0.0.1:3425", "mgp_rk", "gemini/gemini-2.5-pro")
        assertTrue(qr.contains("\"baseUrl\":\"http://127.0.0.1:3425/v1\""))
        assertTrue(qr.contains("\"apiKey\":\"mgp_rk\""))
    }
}
