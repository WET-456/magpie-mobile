package com.magpie.mobile.agents

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID

enum class AgentProtocol(val id: String, val label: String) {
    OPENAI_CHAT("openai", "OpenAI"),
    OPENAI_RESPONSES("openai-responses", "Responses"),
    ANTHROPIC("anthropic", "Anthropic"),
    GEMINI("gemini", "Gemini"),
    OLLAMA("ollama", "Ollama"),
}

data class AgentQuickField(
    val label: String,
    val value: String,
    val hint: String = "",
)

data class AgentDeepLinkAction(
    val label: String,
    val uri: String,
    val note: String = "",
)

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

    fun supportedProtocols(agentId: String): List<AgentProtocol> = when (agentId) {
        "dsh-go" -> listOf(AgentProtocol.OPENAI_CHAT, AgentProtocol.ANTHROPIC, AgentProtocol.OPENAI_RESPONSES)
        "rikkahub" -> listOf(AgentProtocol.OPENAI_CHAT, AgentProtocol.OPENAI_RESPONSES, AgentProtocol.ANTHROPIC, AgentProtocol.GEMINI)
        "cherrystudio" -> listOf(AgentProtocol.OPENAI_CHAT, AgentProtocol.OPENAI_RESPONSES, AgentProtocol.ANTHROPIC, AgentProtocol.GEMINI)
        "kelivo" -> listOf(AgentProtocol.OPENAI_CHAT, AgentProtocol.OPENAI_RESPONSES, AgentProtocol.ANTHROPIC, AgentProtocol.GEMINI, AgentProtocol.OLLAMA)
        "chatbox" -> listOf(AgentProtocol.OPENAI_CHAT, AgentProtocol.OPENAI_RESPONSES, AgentProtocol.ANTHROPIC)
        "botdrop" -> listOf(AgentProtocol.OPENAI_CHAT, AgentProtocol.ANTHROPIC)
        "termux" -> listOf(AgentProtocol.OPENAI_CHAT, AgentProtocol.ANTHROPIC, AgentProtocol.GEMINI)
        else -> AgentProtocol.entries
    }

    private fun yamlSingleQuoted(raw: String): String =
        "'" + raw.replace("'", "''") + "'"

    /**
     * Generates the `cordis.patch.yml` payload baked inside the exported `dsh-magpie-bridge` `.tgz`
     * plugin package so DSH Go immediately discovers Magpie's `/v1/models` with zero manual typing.
     */
    fun dshBridgePatch(gatewayUrl: String, apiKey: String, defaultModel: String = ""): String {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        return buildString {
            appendLine("- insert:")
            appendLine("    - id: dsh-magpie-bridge")
            appendLine("      name: 'dsh-magpie-bridge'")
            appendLine("      config:")
            appendLine("        displayName: 'Magpie'")
            appendLine("        baseUrl: ${yamlSingleQuoted("$base/v1")}")
            appendLine("        apiKey: ${yamlSingleQuoted(key)}")
            if (defaultModel.isNotBlank()) {
                appendLine("        defaultModel: ${yamlSingleQuoted(defaultModel)}")
            }
            appendLine("        refreshSeconds: 30")
            appendLine("        firstEventTimeoutMs: 300000")
            appendLine("        idleTimeoutMs: 180000")
        }
    }

    /**
     * Exact one-field-per-row copyable parameters matching each client's real UI form & URL normalization.
     */
    fun buildQuickFields(
        agentId: String,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
    ): List<AgentQuickField> {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val modelId = model.ifBlank { "default" }
        val mcpHub = "$base/mcp/magpie/hub/$agentId"

        return when (agentId) {
            "dsh-go" -> {
                val (protoLabel, url, hint) = when (protocol) {
                    AgentProtocol.ANTHROPIC -> Triple("Anthropic", base, "dsh-go 自动拼接 /v1/messages")
                    AgentProtocol.OPENAI_RESPONSES -> Triple("Responses", "$base/v1", "自动拉取模型列表 /v1/models")
                    else -> Triple("OpenAI", "$base/v1", "在 dsh-go「模型渠道 → 添加渠道」填入后点拉取模型")
                }
                listOf(
                    AgentQuickField("协议类型", protoLabel),
                    AgentQuickField("Base URL", url, hint),
                    AgentQuickField("API Key", key, "对应 Magpie 专属密钥 mobile-dsh-go"),
                    AgentQuickField("模型 ID", modelId, "也可留空由 dsh-go 自动从 /v1/models 发现全部模型"),
                    AgentQuickField("MCP 地址 (Streamable HTTP)", mcpHub, "在 dsh-go MCP 设置中复用 Magpie 工具与技能"),
                )
            }

            "rikkahub" -> {
                // Verified against rikkahub/rikkahub ProviderSetting.kt:
                // OpenAI -> baseUrl + /chat/completions or /responses; Claude -> baseUrl ending /v1; Google -> baseUrl ending /v1beta
                val (typeName, url, pathHint) = when (protocol) {
                    AgentProtocol.ANTHROPIC -> Triple("Claude", "$base/v1", "RikkaHub Claude 提供商默认带 /v1 后缀")
                    AgentProtocol.GEMINI -> Triple("Google (Gemini)", "$base/v1beta", "RikkaHub Gemini 提供商默认带 /v1beta 后缀")
                    AgentProtocol.OPENAI_RESPONSES -> Triple("OpenAI (开启 Responses API)", "$base/v1", "开启「使用 Responses API」开关，路径 /responses")
                    else -> Triple("OpenAI", "$base/v1", "支持上方「一键接入」通过导入码免手填导入")
                }
                listOf(
                    AgentQuickField("提供商类型", typeName),
                    AgentQuickField("Base URL", url, pathHint),
                    AgentQuickField("API Key", key),
                    AgentQuickField("模型 ID", modelId, "保存后点「获取模型」即可列出全部 Magpie 模型"),
                    AgentQuickField("MCP 地址 (HTTP)", mcpHub),
                )
            }

            "cherrystudio" -> {
                // Cherry Studio auto-appends /v1 on OpenAI hosts unless trailing # is added; Anthropic uses base without /v1.
                val (typeName, host, hint) = when (protocol) {
                    AgentProtocol.ANTHROPIC -> Triple("Anthropic", base, "预览请求地址应为 $base/v1/messages")
                    AgentProtocol.GEMINI -> Triple("Gemini", "$base/v1beta", "预览请求地址应为 $base/v1beta/models/...")
                    AgentProtocol.OPENAI_RESPONSES -> Triple("OpenAI Responses", "$base/v1", "若预览出现 /v1/v1 请改填 $base")
                    else -> Triple("OpenAI", "$base", "Cherry Studio 会自动补全 /v1；若未补全请填 $base/v1")
                }
                listOf(
                    AgentQuickField("服务商类型", typeName),
                    AgentQuickField("API 地址 (Host)", host, hint),
                    AgentQuickField("API 密钥", key),
                    AgentQuickField("模型 ID", modelId),
                    AgentQuickField("MCP Router", mcpHub),
                )
            }

            "kelivo" -> {
                // Verified against Chevey339/kelivo model_provider.dart: OpenAI calls ${baseUrl}/models
                val (typeName, url, hint) = when (protocol) {
                    AgentProtocol.ANTHROPIC -> Triple("Anthropic", "$base/v1", "可在 Kelivo 单模型路由中单独切换协议")
                    AgentProtocol.GEMINI -> Triple("Gemini", "$base/v1beta", "支持原生 Gemini 协议与多模态")
                    AgentProtocol.OLLAMA -> Triple("Ollama", base, "Magpie 原生兼容 /api/tags 与 /api/chat")
                    AgentProtocol.OPENAI_RESPONSES -> Triple("OpenAI Responses", "$base/v1", "支持推理模型 Responses 流式")
                    else -> Triple("OpenAI", "$base/v1", "Kelivo 将请求 $base/v1/models 自动发现模型")
                }
                listOf(
                    AgentQuickField("接口协议", typeName),
                    AgentQuickField("Base URL", url, hint),
                    AgentQuickField("API Key", key),
                    AgentQuickField("模型 ID", modelId),
                    AgentQuickField("MCP Server", mcpHub),
                )
            }

            "chatbox" -> {
                val (typeName, path) = when (protocol) {
                    AgentProtocol.ANTHROPIC -> "Claude / Anthropic" to "/v1/messages"
                    AgentProtocol.OPENAI_RESPONSES -> "OpenAI Responses" to "/v1/responses"
                    else -> "OpenAI API 兼容" to "/v1/chat/completions"
                }
                listOf(
                    AgentQuickField("API 模式", typeName),
                    AgentQuickField("API Host", base, "Chatbox 会拼接下方 API Path"),
                    AgentQuickField("API Path", path),
                    AgentQuickField("API Key", key),
                    AgentQuickField("模型 ID", modelId),
                )
            }

            "botdrop" -> {
                val (apiType, url) = if (protocol == AgentProtocol.ANTHROPIC) {
                    "anthropic-messages" to base
                } else {
                    "openai-completions" to "$base/v1"
                }
                listOf(
                    AgentQuickField("配置文件路径", "~/.openclaw/openclaw.json", "BotDrop 实际读取的 OpenClaw 配置文件"),
                    AgentQuickField("Provider API 类型", apiType),
                    AgentQuickField("Base URL", url),
                    AgentQuickField("API Key", key),
                    AgentQuickField("主模型 (primary)", "magpie/$modelId"),
                )
            }

            else -> {
                val (urlLabel, url) = when (protocol) {
                    AgentProtocol.ANTHROPIC -> "Anthropic Base URL" to base
                    AgentProtocol.GEMINI -> "Gemini Base URL" to "$base/v1beta"
                    AgentProtocol.OLLAMA -> "Ollama Host" to base
                    AgentProtocol.OPENAI_RESPONSES -> "Responses Base URL" to "$base/v1"
                    else -> "OpenAI Base URL" to "$base/v1"
                }
                listOf(
                    AgentQuickField(urlLabel, url),
                    AgentQuickField("API Key", key),
                    AgentQuickField("模型 ID", modelId),
                    AgentQuickField("MCP Hub (Streamable HTTP)", mcpHub),
                )
            }
        }
    }

    /**
     * Authentic deep-link actions verified against each client's AndroidManifest / router source code.
     */
    fun deepLinksFor(
        agentId: String,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
    ): List<AgentDeepLinkAction> = when (agentId) {
        "dsh-go" -> listOf(
            AgentDeepLinkAction(
                label = "直达 dsh-go 模型渠道设置",
                uri = "dshgo://open/models",
                note = "通过 dshgo://open/models 跳转到自定义模型渠道页",
            ),
            AgentDeepLinkAction(
                label = "打开 dsh-go Agent 渠道",
                uri = "dshgo://open/agent-channels",
                note = "查看或绑定已接入的 Agent 模型渠道",
            ),
        )
        "chatbox" -> listOf(
            AgentDeepLinkAction(
                label = "一键导入配置到 Chatbox",
                uri = buildChatboxDeepLink(gatewayUrl, apiKey, model, protocol),
                note = "调用 chatbox://provider/import 自动写入 Magpie 网关与密钥",
            ),
        )
        "cherrystudio" -> listOf(
            AgentDeepLinkAction(
                label = "打开 Cherry Studio",
                uri = "cherrystudio://",
                note = "进入「设置 → 模型服务 → 添加自定义服务商」粘贴上方字段",
            ),
        )
        else -> emptyList()
    }

    fun buildSnippets(
        agentId: String,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        termuxSub: TermuxSubAgent = TermuxSubAgent.CLAUDE,
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
    ): List<AgentConfigSnippet> {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val modelId = model.ifBlank { "default" }
        val mcpHub = "$base/mcp/magpie/hub/$agentId"

        return when (agentId) {
            "dsh-go" -> listOf(
                AgentConfigSnippet(
                    title = "方式一：dsh-go 原生模型渠道（推荐）",
                    content = """
                        名称: Magpie
                        协议: ${when (protocol) { AgentProtocol.ANTHROPIC -> "Anthropic"; AgentProtocol.OPENAI_RESPONSES -> "Responses"; else -> "OpenAI" }}
                        Base URL: ${if (protocol == AgentProtocol.ANTHROPIC) base else "$base/v1"}
                        API Key: $key
                        模型: 点击「拉取模型」自动发现（或填 $modelId）
                    """.trimIndent(),
                    note = "点击上方「直达 dsh-go 模型渠道设置」即可直接打开填表页，无需修改任何文件。",
                ),
                AgentConfigSnippet(
                    title = "方式二：cordis.patch.yml (dsh-magpie-connect)",
                    content = """
                        - id: dsh-magpie-connect
                          name: 'dsh-magpie-connect'
                          config:
                            providerId: dsh-magpie-connect
                            displayName: Magpie
                            baseUrl: $base/v1
                            apiKey: $key
                            refreshSeconds: 30
                            maxRetries: 2
                            timeoutMs: 1800000
                            firstEventTimeoutMs: 300000
                            idleTimeoutMs: 180000
                            searchMode: 'mcp'
                    """.trimIndent(),
                    note = "如安装了 dsh-magpie-connect 插件，粘贴至 cordis.patch.yml 即可每 30 秒自动同步最新模型列表。",
                ),
            )

            "rikkahub" -> listOf(
                AgentConfigSnippet(
                    title = "RikkaHub 原生分享串 (ai-provider:v1)",
                    content = buildRikkaHubSharePayload(gatewayUrl, apiKey, protocol),
                    note = "与 RikkaHub ShareSheet.kt 编码 100% 一致。推荐点右上角二维码 →「保存到相册」→ 在 RikkaHub「设置 → 服务商 → 导入 → 从相册选择」免手填导入。",
                ),
                AgentConfigSnippet(
                    title = "MCP Router (Streamable HTTP)",
                    content = mcpHub,
                    note = "在 RikkaHub「设置 → MCP」中添加 HTTP 服务，直接调用 Magpie 工具与记忆库。",
                ),
            )

            "cherrystudio" -> listOf(
                AgentConfigSnippet(
                    title = "Cherry Studio 自定义服务商配置",
                    content = """
                        名称: Magpie
                        类型: ${when (protocol) { AgentProtocol.ANTHROPIC -> "Anthropic"; AgentProtocol.GEMINI -> "Gemini"; AgentProtocol.OPENAI_RESPONSES -> "OpenAI Responses"; else -> "OpenAI" }}
                        API 地址: ${when (protocol) { AgentProtocol.GEMINI -> "$base/v1beta"; AgentProtocol.OPENAI_RESPONSES -> "$base/v1"; else -> base }}
                        API 密钥: $key
                        模型 ID: $modelId
                    """.trimIndent(),
                    note = "在 Cherry Studio「设置 → 模型服务 → 自定义服务商」填写后，点「管理」自动获取模型列表（若预览出现 /v1/v1 请在地址末尾加 # 或去掉 /v1）。",
                ),
                AgentConfigSnippet(
                    title = "MCP Router (Streamable HTTP)",
                    content = mcpHub,
                    note = "供 Cherry Studio Mobile 共享 Magpie 工具与技能。",
                ),
            )

            "kelivo" -> listOf(
                AgentConfigSnippet(
                    title = "Kelivo 自定义服务商参数",
                    content = """
                        名称: Magpie
                        协议: ${protocol.label}
                        Base URL: ${when (protocol) { AgentProtocol.GEMINI -> "$base/v1beta"; AgentProtocol.OLLAMA -> base; else -> "$base/v1" }}
                        API Key: $key
                        模型 ID: $modelId
                    """.trimIndent(),
                    note = "Kelivo 保存后可直接点「获取模型」从 $base/v1/models 拉取全部可用模型；单模型支持切换 OpenAI / Responses / Anthropic / Gemini 协议。",
                ),
                AgentConfigSnippet(
                    title = "MCP Server URL",
                    content = mcpHub,
                ),
            )

            "chatbox" -> listOf(
                AgentConfigSnippet(
                    title = "Chatbox 导入配置 JSON（支持剪贴板导入）",
                    content = buildChatboxImportJson(gatewayUrl, apiKey, model, protocol),
                    note = "点击上方「一键导入配置到 Chatbox」，或复制此 JSON 在 Chatbox「设置 → 模型提供方 → 导入」粘贴即可。",
                ),
            )

            "botdrop" -> listOf(
                AgentConfigSnippet(
                    title = "OpenClaw CLI 一键写入 (~/.openclaw/openclaw.json)",
                    content = """
                        openclaw onboard --non-interactive --accept-risk \
                          --auth-choice custom-api-key \
                          --custom-base-url "${if (protocol == AgentProtocol.ANTHROPIC) base else "$base/v1"}" \
                          --custom-model-id "$modelId" \
                          --custom-api-key "$key" \
                          --custom-provider-id "magpie" \
                          --custom-compatibility ${if (protocol == AgentProtocol.ANTHROPIC) "anthropic" else "openai"}
                    """.trimIndent(),
                    note = "可在 BotDrop / Termux 终端中直接执行，自动写入 ~/.openclaw/openclaw.json。",
                    isCommand = true,
                ),
                AgentConfigSnippet(
                    title = "~/.openclaw/openclaw.json (BotDropConfig 标准格式)",
                    content = """
                        {
                          "agents": {
                            "defaults": {
                              "model": { "primary": "magpie/$modelId" }
                            }
                          },
                          "models": {
                            "mode": "merge",
                            "providers": {
                              "magpie": {
                                "baseUrl": "${if (protocol == AgentProtocol.ANTHROPIC) base else "$base/v1"}",
                                "api": "${if (protocol == AgentProtocol.ANTHROPIC) "anthropic-messages" else "openai-completions"}",
                                "apiKey": "$key",
                                "models": [
                                  { "id": "$modelId", "name": "$modelId" }
                                ]
                              }
                            }
                          }
                        }
                    """.trimIndent(),
                    note = "严格对齐 BotDropConfig.java 的 ~/.openclaw/openclaw.json 结构（models.mode = \"merge\"）。",
                ),
            )

            "termux" -> buildTermuxSnippets(base, key, modelId, termuxSub)

            else -> listOf(
                AgentConfigSnippet(
                    title = "全协议环境变量（OpenAI / Anthropic / Gemini / Ollama）",
                    content = """
                        OPENAI_BASE_URL=$base/v1
                        OPENAI_API_KEY=$key
                        ANTHROPIC_BASE_URL=$base
                        ANTHROPIC_API_KEY=$key
                        GOOGLE_GEMINI_BASE_URL=$base
                        GEMINI_API_KEY=$key
                        OLLAMA_HOST=$base
                        MODEL=$modelId
                    """.trimIndent(),
                    note = "适用于 Open-AutoGLM、ChatterUI、Orca、T3 Code 等任何支持自定义网关的客户端。",
                ),
                AgentConfigSnippet(
                    title = "终端快速连通验证 (curl)",
                    content = """
                        curl -s "$base/v1/models" -H "Authorization: Bearer $key"
                    """.trimIndent(),
                    isCommand = true,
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
                note = "也可点击「网关生成」调用 Magpie 原生 /v1/magpie/agent-config 生成完整配置文件。",
                isCommand = true,
            ),
            AgentConfigSnippet(
                title = "同步 Magpie 技能库到 Termux",
                content = skillsCmd,
                isCommand = true,
            ),
        )
    }

    /**
     * Exact RikkaHub `ShareSheet.kt` (`encodeForShare` / `decodeProviderSetting`) format:
     * `ai-provider:v1:<base64(ProviderSetting JSON)>`
     */
    fun buildRikkaHubSharePayload(
        gatewayUrl: String,
        apiKey: String,
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
        model: String = "",
        uuid: String = UUID.nameUUIDFromBytes("magpie-${protocol.id}".toByteArray(StandardCharsets.UTF_8)).toString(),
    ): String {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val modelsArr = buildJsonArray {
            if (model.isNotBlank()) {
                add(buildJsonObject {
                    put("id", UUID.nameUUIDFromBytes("magpie-model-$model".toByteArray(StandardCharsets.UTF_8)).toString())
                    put("modelId", model)
                    put("displayName", model.substringAfterLast('/'))
                })
            }
        }
        val jsonObj = when (protocol) {
            AgentProtocol.ANTHROPIC -> buildJsonObject {
                put("type", "claude")
                put("id", uuid)
                put("enabled", true)
                put("name", "Magpie (Claude)")
                put("apiKey", key)
                put("baseUrl", "$base/v1")
                put("models", modelsArr)
            }
            AgentProtocol.GEMINI -> buildJsonObject {
                put("type", "google")
                put("id", uuid)
                put("enabled", true)
                put("name", "Magpie (Gemini)")
                put("apiKey", key)
                put("baseUrl", "$base/v1beta")
                put("models", modelsArr)
            }
            AgentProtocol.OPENAI_RESPONSES -> buildJsonObject {
                put("type", "openai")
                put("id", uuid)
                put("enabled", true)
                put("name", "Magpie (Responses)")
                put("apiKey", key)
                put("baseUrl", "$base/v1")
                put("chatCompletionsPath", "/chat/completions")
                put("useResponseApi", true)
                put("responsesPath", "/responses")
                put("models", modelsArr)
            }
            else -> buildJsonObject {
                put("type", "openai")
                put("id", uuid)
                put("enabled", true)
                put("name", "Magpie")
                put("apiKey", key)
                put("baseUrl", "$base/v1")
                put("chatCompletionsPath", "/chat/completions")
                put("useResponseApi", false)
                put("responsesPath", "/responses")
                put("models", modelsArr)
            }
        }
        val b64 = Base64.getEncoder().encodeToString(jsonObj.toString().toByteArray(StandardCharsets.UTF_8))
        return "ai-provider:v1:$b64"
    }

    /**
     * Exact Chatbox `CustomProviderConfigSchema` JSON verified from `chatboxai/chatbox/src/renderer/utils/provider-config.ts`.
     */
    fun buildChatboxImportJson(
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
    ): String {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val (cbType, apiPath) = when (protocol) {
            AgentProtocol.ANTHROPIC -> "anthropic" to "/v1/messages"
            AgentProtocol.OPENAI_RESPONSES -> "openai-responses" to "/v1/responses"
            else -> "openai" to "/v1/chat/completions"
        }
        return buildJsonObject {
            put("isCustom", true)
            put("id", "magpie-gateway")
            put("name", "Magpie")
            put("type", cbType)
            put("settings", buildJsonObject {
                put("apiHost", base)
                put("apiPath", apiPath)
                put("apiKey", key)
                if (model.isNotBlank()) {
                    put("models", buildJsonArray {
                        add(buildJsonObject {
                            put("modelId", model)
                            put("type", "chat")
                        })
                    })
                }
            })
        }.toString()
    }

    /**
     * Exact Chatbox deep link verified from `chatboxai/chatbox/src/main/deeplinks.ts`:
     * `chatbox://provider/import?config=<base64>`
     */
    fun buildChatboxDeepLink(
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
    ): String {
        val jsonStr = buildChatboxImportJson(gatewayUrl, apiKey, model, protocol)
        val b64 = Base64.getEncoder().encodeToString(jsonStr.toByteArray(StandardCharsets.UTF_8))
        val encoded = URLEncoder.encode(b64, "UTF-8")
        return "chatbox://provider/import?config=$encoded"
    }

    fun buildQrPayload(
        agentId: String,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
    ): String = when (agentId) {
        "rikkahub" -> buildRikkaHubSharePayload(gatewayUrl, apiKey, protocol, model)
        "chatbox" -> buildChatboxDeepLink(gatewayUrl, apiKey, model, protocol)
        else -> {
            val base = gatewayUrl.trimEnd('/')
            val key = apiKey.ifBlank { "magpie" }
            buildJsonObject {
                put("name", "Magpie")
                put("type", protocol.id)
                put("baseUrl", "$base/v1")
                put("anthropicBaseUrl", base)
                put("geminiBaseUrl", "$base/v1beta")
                put("ollamaHost", base)
                put("mcpUrl", "$base/mcp/magpie/hub/$agentId")
                put("apiKey", key)
                if (model.isNotBlank()) put("model", model)
                put("agent", agentId)
            }.toString()
        }
    }

    /**
     * Multi-line `ai-provider:v1` payload verified against Kelivo's `importProvidersFromText`:
     * imports OpenAI + Claude + Gemini endpoints into Kelivo in a single paste.
     */
    fun buildKelivoAllProtocolsSharePayload(
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
    ): String = listOf(
        AgentProtocol.OPENAI_CHAT,
        AgentProtocol.ANTHROPIC,
        AgentProtocol.GEMINI,
    ).joinToString("\n") { proto ->
        buildRikkaHubSharePayload(gatewayUrl, apiKey, proto, model)
    }

    /**
     * Idempotently inserts or updates the `dsh-magpie-connect` entry inside `cordis.patch.yml`
     * without clobbering any other user plugin blocks.
     */
    fun mergeCordisPatchYaml(
        existingYaml: String,
        gatewayUrl: String,
        apiKey: String,
    ): String {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val block = """
            - id: dsh-magpie-connect
              name: 'dsh-magpie-connect'
              config:
                providerId: dsh-magpie-connect
                displayName: Magpie
                baseUrl: $base/v1
                apiKey: $key
                refreshSeconds: 30
                maxRetries: 2
                timeoutMs: 1800000
                firstEventTimeoutMs: 300000
                idleTimeoutMs: 180000
                searchMode: 'mcp'
        """.trimIndent()
        val trimmed = existingYaml.trim()
        if (trimmed.isEmpty()) return "$block\n"

        val lines = existingYaml.replace("\r\n", "\n").split('\n')
        val out = mutableListOf<String>()
        var i = 0
        var replaced = false
        while (i < lines.size) {
            val line = lines[i]
            if (line.trimStart().startsWith("- id:") && line.contains("dsh-magpie-connect")) {
                out.addAll(block.split('\n'))
                replaced = true
                i++
                // Skip indented continuation lines belonging to this list item
                while (i < lines.size) {
                    val next = lines[i]
                    if (next.trimStart().startsWith("- ") && !next.startsWith("  ")) break
                    i++
                }
            } else {
                out.add(line)
                i++
            }
        }
        if (!replaced) {
            if (out.isNotEmpty() && out.last().isNotBlank()) out.add("")
            out.addAll(block.split('\n'))
        }
        return out.joinToString("\n").trimEnd() + "\n"
    }

    private val prettyJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

    /**
     * Idempotently merges Magpie's provider block into `~/.openclaw/openclaw.json` (`models.mode = "merge"`)
     * while preserving every other existing key/provider/channel inside BotDrop / OpenClaw.
     */
    fun mergeOpenClawJson(
        existingJson: String,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
        exposedModels: List<String> = emptyList(),
    ): String {
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val modelId = model.ifBlank { exposedModels.firstOrNull().orEmpty().ifBlank { "default" } }
        val apiType = if (protocol == AgentProtocol.ANTHROPIC) "anthropic-messages" else "openai-completions"
        val baseUrl = if (protocol == AgentProtocol.ANTHROPIC) base else "$base/v1"

        val rootMap: MutableMap<String, JsonElement> = runCatching {
            if (existingJson.isBlank()) mutableMapOf()
            else (prettyJson.parseToJsonElement(existingJson) as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        }.getOrDefault(mutableMapOf())

        // Merge agents.defaults.model.primary = "magpie/$modelId"
        val agentsMap = (rootMap["agents"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        val defaultsMap = (agentsMap["defaults"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        val modelMap = (defaultsMap["model"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        modelMap["primary"] = JsonPrimitive("magpie/$modelId")
        defaultsMap["model"] = JsonObject(modelMap)
        agentsMap["defaults"] = JsonObject(defaultsMap)
        rootMap["agents"] = JsonObject(agentsMap)

        // Merge models.mode = "merge" & models.providers.magpie
        val modelsMap = (rootMap["models"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        modelsMap["mode"] = JsonPrimitive("merge")
        val providersMap = (modelsMap["providers"] as? JsonObject)?.toMutableMap() ?: mutableMapOf()
        val modelIds = (listOf(modelId) + exposedModels.take(12)).distinct().filter { it.isNotBlank() }
        val magpieProvider = buildJsonObject {
            put("baseUrl", baseUrl)
            put("api", apiType)
            put("apiKey", key)
            put("models", buildJsonArray {
                modelIds.forEach { id ->
                    add(buildJsonObject {
                        put("id", id)
                        put("name", id)
                    })
                }
            })
        }
        providersMap["magpie"] = magpieProvider
        modelsMap["providers"] = JsonObject(providersMap)
        rootMap["models"] = JsonObject(modelsMap)

        return prettyJson.encodeToString(JsonObject.serializer(), JsonObject(rootMap)) + "\n"
    }

    /**
     * Builds target relative file map (`relative/path` under `$HOME`) for automated writing into Termux.
     */
    fun buildTermuxAutoFiles(
        sub: TermuxSubAgent,
        gatewayUrl: String,
        apiKey: String,
        model: String = "",
        gatewayFiles: Map<String, String> = emptyMap(),
    ): Map<String, String> {
        if (gatewayFiles.isNotEmpty()) {
            return gatewayFiles.entries.associate { (rawPath, content) ->
                val rel = rawPath.trim()
                    .removePrefix("~/")
                    .removePrefix("\$HOME/")
                    .trimStart('/')
                rel to content
            }.filterKeys { it.isNotBlank() }
        }
        val base = gatewayUrl.trimEnd('/')
        val key = apiKey.ifBlank { "magpie" }
        val modelId = model.ifBlank { "default" }
        return when (sub) {
            TermuxSubAgent.CLAUDE -> mapOf(
                ".claude/settings.json" to prettyJson.encodeToString(
                    JsonObject.serializer(),
                    buildJsonObject {
                        put("env", buildJsonObject {
                            put("ANTHROPIC_BASE_URL", base)
                            put("ANTHROPIC_API_KEY", key)
                            put("ANTHROPIC_MODEL", modelId)
                        })
                    },
                ) + "\n",
            )
            TermuxSubAgent.CODEX -> mapOf(
                ".codex/.env" to "OPENAI_BASE_URL=$base/v1\nOPENAI_API_KEY=$key\n",
            )
            TermuxSubAgent.OPENCODE -> mapOf(
                ".config/opencode/magpie.env" to
                    "OPENAI_BASE_URL=$base/v1\nOPENAI_API_KEY=$key\nANTHROPIC_BASE_URL=$base\nANTHROPIC_API_KEY=$key\n",
            )
            TermuxSubAgent.DSH -> mapOf(
                ".dsh/magpie.env" to "MAGPIE_GATEWAY_KEY=$key\nOPENAI_BASE_URL=$base/v1\nOPENAI_API_KEY=$key\n",
            )
            TermuxSubAgent.GEMINI -> mapOf(
                ".gemini/.env" to "GOOGLE_GEMINI_BASE_URL=$base\nGEMINI_API_KEY=$key\n",
            )
            TermuxSubAgent.PI, TermuxSubAgent.DROIDCLAW -> mapOf(
                ".magpie-env" to "OPENAI_BASE_URL=$base/v1\nOPENAI_API_KEY=$key\nMODEL=$modelId\n",
            )
        }
    }

    /**
     * Generates a safe POSIX `sh` script using base64 payloads to atomically create/update files under `$HOME`.
     */
    fun buildPosixFilesWriteScript(relativeFiles: Map<String, String>): String {
        val sb = StringBuilder()
        sb.append("set -e\n")
        relativeFiles.forEach { (relPath, content) ->
            val safeRel = relPath.trim().removePrefix("~/").trimStart('/').replace("'", "")
            if (safeRel.isBlank() || safeRel.contains("..")) return@forEach
            val b64 = Base64.getEncoder().encodeToString(content.toByteArray(StandardCharsets.UTF_8))
            val dir = safeRel.substringBeforeLast('/', "")
            if (dir.isNotBlank()) {
                sb.append("mkdir -p \"\$HOME/$dir\"\n")
            }
            sb.append("printf '%s' '$b64' | base64 -d > \"\$HOME/$safeRel\"\n")
        }
        return sb.toString()
    }
}
