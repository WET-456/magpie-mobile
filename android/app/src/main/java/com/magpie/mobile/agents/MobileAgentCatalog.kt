package com.magpie.mobile.agents

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build

enum class MobileAgentCategory(val labelZh: String, val labelEn: String) {
    CODING_AGENT("编程 Agent", "Coding Agent"),
    LLM_CLIENT("对话客户端", "LLM Client"),
    CLI_ENV("终端环境", "CLI Environment"),
    CUSTOM("通用兼容", "Custom"),
}

data class MobileAgentSpec(
    val id: String,
    val name: String,
    val shortCode: String,
    val subtitleZh: String,
    val subtitleEn: String,
    val category: MobileAgentCategory,
    val packageNames: List<String>,
    val githubRepo: String,
    val protocols: List<String>,
    val supportsMcp: Boolean = false,
    val supportsQr: Boolean = false,
    val accentHex: Long,
) {
    fun githubUrl(): String = if (githubRepo.isNotBlank()) "https://github.com/$githubRepo" else ""
}

data class DetectedMobileAgent(
    val spec: MobileAgentSpec,
    val installedPackage: String? = null,
) {
    val isInstalled: Boolean get() = !installedPackage.isNullOrBlank()
}

object MobileAgentCatalog {
    val all: List<MobileAgentSpec> = listOf(
        MobileAgentSpec(
            id = "dsh-go",
            name = "dsh-go",
            shortCode = "DS",
            subtitleZh = "DeepSeek Harness 移动端 · 支持多 Agent 与 cordis.patch.yml",
            subtitleEn = "DeepSeek Harness mobile client · cordis.patch.yml",
            category = MobileAgentCategory.CODING_AGENT,
            packageNames = listOf("io.github.ccch1mneyyy.dsh_app"),
            githubRepo = "ccch1mneyyy/dsh-go",
            protocols = listOf("OpenAI", "Anthropic", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFF4F6DF5,
        ),
        MobileAgentSpec(
            id = "rikkahub",
            name = "RikkaHub",
            shortCode = "RK",
            subtitleZh = "9.6k★ 原生 Compose · 支持 PRoot Workspace 与二维码导入",
            subtitleEn = "9.6k★ native Compose · PRoot workspace & QR import",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("me.rerere.rikkahub", "me.rerere.rikkahub.revised"),
            githubRepo = "rikkahub/rikkahub",
            protocols = listOf("OpenAI", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = true,
            accentHex = 0xFF8B5CF6,
        ),
        MobileAgentSpec(
            id = "cherrystudio",
            name = "Cherry Studio",
            shortCode = "CS",
            subtitleZh = "54k★ 生态手机端 · 统一模型服务与 MCP Router",
            subtitleEn = "54k★ ecosystem mobile app · models & MCP Router",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("com.cherryai.cherrystudio_app"),
            githubRepo = "CherryHQ/cherry-studio-app",
            protocols = listOf("OpenAI", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFFE11D48,
        ),
        MobileAgentSpec(
            id = "kelivo",
            name = "Kelivo",
            shortCode = "KL",
            subtitleZh = "5.1k★ Flutter 多端 · 本地工作区与 MCP 工具",
            subtitleEn = "5.1k★ Flutter client · local workspace & MCP",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("com.psyche.kelivo"),
            githubRepo = "Chevey339/kelivo",
            protocols = listOf("OpenAI", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFF0EA5E9,
        ),
        MobileAgentSpec(
            id = "chatbox",
            name = "Chatbox",
            shortCode = "CB",
            subtitleZh = "42k★ 轻量全平台 · 自定义 OpenAI 兼容网关",
            subtitleEn = "42k★ lightweight client · custom OpenAI endpoint",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("xyz.chatboxapp.chatbox"),
            githubRepo = "chatboxai/chatbox",
            protocols = listOf("OpenAI", "Anthropic"),
            supportsMcp = false,
            supportsQr = false,
            accentHex = 0xFF2563EB,
        ),
        MobileAgentSpec(
            id = "botdrop",
            name = "BotDrop / OpenClaw",
            shortCode = "OC",
            subtitleZh = "免手敲 Termux 的 OpenClaw 自主 Agent 手机宿主",
            subtitleEn = "GUI host for OpenClaw autonomous agent on Android",
            category = MobileAgentCategory.CODING_AGENT,
            packageNames = listOf("app.botdrop"),
            githubRepo = "zhixianio/botdrop-android",
            protocols = listOf("OpenAI", "Anthropic"),
            supportsMcp = false,
            supportsQr = false,
            accentHex = 0xFF059669,
        ),
        MobileAgentSpec(
            id = "termux",
            name = "Termux CLI",
            shortCode = "TX",
            subtitleZh = "Claude Code / Codex / OpenCode / Gemini CLI / Pi / SillyTavern",
            subtitleEn = "Claude Code, Codex, OpenCode, Gemini CLI, Pi, SillyTavern",
            category = MobileAgentCategory.CLI_ENV,
            packageNames = listOf("com.termux"),
            githubRepo = "termux/termux-app",
            protocols = listOf("OpenAI", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFF3F3F46,
        ),
        MobileAgentSpec(
            id = "custom",
            name = "Custom Agent",
            shortCode = "AI",
            subtitleZh = "Open-AutoGLM / DSHA / Orca / T3 Code 等任意兼容客户端",
            subtitleEn = "Open-AutoGLM, DSHA, Orca, T3 Code, or any compatible app",
            category = MobileAgentCategory.CUSTOM,
            packageNames = emptyList(),
            githubRepo = "",
            protocols = listOf("OpenAI", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = true,
            accentHex = 0xFF6366F1,
        ),
    )

    fun detect(context: Context): List<DetectedMobileAgent> {
        val pm = context.packageManager
        return all.map { spec ->
            val found = spec.packageNames.firstOrNull { pkg -> isPackageInstalled(pm, pkg) }
            DetectedMobileAgent(spec = spec, installedPackage = found)
        }
    }

    private fun isPackageInstalled(pm: PackageManager, pkg: String): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, 0)
            }
            true
        } catch (_: Exception) {
            false
        }

    fun launchApp(context: Context, packageName: String): Boolean =
        runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    fun runInTermux(context: Context, command: String): Boolean =
        runCatching {
            val intent = Intent("com.termux.RUN_COMMAND").apply {
                setClassName("com.termux", "com.termux.app.RunCommandService")
                putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/com.termux/files/usr/bin/bash")
                putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-lc", command))
                putExtra("com.termux.RUN_COMMAND_BACKGROUND", false)
            }
            context.startService(intent)
            true
        }.getOrDefault(false)

    fun openExternalUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
