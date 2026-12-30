package com.magpie.mobile.agents

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.components.saveQrCodeToGallery
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

enum class AutoConnectMode(val badge: String, val ctaLabel: String) {
    DEEPLINK_WRITE("深链直导", "一键直写 Chatbox"),
    RUN_COMMAND_OR_SAF("自动写入", "一键写入配置"),
    SAF_DIRECT_WRITE("SAF 直写", "一键写入配置"),
    SMART_SHARE_IMPORT("一键导入", "一键同步导入"),
    DEEPLINK_HANDOFF("快速直达", "复制并打开"),
    CLIPBOARD_SYNC("一键复制", "一键复制配置"),
}

data class AutoConnectOutcome(
    val ok: Boolean,
    val headline: String,
    val detail: String,
    val needsSafGrant: Boolean = false,
    val safInitialUri: Uri? = null,
    val safHint: String = "",
)

/**
 * One-tap automated agent connector modeled on desktop Magpie's zero-manual-typing connect flow:
 * - Chatbox: fires authentic `chatbox://provider/import?config=...` deep link
 * - BotDrop / OpenClaw: executes `app.botdrop.RUN_COMMAND` or directly merges `~/.openclaw/openclaw.json` via SAF
 * - Termux CLI: calls Magpie `/v1/magpie/agent-config` and writes files via `com.termux.RUN_COMMAND` or SAF
 * - dsh-Go: directly merges `dsh-magpie-connect` into `cordis.patch.yml` via persisted `DshDocumentsProvider` SAF grant
 * - RikkaHub & Kelivo: atomically prepares dedicated key, copies `ai-provider:v1` payload, saves QR to gallery, and launches the app
 * - Cherry Studio: ensures dedicated key, copies gateway endpoint + launches `cherrystudio://`
 */
object MobileAgentAutoConnector {

    fun modeFor(agentId: String): AutoConnectMode = when (agentId) {
        "chatbox" -> AutoConnectMode.DEEPLINK_WRITE
        "botdrop", "termux" -> AutoConnectMode.RUN_COMMAND_OR_SAF
        "dsh-go" -> AutoConnectMode.SAF_DIRECT_WRITE
        "rikkahub", "kelivo" -> AutoConnectMode.SMART_SHARE_IMPORT
        "cherrystudio" -> AutoConnectMode.DEEPLINK_HANDOFF
        else -> AutoConnectMode.CLIPBOARD_SYNC
    }

    fun supportsSafWrite(agentId: String): Boolean =
        agentId == "dsh-go" || agentId == "botdrop" || agentId == "termux"

    fun safAuthorityFor(agentId: String): String? = when (agentId) {
        "dsh-go" -> "io.github.ccch1mneyyy.dsh_app.documents"
        "botdrop" -> "app.botdrop.documents"
        "termux" -> "com.termux.documents"
        else -> null
    }

    fun safHintFor(agentId: String): String = when (agentId) {
        "dsh-go" -> "在系统文件选择器左侧菜单选择「dsh-go」目录（首次授权后永久免选，后续一键静默更新 cordis.patch.yml）"
        "botdrop" -> "在系统文件选择器左侧菜单选择「BotDrop」主目录（首次授权后永久免选，自动合并写入 .openclaw/openclaw.json）"
        "termux" -> "在系统文件选择器左侧菜单选择「Termux」主目录（首次授权后永久免选，自动写入对应 CLI 配置文件）"
        else -> ""
    }

    fun buildSafPickerIntent(agentId: String): Intent {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
            )
        }
        val authority = safAuthorityFor(agentId)
        if (authority != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val rootUri = DocumentsContract.buildRootUri(authority, "home")
                intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, rootUri)
            }
        }
        return intent
    }

    fun hasPersistedSafGrant(context: Context, prefsTreeUri: String): Boolean {
        if (prefsTreeUri.isBlank()) return false
        val target = runCatching { Uri.parse(prefsTreeUri) }.getOrNull() ?: return false
        return context.contentResolver.persistedUriPermissions.any { perm ->
            perm.uri == target && perm.isWritePermission
        }
    }

    fun persistSafGrant(context: Context, app: MagpieApplication, agentId: String, treeUri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        app.prefs.setAgentSafTreeUri(agentId, treeUri.toString())
    }

    /**
     * Ensures a dedicated caller key (`mobile-<agentId>`) exists for the target agent so every agent
     * appears distinctly in Magpie's Usage / Routing ledger without manual key creation.
     */
    suspend fun ensureCallerKey(app: MagpieApplication, agentId: String, displayName: String = agentId): String {
        val existing = app.prefs.agentCallerKeySecret(agentId)
        if (existing.isNotBlank()) return existing
        return runCatching {
            val (_, secret) = app.api.ensureCallerKeyForAgent(agentId, displayName)
            secret.ifBlank { "magpie" }
        }.getOrDefault("magpie")
    }

    /**
     * Main entry point for 1-tap automated wiring of any supported mobile Agent.
     */
    suspend fun oneTapConnect(
        context: Context,
        app: MagpieApplication,
        agent: DetectedMobileAgent,
        gatewayUrl: String,
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
        termuxSub: TermuxSubAgent = TermuxSubAgent.CLAUDE,
        selectedModel: String = "",
        exposedModels: List<String> = emptyList(),
        kelivoAllProtocols: Boolean = true,
    ): AutoConnectOutcome {
        val agentId = agent.spec.id
        val apiKey = ensureCallerKey(app, agentId, agent.spec.name)
        val model = selectedModel.ifBlank { exposedModels.firstOrNull().orEmpty() }

        val outcome = when (agentId) {
            "chatbox" -> connectChatbox(context, gatewayUrl, apiKey, model, protocol)
            "botdrop" -> connectBotDrop(context, app, gatewayUrl, apiKey, model, protocol, exposedModels)
            "termux" -> connectTermux(context, app, gatewayUrl, apiKey, model, termuxSub)
            "dsh-go" -> connectDshGo(context, app, gatewayUrl, apiKey)
            "rikkahub" -> connectRikkaHub(context, agent, gatewayUrl, apiKey, protocol)
            "kelivo" -> connectKelivo(context, agent, gatewayUrl, apiKey, protocol, kelivoAllProtocols)
            "cherrystudio" -> connectCherryStudio(context, agent, gatewayUrl, apiKey, protocol)
            else -> connectCustom(context, gatewayUrl, apiKey, model, protocol)
        }
        if (outcome.ok) {
            app.prefs.setAgentLastSyncedAt(agentId)
        }
        return outcome
    }

    /**
     * Silent background re-sync for SAF-bound static-config mobile agents (`botdrop`, `termux`)
     * invoked automatically when Magpie's exposed model catalog changes. Never launches activities,
     * shows pickers, or writes to the clipboard.
     */
    suspend fun silentResyncSafAgent(
        context: Context,
        app: MagpieApplication,
        agentId: String,
        gatewayUrl: String,
        selectedModel: String,
        exposedModels: List<String>,
        protocol: AgentProtocol = AgentProtocol.OPENAI_CHAT,
        termuxSub: TermuxSubAgent = TermuxSubAgent.CLAUDE,
    ): Boolean {
        val safUriStr = app.prefs.agentSafTreeUri(agentId)
        if (!hasPersistedSafGrant(context, safUriStr)) return false
        val treeUri = Uri.parse(safUriStr)
        val apiKey = ensureCallerKey(app, agentId, agentId)
        val model = selectedModel.ifBlank { exposedModels.firstOrNull().orEmpty() }

        val ok = when (agentId) {
            "botdrop" -> withContext(Dispatchers.IO) {
                runCatching {
                    val existing = readTextFromSafTree(context, treeUri, ".openclaw/openclaw.json").orEmpty()
                    val merged = MobileAgentConfigBuilder.mergeOpenClawJson(
                        existingJson = existing,
                        gatewayUrl = gatewayUrl,
                        apiKey = apiKey,
                        model = model,
                        protocol = protocol,
                        exposedModels = exposedModels,
                    )
                    writeTextToSafTree(context, treeUri, ".openclaw/openclaw.json", merged, "application/json")
                }.getOrDefault(false)
            }
            "termux" -> {
                val gatewayFiles: Map<String, String> = runCatching {
                    val resp = app.api.generateAgentConfig(termuxSub.id, gatewayUrl, apiKey, model)
                    resp.files.associate { it.path to it.content }
                }.getOrDefault(emptyMap())
                val targetFiles = MobileAgentConfigBuilder.buildTermuxAutoFiles(
                    sub = termuxSub,
                    gatewayUrl = gatewayUrl,
                    apiKey = apiKey,
                    model = model,
                    gatewayFiles = gatewayFiles,
                )
                withContext(Dispatchers.IO) {
                    var wroteAny = false
                    targetFiles.forEach { (rel, content) ->
                        val mime = if (rel.endsWith(".json")) "application/json" else "text/plain"
                        if (runCatching { writeTextToSafTree(context, treeUri, rel, content, mime) }.getOrDefault(false)) {
                            wroteAny = true
                        }
                    }
                    wroteAny
                }
            }
            else -> false
        }
        if (ok) {
            app.prefs.setAgentLastSyncedAt(agentId)
        }
        return ok
    }

    private fun connectChatbox(
        context: Context,
        gatewayUrl: String,
        apiKey: String,
        model: String,
        protocol: AgentProtocol,
    ): AutoConnectOutcome {
        val deepLink = MobileAgentConfigBuilder.buildChatboxDeepLink(gatewayUrl, apiKey, model, protocol)
        val opened = MobileAgentCatalog.openDeepLink(context, deepLink)
        if (opened) {
            return AutoConnectOutcome(
                ok = true,
                headline = "已直写配置到 Chatbox",
                detail = "已通过 chatbox://provider/import 自动写入 Magpie 网关、专属密钥与模型。",
            )
        }
        val json = MobileAgentConfigBuilder.buildChatboxImportJson(gatewayUrl, apiKey, model, protocol)
        copyToClipboard(context, "Chatbox Import JSON", json, "未检测到 Chatbox，已复制导入 JSON")
        return AutoConnectOutcome(
            ok = false,
            headline = "未检测到 Chatbox 客户端",
            detail = "已自动复制标准 Chatbox 导入 JSON，安装 Chatbox 后再次点一键直写即可自动导入。",
        )
    }

    private suspend fun connectBotDrop(
        context: Context,
        app: MagpieApplication,
        gatewayUrl: String,
        apiKey: String,
        model: String,
        protocol: AgentProtocol,
        exposedModels: List<String>,
    ): AutoConnectOutcome {
        val safUriStr = app.prefs.agentSafTreeUri("botdrop")
        if (hasPersistedSafGrant(context, safUriStr)) {
            val treeUri = Uri.parse(safUriStr)
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val existing = readTextFromSafTree(context, treeUri, ".openclaw/openclaw.json").orEmpty()
                    val merged = MobileAgentConfigBuilder.mergeOpenClawJson(
                        existingJson = existing,
                        gatewayUrl = gatewayUrl,
                        apiKey = apiKey,
                        model = model,
                        protocol = protocol,
                        exposedModels = exposedModels,
                    )
                    writeTextToSafTree(context, treeUri, ".openclaw/openclaw.json", merged, "application/json")
                }.getOrDefault(false)
            }
            if (written) {
                return AutoConnectOutcome(
                    ok = true,
                    headline = "已直接写入 ~/.openclaw/openclaw.json",
                    detail = "已合并更新 Magpie 网关与 ${exposedModels.size.coerceAtLeast(1)} 个模型配置，在 BotDrop 中即可直接使用。",
                )
            }
        }

        // Try official BotDrop RunCommandService (`app.botdrop.RUN_COMMAND`)
        val mergedJson = MobileAgentConfigBuilder.mergeOpenClawJson(
            existingJson = "",
            gatewayUrl = gatewayUrl,
            apiKey = apiKey,
            model = model,
            protocol = protocol,
            exposedModels = exposedModels,
        )
        val script = MobileAgentConfigBuilder.buildPosixFilesWriteScript(
            mapOf(".openclaw/openclaw.json" to mergedJson),
        )
        val sent = tryRunTermuxStyleCommand(
            context = context,
            pkg = "app.botdrop",
            action = "app.botdrop.RUN_COMMAND",
            serviceClass = "com.termux.app.RunCommandService",
            script = script,
        )
        if (sent) {
            return AutoConnectOutcome(
                ok = true,
                headline = "已发送自动写入指令到 BotDrop",
                detail = "已通过 app.botdrop.RUN_COMMAND 写入 ~/.openclaw/openclaw.json（如未开启外部调用，也可下方授权 SAF 目录直写）。",
            )
        }

        return AutoConnectOutcome(
            ok = false,
            headline = "需要一次目录授权以自动写入",
            detail = "授权 BotDrop 主目录后，Magpie 将直接合并写入 ~/.openclaw/openclaw.json，后续永久一键静默同步。",
            needsSafGrant = true,
            safHint = safHintFor("botdrop"),
        )
    }

    private suspend fun connectTermux(
        context: Context,
        app: MagpieApplication,
        gatewayUrl: String,
        apiKey: String,
        model: String,
        sub: TermuxSubAgent,
    ): AutoConnectOutcome {
        // Ask Magpie Go backend for authentic agent config files when supported
        val gatewayFiles: Map<String, String> = runCatching {
            val resp = app.api.generateAgentConfig(sub.id, gatewayUrl, apiKey, model)
            resp.files.associate { it.path to it.content }
        }.getOrDefault(emptyMap())

        val targetFiles = MobileAgentConfigBuilder.buildTermuxAutoFiles(
            sub = sub,
            gatewayUrl = gatewayUrl,
            apiKey = apiKey,
            model = model,
            gatewayFiles = gatewayFiles,
        )

        // 1. Prefer persisted SAF direct write if already granted (deterministic, immediate result)
        val safUriStr = app.prefs.agentSafTreeUri("termux")
        if (hasPersistedSafGrant(context, safUriStr)) {
            val treeUri = Uri.parse(safUriStr)
            val writtenPaths = withContext(Dispatchers.IO) {
                val okList = mutableListOf<String>()
                targetFiles.forEach { (rel, content) ->
                    val mime = if (rel.endsWith(".json")) "application/json" else "text/plain"
                    if (runCatching { writeTextToSafTree(context, treeUri, rel, content, mime) }.getOrDefault(false)) {
                        okList += "~/$rel"
                    }
                }
                okList
            }
            if (writtenPaths.isNotEmpty()) {
                return AutoConnectOutcome(
                    ok = true,
                    headline = "已自动写入 ${sub.label} 配置",
                    detail = "已直接写入 Termux：${writtenPaths.joinToString("、")}",
                )
            }
        }

        // 2. Try official Termux RunCommandService (`com.termux.RUN_COMMAND`)
        val script = MobileAgentConfigBuilder.buildPosixFilesWriteScript(targetFiles)
        val sent = tryRunTermuxStyleCommand(
            context = context,
            pkg = "com.termux",
            action = "com.termux.RUN_COMMAND",
            serviceClass = "com.termux.app.RunCommandService",
            script = script,
        )
        if (sent) {
            return AutoConnectOutcome(
                ok = true,
                headline = "已下发自动写入到 Termux",
                detail = "已通过 com.termux.RUN_COMMAND 写入 ${targetFiles.keys.joinToString("、") { "~/$it" }}（需 Termux 开启 allow-external-apps=true，或点下方 SAF 目录直写）。",
            )
        }

        return AutoConnectOutcome(
            ok = false,
            headline = "授权 Termux 目录以一键直写",
            detail = "授权一次 Termux 主目录后，Magpie 将直接写入 ${sub.label} 配置文件，无需手敲任何命令。",
            needsSafGrant = true,
            safHint = safHintFor("termux"),
        )
    }

    private suspend fun connectDshGo(
        context: Context,
        app: MagpieApplication,
        gatewayUrl: String,
        apiKey: String,
    ): AutoConnectOutcome {
        val safUriStr = app.prefs.agentSafTreeUri("dsh-go")
        if (hasPersistedSafGrant(context, safUriStr)) {
            val treeUri = Uri.parse(safUriStr)
            val written = withContext(Dispatchers.IO) {
                runCatching {
                    val existing = readTextFromSafTree(context, treeUri, "cordis.patch.yml").orEmpty()
                    val merged = MobileAgentConfigBuilder.mergeCordisPatchYaml(existing, gatewayUrl, apiKey)
                    writeTextToSafTree(context, treeUri, "cordis.patch.yml", merged, "text/plain")
                }.getOrDefault(false)
            }
            if (written) {
                return AutoConnectOutcome(
                    ok = true,
                    headline = "已直写 dsh-go cordis.patch.yml",
                    detail = "已自动合并写入 dsh-magpie-connect 网关与专属密钥（不覆盖你的其他插件配置）。",
                )
            }
        }

        return AutoConnectOutcome(
            ok = false,
            headline = "授权 dsh-go 文件目录以全自动写入",
            detail = "dsh-go 原生提供 SAF 文件通道（DshDocumentsProvider）。授权一次后即可一键自动合并写入 cordis.patch.yml。",
            needsSafGrant = true,
            safHint = safHintFor("dsh-go"),
        )
    }

    private suspend fun connectRikkaHub(
        context: Context,
        agent: DetectedMobileAgent,
        gatewayUrl: String,
        apiKey: String,
        protocol: AgentProtocol,
    ): AutoConnectOutcome {
        val payload = MobileAgentConfigBuilder.buildRikkaHubSharePayload(gatewayUrl, apiKey, protocol)
        copyToClipboard(context, "RikkaHub ai-provider:v1", payload, "")
        val savedGallery = withContext(Dispatchers.IO) {
            saveQrCodeToGallery(context, payload, "Magpie_RikkaHub_${protocol.id}")
        }
        val launched = agent.installedPackage?.let { MobileAgentCatalog.launchApp(context, it) } == true
        return AutoConnectOutcome(
            ok = true,
            headline = if (launched) "已准备导入码并打开 RikkaHub" else "已生成 RikkaHub 导入码",
            detail = buildString {
                append("已自动写入剪贴板（ai-provider:v1）")
                if (savedGallery) append("并保存导入二维码到相册 Pictures/Magpie")
                append("；在 RikkaHub「服务商 → 导入」直接粘贴或从相册选中即可，无需手填。")
            },
        )
    }

    private suspend fun connectKelivo(
        context: Context,
        agent: DetectedMobileAgent,
        gatewayUrl: String,
        apiKey: String,
        protocol: AgentProtocol,
        allProtocols: Boolean,
    ): AutoConnectOutcome {
        val payload = if (allProtocols) {
            MobileAgentConfigBuilder.buildKelivoAllProtocolsSharePayload(gatewayUrl, apiKey)
        } else {
            MobileAgentConfigBuilder.buildRikkaHubSharePayload(gatewayUrl, apiKey, protocol)
        }
        copyToClipboard(context, "Kelivo ai-provider:v1", payload, "")
        val singleQrPayload = MobileAgentConfigBuilder.buildRikkaHubSharePayload(gatewayUrl, apiKey, protocol)
        val savedGallery = withContext(Dispatchers.IO) {
            saveQrCodeToGallery(context, singleQrPayload, "Magpie_Kelivo_${protocol.id}")
        }
        val launched = agent.installedPackage?.let { MobileAgentCatalog.launchApp(context, it) } == true
        return AutoConnectOutcome(
            ok = true,
            headline = if (launched) "已准备全协议导入并打开 Kelivo" else "已生成 Kelivo 导入包",
            detail = buildString {
                append(if (allProtocols) "已复制 OpenAI+Claude+Gemini 三协议合并导入串" else "已复制 ai-provider:v1 导入串")
                if (savedGallery) append("（同时保存二维码到相册）")
                append("；在 Kelivo「服务商 → 导入 → 从文本/剪贴板」一步导入全部协议。")
            },
        )
    }

    private fun connectCherryStudio(
        context: Context,
        agent: DetectedMobileAgent,
        gatewayUrl: String,
        apiKey: String,
        protocol: AgentProtocol,
    ): AutoConnectOutcome {
        val base = gatewayUrl.trimEnd('/')
        val host = when (protocol) {
            AgentProtocol.GEMINI -> "$base/v1beta"
            AgentProtocol.OPENAI_RESPONSES -> "$base/v1"
            else -> base
        }
        copyToClipboard(context, "Cherry Studio Magpie Key", apiKey, "")
        val opened = MobileAgentCatalog.openDeepLink(context, "cherrystudio://") ||
            (agent.installedPackage?.let { MobileAgentCatalog.launchApp(context, it) } == true)
        return AutoConnectOutcome(
            ok = true,
            headline = if (opened) "已复制密钥并拉起 Cherry Studio" else "已复制 Cherry Studio 专属密钥",
            detail = "专属密钥已入剪贴板；地址填 $host 后点「管理」即可自动拉取全部 Magpie 模型。",
        )
    }

    private fun connectCustom(
        context: Context,
        gatewayUrl: String,
        apiKey: String,
        model: String,
        protocol: AgentProtocol,
    ): AutoConnectOutcome {
        val snippet = MobileAgentConfigBuilder.buildSnippets("custom", gatewayUrl, apiKey, model, protocol = protocol)
            .firstOrNull()?.content.orEmpty()
        copyToClipboard(context, "Magpie Gateway Config", snippet, "")
        return AutoConnectOutcome(
            ok = true,
            headline = "已复制全协议网关配置",
            detail = "已包含专属密钥与 OpenAI / Anthropic / Gemini / Ollama 全协议地址。",
        )
    }

    private fun tryRunTermuxStyleCommand(
        context: Context,
        pkg: String,
        action: String,
        serviceClass: String,
        script: String,
    ): Boolean = runCatching {
        val intent = Intent(action).apply {
            setClassName(pkg, serviceClass)
            putExtra("com.termux.RUN_COMMAND_PATH", "/data/data/$pkg/files/usr/bin/sh")
            putExtra("com.termux.RUN_COMMAND_ARGUMENTS", arrayOf("-c", script))
            putExtra("com.termux.RUN_COMMAND_WORKDIR", "/data/data/$pkg/files/home")
            putExtra("com.termux.RUN_COMMAND_BACKGROUND", true)
        }
        context.startService(intent) != null
    }.getOrDefault(false)

    // ---- Android SAF (`DocumentsContract`) direct file read & write ----

    private fun findChildDocument(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        displayName: String,
    ): Pair<String, String>? {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val id = cursor.getString(0) ?: continue
                val name = cursor.getString(1) ?: continue
                val mime = cursor.getString(2) ?: ""
                if (name == displayName) return id to mime
            }
        }
        return null
    }

    private fun readTextFromSafTree(context: Context, treeUri: Uri, relativePath: String): String? {
        val parts = relativePath.trim().trimStart('/').split('/').filter { it.isNotBlank() }
        if (parts.isEmpty()) return null
        var currentId = DocumentsContract.getTreeDocumentId(treeUri)
        for (i in 0 until parts.lastIndex) {
            val found = findChildDocument(context, treeUri, currentId, parts[i]) ?: return null
            currentId = found.first
        }
        val fileEntry = findChildDocument(context, treeUri, currentId, parts.last()) ?: return null
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, fileEntry.first)
        return context.contentResolver.openInputStream(docUri)?.use { stream ->
            stream.readBytes().toString(StandardCharsets.UTF_8)
        }
    }

    private fun writeTextToSafTree(
        context: Context,
        treeUri: Uri,
        relativePath: String,
        content: String,
        mimeType: String,
    ): Boolean {
        val parts = relativePath.trim().trimStart('/').split('/').filter { it.isNotBlank() }
        if (parts.isEmpty()) return false
        var currentId = DocumentsContract.getTreeDocumentId(treeUri)
        for (i in 0 until parts.lastIndex) {
            val segment = parts[i]
            val existing = findChildDocument(context, treeUri, currentId, segment)
            currentId = if (existing != null) {
                existing.first
            } else {
                val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentId)
                val created = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    segment,
                ) ?: return false
                DocumentsContract.getDocumentId(created)
            }
        }
        val fileName = parts.last()
        val existingFile = findChildDocument(context, treeUri, currentId, fileName)
        val targetDocUri = if (existingFile != null) {
            DocumentsContract.buildDocumentUriUsingTree(treeUri, existingFile.first)
        } else {
            val parentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, currentId)
            DocumentsContract.createDocument(context.contentResolver, parentUri, mimeType, fileName) ?: return false
        }
        context.contentResolver.openOutputStream(targetDocUri, "wt")?.use { out ->
            out.write(content.toByteArray(StandardCharsets.UTF_8))
            out.flush()
        } ?: return false
        return true
    }
}
