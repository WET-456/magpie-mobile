package com.magpie.mobile.ui.auth

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginSignInPrompt
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.data.SignInState
import com.magpie.mobile.plugins.PluginMarket
import com.magpie.mobile.ui.components.MagpieActionButton
import com.magpie.mobile.ui.components.MagpieBottomSheet
import com.magpie.mobile.ui.components.MagpieLogoTile
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.copyToClipboard
import com.magpie.mobile.ui.icons.MagpieIconResolver
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface SignInTarget {
    data class Builtin(val id: String, val name: String) : SignInTarget
    data class Plugin(val sub: PluginSubItem) : SignInTarget
    data class PluginGroup(
        val entry: PluginEntryItem,
        val listing: PluginListingItem? = null,
        val initialSubs: List<PluginSubItem> = emptyList(),
    ) : SignInTarget
}

/**
 * Unified sign-in sheet for both built-in pure-Go OAuth subscriptions and
 * community reverse-proxy plugins:
 * - Automatically warms up Bun and resolves real OpenCode `pid` & `methods` from `/api/providers`
 *   when opened right after installing a plugin (preventing display-name vs `pid` mismatches).
 * - Supports multi-subscription plugins (Qoder / Qoder CN / QwenWork, WorkBuddy / WorkBuddy AI),
 *   multi-method selection, interactive prompt Q&A, keyless 1-tap public auth (OpenCode Zen Free),
 *   Device Code, OAuth polling, and YunX-style Desktop-UA built-in Auth Browser.
 */
@Composable
fun UnifiedSignInSheet(
    app: MagpieApplication,
    target: SignInTarget,
    onDone: () -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val desktopBrowserBrand by app.prefs.desktopBrowserBrand.collectAsState()
    val activeCdpSession by app.browserBridge.activeSession.collectAsState()

    var availableSubs by remember(target) {
        mutableStateOf(
            when (target) {
                is SignInTarget.Builtin -> emptyList()
                is SignInTarget.Plugin -> listOf(target.sub)
                is SignInTarget.PluginGroup -> target.initialSubs
            }
        )
    }
    var chosenSub by remember(target) {
        mutableStateOf<PluginSubItem?>(
            when (target) {
                is SignInTarget.Builtin -> null
                is SignInTarget.Plugin -> target.sub
                is SignInTarget.PluginGroup -> target.initialSubs.singleOrNull()
            }
        )
    }

    val displayName = when (target) {
        is SignInTarget.Builtin -> target.name
        is SignInTarget.Plugin -> (chosenSub ?: target.sub).let { it.name.ifBlank { it.pid } }
        is SignInTarget.PluginGroup -> chosenSub?.let { it.name.ifBlank { it.pid } }
            ?: PluginMarket.shownName(target.entry, target.listing)
    }
    val targetIcon = when (target) {
        is SignInTarget.Builtin -> MagpieIconResolver.builtinSubscriptionIcon(target.id)
        is SignInTarget.Plugin -> (chosenSub ?: target.sub).icon
        is SignInTarget.PluginGroup -> chosenSub?.icon?.takeIf { it.isNotBlank() && it != "generic" }
            ?: target.entry.icon.ifBlank { target.listing?.let { PluginMarket.iconOf(it) }.orEmpty() }
    }

    var warmingUp by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var signInState by remember { mutableStateOf<SignInState?>(null) }

    // Plugin multi-step state
    var pickedMethod by remember { mutableIntStateOf(-1) }
    var promptInputs by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var activePrompt by remember { mutableStateOf<PluginSignInPrompt?>(null) }
    var promptValue by remember { mutableStateOf("") }
    var askKeyMode by remember { mutableStateOf(false) }
    var keyOrCookieInput by remember { mutableStateOf("") }
    var callbackInput by remember { mutableStateOf("") }

    // Track B (App-driven) built-in browser state; never overlaps Track A (Plugin-driven CDP)
    var browserUrl by remember { mutableStateOf<String?>(null) }
    var browserCapturesCredential by remember { mutableStateOf(false) }
    var fastPollTick by remember { mutableIntStateOf(0) }
    var customBrowserInput by remember { mutableStateOf("") }
    var submittingCredential by remember { mutableStateOf(false) }

    LaunchedEffect(activeCdpSession?.sessionId) {
        if (activeCdpSession != null) {
            browserUrl = null
        }
    }

    val webLoginProfile = remember(chosenSub, activePrompt, signInState?.url, signInState?.instructions) {
        val sub = chosenSub
        if (sub != null) {
            PluginWebLoginCatalog.find(
                pid = sub.pid,
                spec = sub.owningSpec,
                keysUrl = sub.keysUrl,
                hintText = "${sub.name} ${activePrompt?.message.orEmpty()} ${signInState?.instructions.orEmpty()}",
                signInUrl = signInState?.url.orEmpty(),
            )
        } else null
    }
    LaunchedEffect(webLoginProfile?.loginUrl) {
        val defaultUrl = webLoginProfile?.loginUrl.orEmpty()
        if (customBrowserInput.isBlank() && defaultUrl.isNotBlank()) {
            customBrowserInput = defaultUrl
        }
    }

    fun launchBuiltin(id: String) {
        scope.launch {
            busy = true
            errorMsg = null
            safeSuspendCatching { app.api.startSignIn(id) }
                .onSuccess { st -> signInState = st }
                .onFailure { errorMsg = it.message ?: "发起登录失败" }
            busy = false
        }
    }

    suspend fun advancePluginMethodSuspend(sub: PluginSubItem, methodIdx: Int, inputs: Map<String, String>) {
        val label = sub.name.ifBlank { sub.pid }
        busy = true
        errorMsg = null
        activePrompt = null
        askKeyMode = false
        val methodMeta = sub.methods.getOrNull(methodIdx)
        safeSuspendCatching {
            app.api.promptPluginSignIn(sub.pid, methodIdx, inputs)
        }.onSuccess { resp ->
            if (resp.error.isNotBlank()) {
                errorMsg = resp.error
            } else if (resp.prompt != null) {
                promptInputs = resp.inputs
                val prompt = resp.prompt
                if (prompt.type == "select" && prompt.options.isNotEmpty()) {
                    val mobileOpts = MobileSignInFilter.filterPromptOptions(prompt.options)
                    if (mobileOpts.isEmpty()) {
                        errorMsg = "该登录分支仅支持读取桌面客户端或本地浏览器登录态，手机端无法使用，请返回选择其他方式（如网页登录或 API Key）。"
                    } else {
                        activePrompt = prompt.copy(options = mobileOpts)
                        promptValue = ""
                    }
                } else {
                    activePrompt = prompt
                    promptValue = ""
                }
            } else if (methodMeta?.type.equals("api", ignoreCase = true)) {
                promptInputs = resp.inputs
                if (methodMeta?.keyless == true || methodMeta?.keyAsked == true) {
                    safeSuspendCatching { app.api.startPluginSignIn(sub.pid, methodIdx, resp.inputs, "") }
                        .onSuccess {
                            Toast.makeText(context, "已登录 $label", Toast.LENGTH_SHORT).show()
                            onDone()
                        }
                        .onFailure { errorMsg = it.message ?: "提交登录失败" }
                } else {
                    askKeyMode = true
                }
            } else {
                promptInputs = resp.inputs
                safeSuspendCatching { app.api.startPluginSignIn(sub.pid, methodIdx, resp.inputs) }
                    .onSuccess { st ->
                        signInState = st
                        if (st.state == "done") {
                            Toast.makeText(context, "已登录 $label", Toast.LENGTH_SHORT).show()
                            onDone()
                        }
                    }
                    .onFailure { errorMsg = it.message ?: "发起插件登录失败" }
            }
        }.onFailure {
            errorMsg = it.message ?: "无法读取登录步骤"
        }
        busy = false
    }

    fun advancePluginMethod(sub: PluginSubItem, methodIdx: Int, inputs: Map<String, String>) {
        scope.launch { advancePluginMethodSuspend(sub, methodIdx, inputs) }
    }

    suspend fun beginSubFlow(sub: PluginSubItem) {
        chosenSub = sub
        pickedMethod = -1
        promptInputs = emptyMap()
        activePrompt = null
        askKeyMode = false
        signInState = null
        errorMsg = null
        val mobileMethods = MobileSignInFilter.filterMethods(sub.methods)
        if (mobileMethods.isEmpty()) {
            errorMsg = if (sub.methods.isEmpty()) {
                "该插件没有提供可用的登录方式（可能无需登录或尚未加载完成）"
            } else {
                "该插件目前仅支持读取电脑桌面客户端或本地浏览器登录态，手机端无法提供对应环境。"
            }
            return
        }
        if (mobileMethods.size == 1) {
            pickedMethod = mobileMethods[0].originalIndex
            advancePluginMethodSuspend(sub, mobileMethods[0].originalIndex, emptyMap())
        }
    }

    // Auto-start & warm-up resolution
    LaunchedEffect(target) {
        when (target) {
            is SignInTarget.Builtin -> launchBuiltin(target.id)
            is SignInTarget.Plugin -> {
                var sub = target.sub
                if (sub.methods.isEmpty() || sub.pid.isBlank()) {
                    warmingUp = true
                    for (attempt in 0 until 8) {
                        safeSuspendCatching { app.api.getPlugins() }
                        val fresh = safeSuspendCatching { app.api.getProviders().plugins }.getOrDefault(emptyList())
                        val matched = fresh.firstOrNull {
                            (sub.pid.isNotBlank() && it.pid.equals(sub.pid, ignoreCase = true)) ||
                                (sub.name.isNotBlank() && it.name.equals(sub.name, ignoreCase = true)) ||
                                (sub.owningSpec.isNotBlank() && PluginMarket.samePluginSpec(it.owningSpec, sub.owningSpec))
                        }
                        if (matched != null && matched.methods.isNotEmpty()) {
                            sub = matched
                            availableSubs = listOf(matched)
                            break
                        }
                        delay(1000)
                    }
                    warmingUp = false
                }
                beginSubFlow(sub)
            }
            is SignInTarget.PluginGroup -> {
                var subs = target.initialSubs.filter { it.pid.isNotBlank() && it.methods.isNotEmpty() }
                if (subs.isEmpty()) {
                    warmingUp = true
                    var latestErr = ""
                    for (attempt in 0 until 10) {
                        val plResp = safeSuspendCatching { app.api.getPlugins() }.getOrNull()
                        val liveEntry = plResp?.plugins?.firstOrNull {
                            it.spec == target.entry.spec || PluginMarket.samePluginSpec(it.spec, target.entry.spec)
                        } ?: target.entry
                        if (liveEntry.error.isNotBlank()) latestErr = liveEntry.error
                        val provResp = safeSuspendCatching { app.api.getProviders() }.getOrNull()
                        val found = PluginMarket.subsOf(liveEntry, target.listing, provResp?.plugins.orEmpty())
                            .filter { it.pid.isNotBlank() }
                        if (found.isNotEmpty()) {
                            subs = found
                            break
                        }
                        if (liveEntry.named && attempt >= 2) break
                        delay(1000)
                    }
                    warmingUp = false
                    if (subs.isEmpty()) {
                        errorMsg = latestErr.ifBlank { "插件未注册可登录的订阅服务，请稍后刷新重试。" }
                        return@LaunchedEffect
                    }
                }
                availableSubs = subs
                if (subs.size == 1) {
                    beginSubFlow(subs[0])
                } else {
                    chosenSub = null
                }
            }
        }
    }

    // Poll OAuth / device-code session (faster while in-app Desktop-UA browser or CDP session is open)
    LaunchedEffect(signInState?.id, signInState?.state, browserUrl, activeCdpSession?.sessionId, fastPollTick) {
        val st = signInState ?: return@LaunchedEffect
        if (st.id.isBlank() || st.state == "done" || st.state == "failed" || st.state == "canceled") return@LaunchedEffect
        var burstLeft = if (fastPollTick > 0) 15 else 0
        while (true) {
            val waitMs = when {
                burstLeft > 0 -> {
                    burstLeft--
                    450L
                }
                browserUrl != null || activeCdpSession != null -> 1_200L
                else -> 2_000L
            }
            delay(waitMs)
            val polled = safeSuspendCatching { app.api.pollSignIn(st.id) }.getOrNull() ?: continue
            signInState = polled
            if (polled.state == "done") {
                Toast.makeText(context, "登录成功：${polled.user.ifBlank { displayName }}", Toast.LENGTH_SHORT).show()
                browserUrl = null
                activeCdpSession?.let { app.browserBridge.notifyUserClosed(it.sessionId) }
                onDone()
                break
            }
            if (polled.state == "failed" || polled.state == "canceled") {
                // While Track B credential capture browser is open & retrying one-shot pasteCode sessions, let the retry flow handle it.
                if (submittingCredential || (browserUrl != null && browserCapturesCredential)) {
                    break
                }
                if (polled.error.isNotBlank()) errorMsg = polled.error
                break
            }
        }
    }

    MagpieBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MagpieLogoTile(
                    icon = targetIcon,
                    size = 42.dp,
                    container = c.card2,
                    monogram = displayName.take(2),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "登录 $displayName",
                        color = c.fg,
                        fontSize = 18.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (availableSubs.size > 1 && chosenSub != null) {
                        Text(
                            text = "点击切换其他订阅服务",
                            color = c.accent,
                            fontSize = 12.sp,
                            modifier = Modifier.clickable {
                                chosenSub = null
                                pickedMethod = -1
                                activePrompt = null
                                askKeyMode = false
                                signInState = null
                                errorMsg = null
                            },
                        )
                    }
                }
            }

            chosenSub?.takeIf { it.risk }?.let { risky ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.amberSoft)
                        .padding(12.dp),
                ) {
                    Text(
                        text = risky.riskNote.ifBlank { "提示：该平台可能限制第三方客户端调用，建议合理控制调用频率。" },
                        color = c.amber,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                    )
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(c.redSoft)
                        .padding(12.dp),
                ) {
                    Text(errorMsg.orEmpty(), color = c.red, fontSize = 12.5.sp)
                }
            }

            if (warmingUp || (busy && signInState == null && activePrompt == null && !askKeyMode)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = if (warmingUp) "正在唤醒插件并读取登录配置…" else "正在准备登录流程…",
                        color = c.muted,
                        fontSize = 13.5.sp,
                    )
                }
            }

            // Step 0: Multi-subscription chooser (e.g., Qoder / Qoder CN / QwenWork, WorkBuddy / WorkBuddy AI)
            if (!warmingUp && chosenSub == null && availableSubs.size > 1) {
                Text("选择要登录的订阅服务", color = c.muted, fontSize = 13.sp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableSubs.forEach { sub ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.card2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(enabled = !busy) {
                                    scope.launch { beginSubFlow(sub) }
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                MagpieLogoTile(
                                    icon = sub.icon,
                                    size = 36.dp,
                                    container = c.card,
                                    monogram = sub.name.ifBlank { sub.pid }.take(2),
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sub.name.ifBlank { sub.pid },
                                        color = c.fg,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = if (sub.models > 0) "${sub.models} 个模型 · ${sub.pid}" else sub.pid,
                                        color = c.muted,
                                        fontSize = 11.5.sp,
                                        fontFamily = MagpieMono,
                                    )
                                }
                                if (sub.signedIn) {
                                    PillBadge("已登录", bg = c.greenSoft, fg = c.green)
                                    Spacer(Modifier.width(6.dp))
                                }
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = c.faint, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            val activeSub = chosenSub

            // Step 1: Multi-method chooser for the selected subscription (desktop-only local client/browser readers filtered out!)
            val mobileMethods = remember(activeSub?.pid, activeSub?.methods) {
                activeSub?.let { MobileSignInFilter.filterMethods(it.methods) }.orEmpty()
            }
            if (activeSub != null && pickedMethod < 0 && mobileMethods.size > 1) {
                Text("选择登录方式", color = c.muted, fontSize = 13.sp)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    mobileMethods.forEach { (origIdx, method) ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.card2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    pickedMethod = origIdx
                                    advancePluginMethod(activeSub, origIdx, emptyMap())
                                },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = method.label.ifBlank { if (method.type == "api") "密钥 / Cookie 登录" else "网页 OAuth 登录" },
                                        color = c.fg,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = when {
                                            method.keyless -> "免填密钥 · 一键启用公共或内置凭证"
                                            method.type == "api" -> "支持内置桌面 UA 浏览器登录获取或直接粘贴"
                                            else -> "支持内置桌面 UA 浏览器与系统浏览器登录"
                                        },
                                        color = c.muted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Interactive plugin prompt question
            if (activeSub != null && activePrompt != null) {
                val p = activePrompt!!
                Text(p.message.ifBlank { p.key }, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                if (p.type == "select" && p.options.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.options.forEach { opt ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = c.card2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(enabled = !busy) {
                                        scope.launch {
                                            busy = true
                                            runCatching {
                                                app.api.promptPluginSignIn(activeSub.pid, pickedMethod, promptInputs, p.key, opt.value)
                                            }.onSuccess { r ->
                                                if (r.error.isNotBlank()) errorMsg = r.error
                                                else advancePluginMethodSuspend(activeSub, pickedMethod, r.inputs)
                                            }.onFailure { errorMsg = it.message }
                                            busy = false
                                        }
                                    },
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(opt.label.ifBlank { opt.value }, color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                    if (opt.hint.isNotBlank()) {
                                        Text(opt.hint, color = c.muted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = promptValue,
                        onValueChange = { promptValue = it },
                        placeholder = { Text(p.placeholder.ifBlank { "输入内容或使用桌面浏览器自动获取…" }, fontSize = 13.sp) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (PluginWebLoginCatalog.looksLikeWebCredentialPrompt(p.key, p.message) || webLoginProfile != null) {
                        if (webLoginProfile == null) {
                            OutlinedTextField(
                                value = customBrowserInput,
                                onValueChange = { customBrowserInput = it },
                                placeholder = { Text("输入登录网址以使用内置浏览器提取", fontSize = 12.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        MagpieActionButton(
                            label = "使用内置 ${desktopBrowserBrand.label} 浏览器登录（自动 / 手动获取）",
                            icon = Icons.Outlined.DesktopWindows,
                            enabled = !busy && (customBrowserInput.isNotBlank() || webLoginProfile != null),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val raw = webLoginProfile?.loginUrl?.ifBlank { customBrowserInput.trim() }
                                    ?: customBrowserInput.trim()
                                if (raw.isNotBlank()) {
                                    browserCapturesCredential = true
                                    browserUrl = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
                                }
                            },
                        )
                    }
                    MagpieActionButton(
                        label = "下一步",
                        enabled = !busy && promptValue.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                busy = true
                                errorMsg = null
                                runCatching {
                                    app.api.promptPluginSignIn(activeSub.pid, pickedMethod, promptInputs, p.key, promptValue.trim())
                                }.onSuccess { r ->
                                    if (r.error.isNotBlank()) errorMsg = r.error
                                    else advancePluginMethodSuspend(activeSub, pickedMethod, r.inputs)
                                }.onFailure { errorMsg = it.message }
                                busy = false
                            }
                        },
                    )
                }
            }

            // Step 3: API Key / Cookie input (show browser helper only for web-credential methods)
            if (activeSub != null && askKeyMode) {
                val methodMeta = activeSub.methods.getOrNull(pickedMethod)
                val showBrowserHelper = webLoginProfile != null || PluginWebLoginCatalog.looksLikeWebCredentialPrompt(
                    key = methodMeta?.type.orEmpty(),
                    message = "${methodMeta?.label.orEmpty()} ${methodMeta?.placeholder.orEmpty()}",
                )
                Text(
                    text = methodMeta?.label?.ifBlank { "粘贴密钥或登录凭证" } ?: "粘贴密钥或登录凭证",
                    color = c.fg2,
                    fontSize = 13.5.sp,
                )
                OutlinedTextField(
                    value = keyOrCookieInput,
                    onValueChange = { keyOrCookieInput = it },
                    placeholder = { Text(methodMeta?.placeholder?.ifBlank { "sk-... 或 Cookie 字符串" } ?: "粘贴凭证…", fontSize = 13.sp) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (showBrowserHelper && webLoginProfile == null) {
                    OutlinedTextField(
                        value = customBrowserInput,
                        onValueChange = { customBrowserInput = it },
                        placeholder = { Text("可选：输入登录网址，用内置浏览器提取 Cookie", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (showBrowserHelper) {
                        OutlinedButton(
                            onClick = {
                                val raw = webLoginProfile?.loginUrl?.ifBlank { customBrowserInput.trim() }
                                    ?: customBrowserInput.trim()
                                val urlToOpen = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
                                browserCapturesCredential = true
                                browserUrl = urlToOpen
                            },
                            enabled = customBrowserInput.isNotBlank() || webLoginProfile != null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Outlined.DesktopWindows, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("内置浏览器取态", fontSize = 12.5.sp)
                        }
                    }
                    MagpieActionButton(
                        label = "确认提交",
                        enabled = !busy && keyOrCookieInput.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            scope.launch {
                                busy = true
                                errorMsg = null
                                runCatching {
                                    app.api.startPluginSignIn(activeSub.pid, pickedMethod, promptInputs, keyOrCookieInput.trim())
                                }.onSuccess {
                                    Toast.makeText(context, "已登录 $displayName", Toast.LENGTH_SHORT).show()
                                    onDone()
                                }.onFailure { errorMsg = it.message ?: "提交失败" }
                                busy = false
                            }
                        },
                    )
                }
            }

            // Step 4: Active OAuth / Device-Code session
            signInState?.let { st ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = c.card2,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = when (st.state) {
                                "waiting" -> "等待完成授权…"
                                "installing" -> "正在准备运行环境…"
                                "done" -> "已完成授权"
                                "failed" -> "授权失败"
                                else -> "状态：${st.state}"
                            },
                            color = c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (st.instructions.isNotBlank()) {
                            Text(st.instructions, color = c.muted, fontSize = 12.5.sp)
                        }
                        if (st.code.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.card)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("授权码", color = c.muted, fontSize = 12.5.sp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = st.code,
                                    color = c.accent,
                                    fontSize = 18.sp,
                                    fontFamily = MagpieMono,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { copyToClipboard(context, "Device Code", st.code, "已复制授权码") },
                                    modifier = Modifier.size(32.dp),
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "复制", tint = c.fg2, modifier = Modifier.size(16.dp))
                                }
                            }
                        }

                        val browserTrack = PluginWebLoginCatalog.resolveBrowserTrack(
                            opened = st.opened,
                            pasteCode = st.pasteCode,
                            pasteCallback = st.pasteCallback,
                            pasteKey = st.pasteKey,
                            url = st.url,
                            deviceCode = st.code,
                            hasActiveCdpSession = activeCdpSession != null,
                        )
                        val pickedMethodLabel = chosenSub?.methods?.getOrNull(pickedMethod)?.label.orEmpty()
                        val signInCapturesCredential = PluginWebLoginCatalog.shouldUseCredentialCapture(
                            pasteCode = st.pasteCode,
                            instructions = st.instructions,
                            methodLabel = pickedMethodLabel,
                            profile = webLoginProfile,
                        )
                        val effectiveBrowserUrl = st.url.ifBlank {
                            if (signInCapturesCredential) webLoginProfile?.loginUrl.orEmpty() else ""
                        }

                        if (browserTrack == SignInBrowserTrack.PLUGIN_DRIVEN) {
                            // Track A: Plugin itself launches our virtual Edge/Chrome browser via CDP
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.card)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (activeCdpSession != null) {
                                        "已由插件拉起虚拟 ${desktopBrowserBrand.label}，请在浏览器中完成登录…"
                                    } else {
                                        "正在等待插件自动拉起虚拟 ${desktopBrowserBrand.label}…"
                                    },
                                    color = c.fg2,
                                    fontSize = 12.5.sp,
                                    lineHeight = 17.sp,
                                )
                            }
                        } else {
                            // Track B: Plugin does not launch a browser -> App opens built-in browser / manual paste
                            if (effectiveBrowserUrl.isNotBlank()) {
                                MagpieActionButton(
                                    label = if (signInCapturesCredential) {
                                        "使用内置 ${desktopBrowserBrand.label} 登录（自动 / 手动获取）"
                                    } else {
                                        "使用内置 ${desktopBrowserBrand.label} 浏览器登录"
                                    },
                                    icon = Icons.Outlined.DesktopWindows,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        browserCapturesCredential = signInCapturesCredential
                                        browserUrl = effectiveBrowserUrl
                                    },
                                )
                                OutlinedButton(
                                    onClick = { openExternalAuthBrowser(context, effectiveBrowserUrl) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("改用系统浏览器", fontSize = 12.5.sp)
                                }
                            }

                            if (st.pasteCallback || st.pasteCode || st.pasteKey) {
                                OutlinedTextField(
                                    value = callbackInput,
                                    onValueChange = { callbackInput = it },
                                    placeholder = { Text("手动粘贴回调 URL、授权码或 Cookie…", fontSize = 12.5.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                MagpieActionButton(
                                    label = "提交授权结果",
                                    enabled = callbackInput.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        scope.launch {
                                            runCatching { app.api.submitSignInCallback(st.id, callbackInput.trim()) }
                                                .onSuccess {
                                                    callbackInput = ""
                                                    Toast.makeText(context, "已提交授权凭证", Toast.LENGTH_SHORT).show()
                                                }
                                                .onFailure { errorMsg = it.message ?: "提交失败" }
                                        }
                                    },
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (browserTrack == SignInBrowserTrack.PLUGIN_DRIVEN && activeCdpSession == null && effectiveBrowserUrl.isNotBlank()) {
                                Arrangement.SpaceBetween
                            } else {
                                Arrangement.End
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (browserTrack == SignInBrowserTrack.PLUGIN_DRIVEN && activeCdpSession == null && effectiveBrowserUrl.isNotBlank()) {
                                TextButton(onClick = {
                                    browserCapturesCredential = signInCapturesCredential
                                    browserUrl = effectiveBrowserUrl
                                }) {
                                    Text("未弹出？手动打开", color = c.accent, fontSize = 12.5.sp)
                                }
                            }
                            TextButton(onClick = {
                                scope.launch {
                                    activeCdpSession?.let { app.browserBridge.notifyUserClosed(it.sessionId) }
                                    runCatching { app.api.cancelSignIn(st.id) }
                                    onDismiss()
                                }
                            }) {
                                Text("取消登录", color = c.muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Helper to submit captured Cookie/token to Go/Bun with automatic one-shot pasteCode session recovery
    suspend fun submitCapturedCredential(credential: String): CredentialSubmitResult {
        val currentSub = chosenSub
        val currentPrompt = activePrompt
        submittingCredential = true
        try {
            return when {
                currentPrompt != null && currentSub != null -> {
                    val r = safeSuspendCatching {
                        app.api.promptPluginSignIn(currentSub.pid, pickedMethod, promptInputs, currentPrompt.key, credential)
                    }.getOrElse { return CredentialSubmitResult(false, it.message ?: "提交凭证失败") }
                    if (r.error.isNotBlank()) {
                        CredentialSubmitResult(false, r.error)
                    } else if (r.prompt != null) {
                        promptInputs = r.inputs
                        activePrompt = r.prompt
                        promptValue = ""
                        CredentialSubmitResult(true, "已获取凭证，请继续下一步")
                    } else {
                        promptInputs = r.inputs
                        val methodMeta = currentSub.methods.getOrNull(pickedMethod)
                        if (methodMeta?.type.equals("api", ignoreCase = true)) {
                            safeSuspendCatching {
                                app.api.startPluginSignIn(currentSub.pid, pickedMethod, r.inputs, "")
                            }.fold(
                                onSuccess = {
                                    activePrompt = null
                                    CredentialSubmitResult(true, "登录成功")
                                },
                                onFailure = { CredentialSubmitResult(false, it.message ?: "凭证校验失败") },
                            )
                        } else {
                            val st = safeSuspendCatching {
                                app.api.startPluginSignIn(currentSub.pid, pickedMethod, r.inputs)
                            }.getOrElse { return CredentialSubmitResult(false, it.message ?: "发起校验失败") }
                            signInState = st
                            if (st.state == "done") {
                                activePrompt = null
                                CredentialSubmitResult(true, "登录成功")
                            } else if (st.pasteCode && st.id.isNotBlank()) {
                                // Some plugins (e.g. magpie-dumate-plus) ask cookie in prompts AND still use method:"code" callback
                                safeSuspendCatching { app.api.submitSignInCallback(st.id, credential) }.fold(
                                    onSuccess = {
                                        activePrompt = null
                                        signInState = st.copy(state = "done")
                                        CredentialSubmitResult(true, "登录成功")
                                    },
                                    onFailure = { err ->
                                        // Clear transient failed signInState and keep prompt active so user can retry cleanly
                                        signInState = null
                                        CredentialSubmitResult(false, err.message ?: "Cookie 校验失败")
                                    },
                                )
                            } else {
                                CredentialSubmitResult(false, st.error.ifBlank { "等待授权确认" })
                            }
                        }
                    }
                }
                askKeyMode && currentSub != null -> {
                    safeSuspendCatching {
                        app.api.startPluginSignIn(currentSub.pid, pickedMethod, promptInputs, credential)
                    }.fold(
                        onSuccess = {
                            askKeyMode = false
                            CredentialSubmitResult(true, "登录成功")
                        },
                        onFailure = { CredentialSubmitResult(false, it.message ?: "凭证校验失败") },
                    )
                }
                signInState != null -> {
                    var liveSt = signInState!!
                    if (liveSt.state != "waiting" || liveSt.id.isBlank()) {
                        liveSt = when (target) {
                            is SignInTarget.Builtin -> safeSuspendCatching { app.api.startSignIn(target.id) }.getOrNull()
                            else -> if (currentSub != null && pickedMethod >= 0) {
                                safeSuspendCatching {
                                    app.api.startPluginSignIn(currentSub.pid, pickedMethod, promptInputs)
                                }.getOrNull()
                            } else null
                        } ?: return CredentialSubmitResult(false, "登录会话已结束，请关闭后重新发起登录")
                        signInState = liveSt
                    }
                    safeSuspendCatching { app.api.submitSignInCallback(liveSt.id, credential) }.fold(
                        onSuccess = {
                            signInState = liveSt.copy(state = "done")
                            errorMsg = null
                            CredentialSubmitResult(true, "登录成功")
                        },
                        onFailure = { err ->
                            // Go's pluginCode() consumes the one-shot session on failure; silently renew so user can retry in-place
                            if (currentSub != null && pickedMethod >= 0) {
                                val renewed = safeSuspendCatching {
                                    app.api.startPluginSignIn(currentSub.pid, pickedMethod, promptInputs)
                                }.getOrNull()
                                if (renewed != null) signInState = renewed
                            }
                            CredentialSubmitResult(false, err.message ?: "凭证校验失败，请确认页面已完成登录")
                        },
                    )
                }
                else -> CredentialSubmitResult(false, "当前会话不支持直接提交凭证")
            }
        } finally {
            submittingCredential = false
        }
    }

    // Track B (App-driven) in-app Desktop-UA Auth Browser overlay
    browserUrl?.let { targetUrl ->
        val currentPrompt = activePrompt
        val hasStrictAuthProfile = webLoginProfile != null && (
            webLoginProfile.requiredCookieKeys.isNotEmpty() ||
                webLoginProfile.anyRequiredCookieKeys.isNotEmpty() ||
                webLoginProfile.localStorageKeys.isNotEmpty()
            )
        DesktopAuthBrowserDialog(
            url = targetUrl,
            title = displayName,
            mode = AuthBrowserMode.APP_MANAGED,
            browserBrand = desktopBrowserBrand,
            autoDetectEnabled = currentPrompt != null || hasStrictAuthProfile ||
                (browserCapturesCredential && signInState?.pasteCode == true),
            profile = webLoginProfile,
            oauthStatusText = when {
                signInState?.state == "done" -> "授权成功！"
                browserCapturesCredential -> ""
                signInState?.state == "waiting" -> "自动监测中，进主页可点右侧手动获取"
                else -> ""
            },
            oauthDone = signInState?.state == "done",
            onFastPollNeeded = { fastPollTick++ },
            onCallbackCaptured = { cbUrl ->
                val sid = signInState?.id
                if (!sid.isNullOrBlank()) {
                    scope.launch {
                        runCatching { app.api.submitSignInCallback(sid, cbUrl) }
                        fastPollTick++
                    }
                }
                callbackInput = cbUrl
            },
            onAutoValidateCredential = if (browserCapturesCredential) {
                { credential -> submitCapturedCredential(credential) }
            } else null,
            onManualCaptureAction = { curUrl, sampledCred ->
                val st = signInState
                // 1. Check whether backend OAuth session has already completed
                if (st != null && st.id.isNotBlank()) {
                    val polled = safeSuspendCatching { app.api.pollSignIn(st.id) }.getOrNull()
                    if (polled != null) {
                        signInState = polled
                        if (polled.state == "done") {
                            return@DesktopAuthBrowserDialog CredentialSubmitResult(true, "登录成功：${polled.user.ifBlank { displayName }}")
                        }
                    }
                }
                // 2. Submit callback URL (for pasteCallback) or captured Cookie/code (for pasteCode / pasteKey)
                if (st != null && (st.pasteCallback || st.pasteCode || st.pasteKey)) {
                    val looksLikeOAuthCb = curUrl.contains("code=", ignoreCase = true) ||
                        curUrl.contains("token=", ignoreCase = true) ||
                        curUrl.startsWith("http://127.0.0.1") ||
                        curUrl.startsWith("http://localhost")
                    val payload = when {
                        looksLikeOAuthCb && (st.pasteCallback || st.pasteCode) -> curUrl
                        (st.pasteCode || st.pasteKey) && sampledCred.isNotBlank() -> sampledCred
                        else -> ""
                    }
                    if (payload.isNotBlank()) {
                        return@DesktopAuthBrowserDialog submitCapturedCredential(payload)
                    }
                }
                // 3. Fallback for pure server-polling / callback-waiting OAuth flows
                if (st != null && st.pasteCallback && !st.pasteCode) {
                    CredentialSubmitResult(false, "服务端仍在等待登录回调，请先在页面完成登录授权后再试")
                } else if (sampledCred.isNotBlank()) {
                    val count = WebCredentialHelper.parseCookieMap(sampledCred).size
                    copyToClipboard(context, "Login Credential", sampledCred, "已复制当前页面登录态 Cookie")
                    callbackInput = sampledCred
                    CredentialSubmitResult(
                        false,
                        "服务端仍在等待授权；已抓取并复制当前页面登录态（${if (count > 0) "共 $count 项 Cookie，含 HttpOnly" else "凭证"}）",
                    )
                } else {
                    CredentialSubmitResult(false, "暂未检测到授权完成或可用登录态，请先在页面完成登录后重试")
                }
            },
            onCredentialAccepted = {
                if (activePrompt == null) {
                    onDone()
                }
            },
            onDismiss = { browserUrl = null },
        )
    }
}
