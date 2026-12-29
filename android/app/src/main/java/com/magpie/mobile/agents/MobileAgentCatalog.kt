package com.magpie.mobile.agents

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import androidx.annotation.DrawableRes
import com.magpie.mobile.R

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
    @DrawableRes val iconRes: Int = 0,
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
            subtitleZh = "DeepSeek Harness 移动端 · OpenAI / Anthropic / Responses / dshgo:// 直达",
            subtitleEn = "DeepSeek Harness mobile client · OpenAI / Anthropic / Responses",
            category = MobileAgentCategory.CODING_AGENT,
            packageNames = listOf("io.github.ccch1mneyyy.dsh_app"),
            githubRepo = "ccch1mneyyy/dsh-Go",
            protocols = listOf("OpenAI", "Responses", "Anthropic", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFF4F6DF5,
            iconRes = R.drawable.ic_agent_dsh_go,
        ),
        MobileAgentSpec(
            id = "rikkahub",
            name = "RikkaHub",
            shortCode = "RK",
            subtitleZh = "9.8k★ 原生 Compose · 支持 ai-provider:v1 相册/扫码一键导入与 MCP",
            subtitleEn = "9.8k★ native Compose · ai-provider:v1 QR import & MCP",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("me.rerere.rikkahub", "me.rerere.rikkahub.revised"),
            githubRepo = "rikkahub/rikkahub",
            protocols = listOf("OpenAI", "Responses", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = true,
            accentHex = 0xFF18181B,
            iconRes = R.drawable.ic_agent_rikkahub,
        ),
        MobileAgentSpec(
            id = "cherrystudio",
            name = "Cherry Studio",
            shortCode = "CS",
            subtitleZh = "54k★ 生态手机端 · OpenAI / Anthropic / Gemini 与 Streamable MCP",
            subtitleEn = "54k★ ecosystem mobile app · multi-protocol & MCP Router",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("com.cherryai.cherrystudio_app"),
            githubRepo = "CherryHQ/cherry-studio-app",
            protocols = listOf("OpenAI", "Responses", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFFE11D48,
            iconRes = R.drawable.ic_agent_cherrystudio,
        ),
        MobileAgentSpec(
            id = "kelivo",
            name = "Kelivo",
            shortCode = "KL",
            subtitleZh = "5.2k★ Flutter 多端 · 多协议自动拉取模型、本地工作区与 MCP",
            subtitleEn = "5.2k★ Flutter client · multi-protocol model fetch & MCP",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("com.psyche.kelivo"),
            githubRepo = "Chevey339/kelivo",
            protocols = listOf("OpenAI", "Responses", "Anthropic", "Gemini", "Ollama", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFF2E5B9A,
            iconRes = R.drawable.ic_agent_kelivo,
        ),
        MobileAgentSpec(
            id = "chatbox",
            name = "Chatbox",
            shortCode = "CB",
            subtitleZh = "42k★ 全平台 · 支持 chatbox:// 一键导入与自定义 OpenAI / Claude 网关",
            subtitleEn = "42k★ client · chatbox:// import & custom OpenAI / Claude gateway",
            category = MobileAgentCategory.LLM_CLIENT,
            packageNames = listOf("xyz.chatboxapp.chatbox"),
            githubRepo = "chatboxai/chatbox",
            protocols = listOf("OpenAI", "Responses", "Anthropic"),
            supportsMcp = false,
            supportsQr = true,
            accentHex = 0xFFE8A444,
            iconRes = R.drawable.ic_agent_chatbox,
        ),
        MobileAgentSpec(
            id = "botdrop",
            name = "BotDrop / OpenClaw",
            shortCode = "OC",
            subtitleZh = "免手敲 Termux 的 OpenClaw 自主 Agent · openclaw.json 与 onboard 命令",
            subtitleEn = "GUI host for OpenClaw autonomous agent · openclaw.json",
            category = MobileAgentCategory.CODING_AGENT,
            packageNames = listOf("app.botdrop"),
            githubRepo = "zhixianio/botdrop-android",
            protocols = listOf("OpenAI", "Anthropic"),
            supportsMcp = false,
            supportsQr = false,
            accentHex = 0xFFD6453A,
            iconRes = R.drawable.ic_agent_botdrop,
        ),
        MobileAgentSpec(
            id = "termux",
            name = "Termux CLI",
            shortCode = "TX",
            subtitleZh = "Claude Code / Codex / OpenCode / Gemini CLI / Pi / DSH CLI",
            subtitleEn = "Claude Code, Codex, OpenCode, Gemini CLI, Pi, DSH CLI",
            category = MobileAgentCategory.CLI_ENV,
            packageNames = listOf("com.termux"),
            githubRepo = "termux/termux-app",
            protocols = listOf("OpenAI", "Responses", "Anthropic", "Gemini", "MCP"),
            supportsMcp = true,
            supportsQr = false,
            accentHex = 0xFF18181B,
            iconRes = R.drawable.ic_agent_termux,
        ),
        MobileAgentSpec(
            id = "custom",
            name = "Custom Agent",
            shortCode = "AI",
            subtitleZh = "Open-AutoGLM / ChatterUI / Orca / T3 Code 等任意兼容客户端",
            subtitleEn = "Open-AutoGLM, ChatterUI, Orca, T3 Code, or any compatible app",
            category = MobileAgentCategory.CUSTOM,
            packageNames = emptyList(),
            githubRepo = "",
            protocols = listOf("OpenAI", "Responses", "Anthropic", "Gemini", "Ollama", "MCP"),
            supportsMcp = true,
            supportsQr = true,
            accentHex = 0xFF6366F1,
            iconRes = 0,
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

    fun loadInstalledAppIcon(context: Context, packageName: String?): Drawable? {
        if (packageName.isNullOrBlank()) return null
        return runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    fun launchApp(context: Context, packageName: String): Boolean =
        runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)

    fun openDeepLink(context: Context, uri: String): Boolean =
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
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
