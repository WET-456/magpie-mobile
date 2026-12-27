package com.magpie.mobile.agents

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

data class AgentConfigSnippet(
    val title: String,
    val content: String,
    val note: String = "",
    val isCommand: Boolean = false,
)

enum class TermuxSubAgent(val id: String, val label: String) {
    CLAUDE("claude", "Claude Code"),
    CODEX("codex", "Codex"),
    OPENCODE("opencode", "OpenCode"),
    DSH("dsh", "DSH CLI"),
    GEMINI("gemini", "Gemini CLI"),
    PI("pi", "Pi"),
    DROIDCLAW("droidclaw", "DroidClaw"),
}

object MobileAgentConfigBuilder {

    fun buildSnippets(
        agentId: String,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        termuxSub: TermuxSubAgent = TermuxSubAgent.CLAUDE,
    ): List<AgentConfigSnippet> {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val modelId = model.ifBlank { "default" }
        val mcpHub = "$base/mcp/magpie/hub/$agentId"

        return when (agentId) {
            "dsh-go" -> listOf(
                AgentConfigSnippet(
                    title = "cordis.patch.yml (dsh-magpie-connect)",
                    content = """
                        - id: dsh-magpie-connect
                          name: 'dsh-magpie-connect'
                          config:
                            providerId: dsh-magpie-connect
                            displayName: Magpie
                            baseUrl: $base/v1
                            apiKey: $key
                            refreshSeconds: 300
                            maxRetries: 2
                            timeoutMs: 300000
                            firstEventTimeoutMs: 90000
                            idleTimeoutMs: 60000
                            searchMode: 'mcp'
                    """.trimIndent(),
                    note = "粘贴到 dsh-go 的 cordis.patch.yml 中；模型列表将自动同步。",
                ),
                AgentConfigSnippet(
                    title = "OpenAI 兼容渠道快速填表",
                    content = "Base URL: $base/v1\nAPI Key: $key\nModel: $modelId",
                    note = "也可直接在 dsh-go 模型渠道里添加自定义 OpenAI 服务商。",
                ),
            )

            "rikkahub" -> listOf(
                AgentConfigSnippet(
                    title = "OpenAI / Anthropic / Gemini 端点",
                    content = "OpenAI Base URL: $base/v1\nAnthropic Base URL: $base\nGemini Base URL: $base\nAPI Key: $key\nModel: $modelId",
                    note = "在 RikkaHub 设置 → 服务商中添加；支持右侧二维码导入。",
                ),
                AgentConfigSnippet(
                    title = "MCP Router (Streamable HTTP)",
                    content = mcpHub,
                    note = "在 RikkaHub MCP 设置中添加即可复用 Magpie 全部工具与记忆。",
                ),
            )

            "cherrystudio" -> listOf(
                AgentConfigSnippet(
                    title = "自定义服务商参数",
                    content = "Name: Magpie\nType: OpenAI\nAPI Host: $base/v1\nAPI Key: $key\nModel: $modelId",
                    note = "注意预览地址：若 Cherry Studio 自动拼接 /v1，请仅填 $base 避免 /v1/v1。",
                ),
                AgentConfigSnippet(
                    title = "MCP Router URL",
                    content = mcpHub,
                    note = "HTTP Streamable MCP 服务地址，供 Cherry Studio Mobile 共享资源库。",
                ),
            )

            "kelivo" -> listOf(
                AgentConfigSnippet(
                    title = "多协议网关地址",
                    content = "OpenAI Base URL: $base/v1\nAnthropic Base URL: $base\nGemini Base URL: $base\nAPI Key: $key\nModel: $modelId",
                ),
                AgentConfigSnippet(
                    title = "MCP Server URL",
                    content = mcpHub,
                ),
            )

            "chatbox" -> listOf(
                AgentConfigSnippet(
                    title = "自定义 API 提供方 (OpenAI 兼容)",
                    content = "API Host: $base\nAPI Path: /v1/chat/completions\nAPI Key: $key\nModel: $modelId",
                    note = "在 Chatbox 设置 → 模型提供方 → 添加自定义提供方中填写。",
                ),
            )

            "botdrop" -> listOf(
                AgentConfigSnippet(
                    title = "OpenClaw CLI 一键接入",
                    content = """
                        openclaw onboard --non-interactive --accept-risk \
                          --auth-choice custom-api-key \
                          --custom-base-url "$base/v1" \
                          --custom-model-id "$modelId" \
                          --custom-api-key "$key" \
                          --custom-provider-id "magpie" \
                          --custom-compatibility openai
                    """.trimIndent(),
                    note = "可在 BotDrop / Termux 终端中直接执行。",
                    isCommand = true,
                ),
                AgentConfigSnippet(
                    title = "~/.openclaw/config.json5",
                    content = """
                        {
                          agents: { defaults: { model: { primary: "magpie/$modelId" } } },
                          models: {
                            providers: {
                              magpie: {
                                baseUrl: "$base/v1",
                                api: "openai-completions",
                                auth: "bearer",
                                apiKey: "$key",
                                models: [{ id: "$modelId", name: "$modelId" }]
                              }
                            }
                          }
                        }
                    """.trimIndent(),
                ),
            )

            "termux" -> buildTermuxSnippets(base, key, modelId, termuxSub)

            else -> listOf(
                AgentConfigSnippet(
                    title = "通用网关端点 (OpenAI / Anthropic / Gemini)",
                    content = "OPENAI_BASE_URL=$base/v1\nOPENAI_API_KEY=$key\nANTHROPIC_BASE_URL=$base\nANTHROPIC_API_KEY=$key\nGOOGLE_GEMINI_BASE_URL=$base\nGEMINI_API_KEY=$key\nMODEL=$modelId",
                    note = "适用于 Open-AutoGLM、DSHA、Orca、T3 Code 等任何可配置 Base URL 的客户端。",
                ),
                AgentConfigSnippet(
                    title = "MCP Router (HTTP Streamable)",
                    content = mcpHub,
                ),
            )
        }
    }

    private fun buildTermuxSnippets(
        base: String,
        key: String,
        modelId: String,
        sub: TermuxSubAgent,
    ): List<AgentConfigSnippet> {
        val envCmd = when (sub) {
            TermuxSubAgent.CLAUDE -> """
                export ANTHROPIC_BASE_URL="$base"
                export ANTHROPIC_API_KEY="$key"
                export ANTHROPIC_MODEL="$modelId"
            """.trimIndent()

            TermuxSubAgent.CODEX -> """
                mkdir -p ~/.codex
                cat > ~/.codex/.env <<'EOF'
                OPENAI_BASE_URL=$base/v1
                OPENAI_API_KEY=$key
                EOF
            """.trimIndent()

            TermuxSubAgent.OPENCODE -> """
                export OPENAI_BASE_URL="$base/v1"
                export OPENAI_API_KEY="$key"
                export ANTHROPIC_BASE_URL="$base"
                export ANTHROPIC_API_KEY="$key"
            """.trimIndent()

            TermuxSubAgent.DSH -> """
                export MAGPIE_GATEWAY_KEY="$key"
                export OPENAI_BASE_URL="$base/v1"
                export OPENAI_API_KEY="$key"
            """.trimIndent()

            TermuxSubAgent.GEMINI -> """
                export GOOGLE_GEMINI_BASE_URL="$base"
                export GEMINI_API_KEY="$key"
            """.trimIndent()

            TermuxSubAgent.PI -> """
                export OPENAI_BASE_URL="$base/v1"
                export OPENAI_API_KEY="$key"
            """.trimIndent()

            TermuxSubAgent.DROIDCLAW -> """
                export OPENAI_BASE_URL="$base/v1"
                export OPENAI_API_KEY="$key"
                export MODEL="$modelId"
            """.trimIndent()
        }
        val skillsCmd = "curl -fsSL -H \"Authorization: Bearer $key\" \"$base/v1/magpie/skills/pull.sh\" | sh"
        return listOf(
            AgentConfigSnippet(
                title = "${sub.label} 环境变量 / 配置命令",
                content = envCmd,
                note = "也可点击「通过网关生成」调用 Magpie 原生 /v1/magpie/agent-config。",
                isCommand = true,
            ),
            AgentConfigSnippet(
                title = "同步 Magpie 技能库到 Termux",
                content = skillsCmd,
                isCommand = true,
            ),
        )
    }

    fun buildQrPayload(
        agentId: String,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
    ): String {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        return buildJsonObject {
            put("name", "Magpie")
            put("type", "openai")
            put("baseUrl", "$base/v1")
            put("anthropicBaseUrl", base)
            put("geminiBaseUrl", base)
            put("apiKey", key)
            if (model.isNotBlank()) put("model", model)
            put("agent", agentId)
        }.toString()
    }
}
