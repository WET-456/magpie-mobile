package com.magpie.mobile.ui.providers

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.data.ProviderModelItem
import com.magpie.mobile.data.SubscriptionQuotaItem
import com.magpie.mobile.ui.auth.SignInTarget
import com.magpie.mobile.ui.auth.UnifiedSignInSheet
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieMenuAction
import com.magpie.mobile.ui.components.MagpiePopupMenu
import com.magpie.mobile.ui.components.MagpieLogoTile
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.PillSearchField
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.SegmentedControl
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

private enum class ProviderConfigTab(val label: String) {
    ACCOUNTS("账号"),
    MODELS("模型"),
    ADVANCED("高级"),
}

private enum class ExposurePreset(val label: String) {
    ALL("全部"),
    FREE_ONLY("仅免费"),
    BEST_IN_FAMILY("同系最新"),
    NONE("全不暴露"),
}

private enum class StreamModeChoice(val label: String) {
    DEFAULT("默认流式"),
    STREAM_OFF("非流式"),
    STREAM_ONLY("仅流式聚拢"),
}

private val EFFORT_LEVELS = listOf("none", "minimal", "low", "medium", "high", "xhigh", "max")
private val API_CHOICES = listOf(
    "" to "自动",
    "chat" to "OpenAI Chat",
    "responses" to "Responses",
    "anthropic" to "Anthropic",
    "gemini" to "Gemini",
)
private val CONTEXT_PRESETS = listOf(32_000 to "32K", 64_000 to "64K", 128_000 to "128K", 200_000 to "200K", 1_000_000 to "1M")
private val OUTPUT_PRESETS = listOf(4_096 to "4K", 8_192 to "8K", 16_384 to "16K", 32_768 to "32K", 65_536 to "64K")

/**
 * Pure, JVM unit-testable helper for computing provider model exposure lists & per-model `modelPrefs` JSON.
 */
object ProviderModelEditMath {
    data class PickUpdate(
        val models: List<String>,
        val noModels: Boolean,
        val bestInFamily: Boolean,
        val freeOnly: Boolean,
    )

    fun toggleSingleModel(provider: ProviderItem, modelId: String, nextOn: Boolean): PickUpdate {
        val currentOn = provider.models
            .filter { it.on && !it.disabled }
            .map { it.id }
            .toMutableList()
        if (nextOn) {
            if (modelId !in currentOn) currentOn += modelId
        } else {
            currentOn.removeAll { it == modelId }
        }
        return PickUpdate(
            models = currentOn,
            noModels = currentOn.isEmpty(),
            bestInFamily = false,
            freeOnly = false,
        )
    }

    fun addCustomModels(provider: ProviderItem, rawInput: String): Pair<List<String>, List<String>> {
        val added = rawInput
            .split(Regex("[,\\n\\r;]+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val existingOn = provider.models
            .filter { it.on && !it.disabled }
            .map { it.id }
        val base = if (provider.chosen.isNotEmpty()) provider.chosen else existingOn
        val merged = (base + added).distinct()
        return merged to added
    }

    fun parseHeadersText(raw: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        raw.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val idx = trimmed.indexOf(':')
            if (idx > 0) {
                val k = trimmed.substring(0, idx).trim()
                val v = trimmed.substring(idx + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty()) out[k] = v
            }
        }
        return out
    }

    fun buildModelPrefJson(
        displayName: String? = null,
        remapId: String? = null,
        api: String? = null,
        imagesChoice: Boolean? = null,
        resetImagesToVendor: Boolean = false,
        efforts: List<String>? = null,
        overrideEfforts: Boolean = false,
        reasonless: Boolean? = null,
        inputPrice: Double? = null,
        outputPrice: Double? = null,
        cacheReadPrice: Double? = null,
        cacheWritePrice: Double? = null,
        resetPriceToVendor: Boolean = false,
        systemPrompt: String? = null,
        proxy: String? = null,
        upstream: String? = null,
        headers: Map<String, String>? = null,
    ): JsonObject = buildJsonObject {
        displayName?.let { put("name", it.trim()) }
        remapId?.let { put("id", it.trim()) }
        api?.let { put("api", it.trim()) }
        if (resetImagesToVendor) {
            put("ownImages", true)
        } else if (imagesChoice != null) {
            put("images", imagesChoice)
        }
        if (efforts != null) {
            val key = if (overrideEfforts) "override" else "efforts"
            put(key, buildJsonArray { efforts.forEach { add(JsonPrimitive(it)) } })
        }
        reasonless?.let { put("reasonless", it) }
        if (resetPriceToVendor) {
            put("ownPrice", true)
        } else if (inputPrice != null || outputPrice != null || cacheReadPrice != null || cacheWritePrice != null) {
            put("price", buildJsonObject {
                put("input", inputPrice ?: 0.0)
                put("output", outputPrice ?: 0.0)
                if (cacheReadPrice != null && cacheReadPrice > 0.0) put("cacheRead", cacheReadPrice)
                if (cacheWritePrice != null && cacheWritePrice > 0.0) put("cacheWrite", cacheWritePrice)
            })
        }
        systemPrompt?.let { put("system", it) }
        proxy?.let { put("proxy", it.trim()) }
        upstream?.let { put("upstream", it.trim()) }
        headers?.let { map ->
            put("headers", buildJsonObject { map.forEach { (k, v) -> put(k, v) } })
        }
    }

    fun formatTokenCount(n: Int): String = when {
        n <= 0 -> ""
        n >= 1_000_000 -> if (n % 1_000_000 == 0) "${n / 1_000_000}M" else "${"%.1f".format(n / 1_000_000.0)}M"
        n >= 1_000 -> "${n / 1_000}K"
        else -> "$n"
    }
}

/**
 * Full-featured Provider & Per-Model Settings screen modeled on Desktop Magpie:
 * - Works uniformly for EVERY provider: community proxy plugins, built-in subscriptions, presets, and custom relays (中转站).
 * - Tab 1 ("模型设置"): model search, exposure strategy pills, + add custom model IDs, per-model toggle switches,
 *   and single-model deep configuration sheet (name/alias, ID remap, wire API protocol, context/max-output/compact limits,
 *   vision toggle, reasoning efforts / reasonless, custom pricing, system prompt, headers, proxy, and live single-model test).
 * - Tab 2 ("接口与高级"): plugin native options (when present), display name, relay endpoints & API key update,
 *   listOff (manual models only), global default context/output, priceRate/countFree, concurrency/RPM/timeout,
 *   streaming mode, replayReasoning, passErrors, proxy, HTTP/1.1, and insecureTLS.
 */
@Composable
fun ProviderModelsScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    providerId: String,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cache = app.uiCache

    var provider by remember(providerId) {
        mutableStateOf(cache.providers.firstOrNull { it.id == providerId })
    }
    var pluginSub by remember(providerId) {
        mutableStateOf(cache.pluginSubs.firstOrNull { it.pid == providerId || it.id == providerId })
    }

    var tab by remember(providerId) {
        mutableStateOf(
            if (provider?.isSubscription == true) ProviderConfigTab.ACCOUNTS else ProviderConfigTab.MODELS,
        )
    }
    var loginQuotas by remember(providerId) {
        mutableStateOf(
            cache.quotas.filter { q ->
                q.provider.equals(providerId, ignoreCase = true) ||
                    q.provider.equals(provider?.account?.agent.orEmpty(), ignoreCase = true)
            },
        )
    }
    var quotasLoading by remember(providerId) { mutableStateOf(false) }
    var checkingInKey by remember { mutableStateOf<String?>(null) }
    var signInTarget by remember { mutableStateOf<SignInTarget?>(null) }
    var modelQuery by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var testBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var balanceText by remember { mutableStateOf("") }
    var editingModel by remember { mutableStateOf<ProviderModelItem?>(null) }
    var showAddModelDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING

    fun applyResponse(resp: com.magpie.mobile.data.ProvidersResponse) {
        app.catalogSync.applyProvidersSnapshot(resp)
        provider = resp.providers.firstOrNull { it.id == providerId }
        pluginSub = resp.plugins.firstOrNull { it.pid == providerId || it.id == providerId }
    }

    LaunchedEffect(gatewayReady, providerId) {
        if (!gatewayReady) return@LaunchedEffect
        safeSuspendCatching { app.api.getProviders() }.onSuccess(::applyResponse)
    }

    val acctAgent = provider?.account?.agent?.ifBlank { provider?.id.orEmpty() }.orEmpty()
    suspend fun fetchAccountQuotas(forceAllQuotas: Boolean = false) {
        if (!gatewayReady) return
        val targetProvider = provider ?: return
        val agent = targetProvider.account?.agent?.ifBlank { targetProvider.id } ?: targetProvider.id
        val merged = LinkedHashMap<String, SubscriptionQuotaItem>()

        fun keyOf(q: SubscriptionQuotaItem): String =
            (q.accountKey.ifBlank { q.user }.ifBlank { q.provider }).lowercase()

        fun mergeQuota(base: SubscriptionQuotaItem?, incoming: SubscriptionQuotaItem): SubscriptionQuotaItem {
            if (base == null) return incoming
            return incoming.copy(
                accountKey = incoming.accountKey.ifBlank { base.accountKey },
                user = incoming.user.ifBlank { base.user },
                plan = incoming.plan.ifBlank { base.plan },
                balance = incoming.balance.ifBlank { base.balance },
                windows = incoming.windows.ifEmpty { base.windows },
                error = incoming.error.ifBlank { if (incoming.windows.isEmpty()) base.error else "" },
                checkin = incoming.checkin ?: base.checkin,
                checkinKey = incoming.checkinKey.ifBlank { base.checkinKey },
                checkinBy = incoming.checkinBy.ifBlank { base.checkinBy },
                checkinOff = if (incoming.checkinKey.isNotBlank()) incoming.checkinOff else base.checkinOff,
            )
        }

        // 1. Seed from cached /api/usage/quotas immediately so every provider visible in 限制 shows here too
        cache.quotas.filter { q ->
            q.provider.equals(targetProvider.id, ignoreCase = true) ||
                q.provider.equals(agent, ignoreCase = true) ||
                q.name.equals(targetProvider.label, ignoreCase = true)
        }.forEach { q ->
            val k = keyOf(q)
            merged[k] = mergeQuota(merged[k], q)
        }

        // 2. Fetch live /api/login/usage?agent=<agent> (returns map[user]SubscriptionQuota)
        if (agent.isNotBlank()) {
            safeSuspendCatching { app.api.getLoginUsage(agent) }
                .onSuccess { list ->
                    list.forEach { q ->
                        val k = keyOf(q)
                        merged[k] = mergeQuota(merged[k], q)
                    }
                }
        }

        // 3. If still empty/without windows or forced, also read /api/usage/quotas (same endpoint as 用量 → 限制)
        val missingWindows = merged.isEmpty() || merged.values.all { it.windows.isEmpty() && it.error.isBlank() }
        if (missingWindows || forceAllQuotas || !cache.quotasLoaded) {
            safeSuspendCatching { app.api.getQuotas(asked = false) }
                .onSuccess { all ->
                    cache.quotas = all
                    cache.quotasLoaded = true
                    all.filter { q ->
                        q.provider.equals(targetProvider.id, ignoreCase = true) ||
                            q.provider.equals(agent, ignoreCase = true) ||
                            q.name.equals(targetProvider.label, ignoreCase = true)
                    }.forEach { q ->
                        val k = keyOf(q)
                        merged[k] = mergeQuota(merged[k], q)
                    }
                }
        }
        loginQuotas = merged.values.toList()
    }

    LaunchedEffect(gatewayReady, providerId, acctAgent) {
        if (!gatewayReady || acctAgent.isBlank()) return@LaunchedEffect
        quotasLoading = true
        fetchAccountQuotas()
        // If plugin usage is still being fetched asynchronously (X-Magpie-Reading: 1), retry once shortly after
        if (loginQuotas.isEmpty() || loginQuotas.all { it.windows.isEmpty() && it.error.isBlank() }) {
            delay(1800L)
            fetchAccountQuotas(forceAllQuotas = true)
        }
        quotasLoading = false
    }

    val p = provider
    if (p == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.bg),
        ) {
            ScreenHeader(
                title = "模型设置",
                leading = {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
                    }
                },
            )
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在读取供应商信息…", color = c.muted, fontSize = 13.5.sp)
            }
        }
        return
    }

    val exposedCount = if (p.exposed > 0 || p.noModels) p.exposed else p.models.count { it.on && !it.disabled }
    val filteredModels = remember(p.models, modelQuery) {
        val q = modelQuery.trim()
        val list = if (q.isEmpty()) p.models else p.models.filter {
            it.id.contains(q, ignoreCase = true) ||
                it.name.contains(q, ignoreCase = true) ||
                it.default.contains(q, ignoreCase = true)
        }
        list.sortedWith(
            compareByDescending<ProviderModelItem> { it.on && !it.disabled }
                .thenByDescending { it.hasCustomSettings }
                .thenBy { it.name.ifBlank { it.id }.lowercase() },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        ScreenHeader(
            title = p.label,
            subtitle = "${if (p.isSubscription) "订阅/插件" else "API / 中转"} · 已暴露 $exposedCount / ${p.models.size}",
            leading = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
                    }
                    Spacer(Modifier.width(2.dp))
                    MagpieLogoTile(icon = p.icon, size = 30.dp, monogram = p.label.take(2), dimmed = p.off)
                }
            },
            actions = {
                var showMenu by remember { mutableStateOf(false) }
                Box {
                    IconButton(
                        onClick = { showMenu = true },
                        enabled = !busy,
                        modifier = Modifier.size(34.dp),
                    ) {
                        if (busy) CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                        else Icon(Icons.Outlined.MoreVert, contentDescription = "更多操作", tint = c.fg2, modifier = Modifier.size(20.dp))
                    }
                    val menuActions = buildList {
                        add(
                            MagpieMenuAction(
                                label = "连通测速",
                                icon = Icons.Outlined.NetworkCheck,
                                enabled = gatewayReady && !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        safeSuspendCatching { app.api.testProvider(p.id) }
                                            .onSuccess { r ->
                                                val allOk = r.results.isNotEmpty() && r.results.all { it.ok }
                                                val firstOk = r.results.firstOrNull { it.ok }
                                                val firstErr = r.results.firstOrNull { !it.ok }?.error
                                                val label = if (allOk) {
                                                    val ms = firstOk?.ms ?: 0L
                                                    if (ms > 0L) "连通正常 · ${ms}ms" else "连通正常"
                                                } else {
                                                    firstErr?.ifBlank { null } ?: "连接失败"
                                                }
                                                testBanner = allOk to label
                                            }
                                            .onFailure { testBanner = false to (it.message ?: "测速失败") }
                                        busy = false
                                    }
                                },
                            ),
                        )
                        add(
                            MagpieMenuAction(
                                label = "刷新模型列表",
                                icon = Icons.Outlined.Refresh,
                                enabled = gatewayReady && !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        safeSuspendCatching { app.api.refreshProviderModels(p.id) }
                                            .onSuccess { r ->
                                                Toast.makeText(context, "已刷新：共 ${r.count} 个模型", Toast.LENGTH_SHORT).show()
                                                safeSuspendCatching { app.api.getProviders() }.onSuccess(::applyResponse)
                                            }
                                            .onFailure { Toast.makeText(context, "刷新失败：${it.message}", Toast.LENGTH_SHORT).show() }
                                        busy = false
                                    }
                                },
                            ),
                        )
                        if (!p.isSubscription || p.balanceURL.isNotBlank()) {
                            add(
                                MagpieMenuAction(
                                    label = "查询账户余额",
                                    icon = Icons.Outlined.AccountBalanceWallet,
                                    enabled = gatewayReady && !busy,
                                    onClick = {
                                        scope.launch {
                                            busy = true
                                            safeSuspendCatching { app.api.checkProviderBalance(p.id) }
                                                .onSuccess { b ->
                                                    if (b.ok && b.amount.isNotBlank()) {
                                                        balanceText = b.amount
                                                        Toast.makeText(context, "余额：${b.amount}", Toast.LENGTH_SHORT).show()
                                                    } else {
                                                        Toast.makeText(context, b.error.ifBlank { "无可查余额" }, Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                                .onFailure { Toast.makeText(context, "查余额失败：${it.message}", Toast.LENGTH_SHORT).show() }
                                            busy = false
                                        }
                                    },
                                ),
                            )
                        }
                        add(
                            MagpieMenuAction(
                                label = "移除供应商",
                                icon = Icons.Outlined.DeleteOutline,
                                enabled = !busy,
                                destructive = true,
                                onClick = { showDeleteConfirm = true },
                            ),
                        )
                    }
                    MagpiePopupMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false },
                        actions = menuActions,
                    )
                }
                Switch(
                    checked = !p.off,
                    onCheckedChange = { nextOn ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.toggleProvider(p.id, nextOn) }
                            }
                                .onSuccess(::applyResponse)
                                .onFailure { Toast.makeText(context, "切换失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    enabled = gatewayReady && !busy,
                    colors = magpieSwitchColors(),
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val acctCount = if (p.isSubscription) {
                p.account?.logins?.size?.coerceAtLeast(if (!p.account.user.isBlank()) 1 else 0) ?: 0
            } else {
                p.keyList.size.coerceAtLeast(if (p.key.set) 1 else 0)
            }
            SegmentedControl(
                options = listOf(
                    ProviderConfigTab.ACCOUNTS to "${if (p.isSubscription) "账号" else "密钥"} ($acctCount)",
                    ProviderConfigTab.MODELS to "模型 (${p.models.size})",
                    ProviderConfigTab.ADVANCED to "高级",
                ),
                selected = tab,
                onSelect = { tab = it },
                compact = true,
                modifier = Modifier.fillMaxWidth(),
            )

            testBanner?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) c.greenSoft else c.redSoft,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        color = if (ok) c.green else c.red,
                        fontSize = 12.sp,
                        fontFamily = MagpieMono,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (balanceText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = c.greenSoft,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "余额：$balanceText",
                        color = c.green,
                        fontSize = 12.sp,
                        fontFamily = MagpieMono,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        when (tab) {
            ProviderConfigTab.ACCOUNTS -> {
                ProviderAccountsTabBody(
                    provider = p,
                    pluginSub = pluginSub,
                    loginQuotas = loginQuotas,
                    quotasLoading = quotasLoading,
                    busy = busy,
                    checkingInKey = checkingInKey,
                    onAddAnotherAccount = {
                        val sub = pluginSub
                        signInTarget = if (sub != null) {
                            SignInTarget.Plugin(sub)
                        } else {
                            SignInTarget.Builtin(p.account?.agent?.ifBlank { p.id } ?: p.id, p.label)
                        }
                    },
                    onRefreshAccount = { user ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching { app.api.refreshAccountQuota(p.id, user) }
                                .onSuccess { all ->
                                    if (all.isNotEmpty()) {
                                        cache.quotas = all
                                        cache.quotasLoaded = true
                                    }
                                }
                            fetchAccountQuotas(forceAllQuotas = true)
                            safeSuspendCatching { app.api.getProviders() }.onSuccess(::applyResponse)
                            busy = false
                            Toast.makeText(context, "已刷新账号额度与状态", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onLoginAction = { action, agent, user, first ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.loginAction(action, agent, user, first = first) }
                            }
                                .onSuccess { resp ->
                                    applyResponse(resp)
                                    fetchAccountQuotas(forceAllQuotas = true)
                                    val msg = when (action) {
                                        "switch" -> "已切换首选账号"
                                        "on" -> "已启用账号"
                                        "off" -> "已暂停账号"
                                        "forget" -> "已移除账号"
                                        else -> "已更新"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, "操作失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onRenameAccount = { account, alias ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.setAccountName(p.id, account, alias) }
                            }
                                .onSuccess {
                                    applyResponse(it)
                                    Toast.makeText(context, "已更新备注名", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, "改名失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onSetConcurrency = { account, limit ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.setAccountConcurrency(p.id, account, limit) }
                            }
                                .onSuccess {
                                    applyResponse(it)
                                    Toast.makeText(context, if (limit > 0) "已设为并发 $limit" else "已解除并发限制", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onSetAccountCap = { account, cap ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.setAccountCap(p.id, account, cap) }
                            }
                                .onSuccess {
                                    applyResponse(it)
                                    Toast.makeText(context, if (cap > 0.0) "已设用量上限 ${cap.toInt()}%" else "已取消用量上限", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onSetRouting = { routing ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.setProviderRouting(p.id, routing) }
                            }
                                .onSuccess {
                                    applyResponse(it)
                                    Toast.makeText(context, "已更新调度策略", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onCheckinAccount = { by, key, who ->
                        scope.launch {
                            checkingInKey = key
                            safeSuspendCatching { app.api.checkinAccount(by, key) }
                                .onSuccess { r ->
                                    Toast.makeText(context, formatCheckinToast(r, who), Toast.LENGTH_LONG).show()
                                    fetchAccountQuotas(forceAllQuotas = true)
                                }
                                .onFailure { Toast.makeText(context, "签到失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            checkingInKey = null
                        }
                    },
                    onToggleAutoCheckin = { key, nextOn ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching { app.api.setAccountDailyCheckin(key, nextOn) }
                                .onSuccess {
                                    Toast.makeText(context, if (nextOn) "已开启每日自动签到" else "已关闭该账号自动签到", Toast.LENGTH_SHORT).show()
                                    fetchAccountQuotas(forceAllQuotas = true)
                                }
                                .onFailure { Toast.makeText(context, "设置失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onCheckinRelay = {
                        scope.launch {
                            busy = true
                            safeSuspendCatching { app.api.checkinRelay(p.id) }
                                .onSuccess { list ->
                                    val first = list.firstOrNull()
                                    val msg = if (first != null) formatCheckinToast(first, p.label) else "已完成中转站签到"
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }
                                .onFailure { Toast.makeText(context, "签到失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onAddApiKeys = { name, rawKeys, bulk ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation {
                                    app.api.keysAction(
                                        action = if (bulk) "import" else "add",
                                        providerId = p.id,
                                        name = name,
                                        key = rawKeys,
                                    )
                                }
                            }.onSuccess {
                                applyResponse(it)
                                Toast.makeText(context, "已添加 API Key", Toast.LENGTH_SHORT).show()
                            }.onFailure { Toast.makeText(context, "添加失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onKeyAction = { action, ref, name ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.keysAction(action, p.id, ref = ref, name = name) }
                            }
                                .onSuccess {
                                    applyResponse(it)
                                    Toast.makeText(context, "已更新密钥", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, "操作失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                )
            }

            ProviderConfigTab.MODELS -> {
                ModelsTabBody(
                    provider = p,
                    filteredModels = filteredModels,
                    query = modelQuery,
                    busy = busy,
                    onQueryChange = { modelQuery = it },
                    onAddCustomModel = { showAddModelDialog = true },
                    onApplyExposurePreset = { preset ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation {
                                    when (preset) {
                                        ExposurePreset.ALL -> app.api.saveProviderConfig(
                                            base = p,
                                            models = emptyList(),
                                            noModels = false,
                                            bestInFamily = false,
                                            freeOnly = false,
                                        )
                                        ExposurePreset.FREE_ONLY -> app.api.saveProviderConfig(
                                            base = p,
                                            models = emptyList(),
                                            noModels = false,
                                            bestInFamily = false,
                                            freeOnly = true,
                                        )
                                        ExposurePreset.BEST_IN_FAMILY -> app.api.saveProviderConfig(
                                            base = p,
                                            models = emptyList(),
                                            noModels = false,
                                            bestInFamily = true,
                                            freeOnly = false,
                                        )
                                        ExposurePreset.NONE -> app.api.saveProviderConfig(
                                            base = p,
                                            models = emptyList(),
                                            noModels = true,
                                            bestInFamily = false,
                                            freeOnly = false,
                                        )
                                    }
                                }
                            }.onSuccess {
                                applyResponse(it)
                                Toast.makeText(context, "已切换为「${preset.label}」", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show()
                            }
                            busy = false
                        }
                    },
                    onToggleModel = { model, nextOn ->
                        scope.launch {
                            busy = true
                            val update = ProviderModelEditMath.toggleSingleModel(p, model.id, nextOn)
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation {
                                    app.api.saveProviderConfig(
                                        base = p,
                                        models = update.models,
                                        noModels = update.noModels,
                                        bestInFamily = update.bestInFamily,
                                        freeOnly = update.freeOnly,
                                    )
                                }
                            }.onSuccess(::applyResponse)
                                .onFailure { Toast.makeText(context, "更新失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onOpenModelSettings = { editingModel = it },
                )
            }

            ProviderConfigTab.ADVANCED -> {
                ProviderAdvancedTabBody(
                    provider = p,
                    pluginSub = pluginSub,
                    busy = busy,
                    onTogglePluginOption = { optKey, nextOn ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation {
                                    app.api.setPluginProviderOption(pluginSub?.pid ?: p.id, optKey, nextOn)
                                    app.api.getProviders()
                                }
                            }.onSuccess(::applyResponse)
                                .onFailure { Toast.makeText(context, "切换插件选项失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    onSaveAdvanced = { saveAction ->
                        scope.launch {
                            busy = true
                            safeSuspendCatching { app.catalogSync.runProviderMutation { saveAction() } }
                                .onSuccess {
                                    applyResponse(it)
                                    Toast.makeText(context, "供应商配置已保存", Toast.LENGTH_SHORT).show()
                                }
                                .onFailure { Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                    api = app.api,
                )
            }
        }
    }

    signInTarget?.let { target ->
        UnifiedSignInSheet(
            app = app,
            target = target,
            onDone = {
                signInTarget = null
                scope.launch {
                    safeSuspendCatching { app.api.getProviders() }.onSuccess(::applyResponse)
                    if (acctAgent.isNotBlank()) {
                        safeSuspendCatching { app.api.getLoginUsage(acctAgent) }
                            .onSuccess { loginQuotas = it }
                    }
                }
            },
            onDismiss = { signInTarget = null },
        )
    }

    if (showAddModelDialog) {
        AddCustomModelsDialog(
            busy = busy,
            onConfirm = { raw ->
                val (merged, added) = ProviderModelEditMath.addCustomModels(p, raw)
                if (added.isEmpty()) {
                    Toast.makeText(context, "请输入至少一个模型 ID", Toast.LENGTH_SHORT).show()
                    return@AddCustomModelsDialog
                }
                scope.launch {
                    busy = true
                    safeSuspendCatching {
                        app.catalogSync.runProviderMutation {
                            app.api.saveProviderConfig(
                                base = p,
                                models = merged,
                                byHand = added,
                                noModels = false,
                                bestInFamily = false,
                                freeOnly = false,
                            )
                        }
                    }.onSuccess {
                        applyResponse(it)
                        showAddModelDialog = false
                        Toast.makeText(context, "已添加 ${added.size} 个自定义模型", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "添加失败：${it.message}", Toast.LENGTH_SHORT).show()
                    }
                    busy = false
                }
            },
            onDismiss = { showAddModelDialog = false },
        )
    }

    editingModel?.let { targetModel ->
        val liveModel = p.models.firstOrNull { it.id == targetModel.id } ?: targetModel
        SingleModelSettingsSheet(
            provider = p,
            model = liveModel,
            busy = busy,
            onTestModel = {
                app.api.testProviderModel(p.id, liveModel.id)
            },
            onSave = { prefJson, nextContext, nextOutput, nextCompact ->
                scope.launch {
                    busy = true
                    val nextContexts = p.contexts.toMutableMap().apply {
                        if (nextContext > 0) put(liveModel.id, nextContext) else remove(liveModel.id)
                    }
                    val nextOutputs = p.outputs.toMutableMap().apply {
                        if (nextOutput > 0) put(liveModel.id, nextOutput) else remove(liveModel.id)
                    }
                    val nextCompacts = p.compacts.toMutableMap().apply {
                        if (nextCompact > 0) put(liveModel.id, nextCompact) else remove(liveModel.id)
                    }
                    safeSuspendCatching {
                        app.catalogSync.runProviderMutation {
                            app.api.saveProviderConfig(
                                base = p,
                                contexts = nextContexts,
                                outputs = nextOutputs,
                                compacts = nextCompacts,
                                modelPrefs = mapOf(liveModel.id to prefJson),
                            )
                        }
                    }.onSuccess {
                        applyResponse(it)
                        editingModel = null
                        Toast.makeText(context, "已保存 ${liveModel.id} 设置", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(context, "保存失败：${it.message}", Toast.LENGTH_SHORT).show()
                    }
                    busy = false
                }
            },
            onDismiss = { editingModel = null },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = c.card,
            title = { Text("移除「${p.label}」？", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "移除后该供应商及其模型将不再通过本机网关提供服务；路由组内相关成员会自动迁移或跳过。",
                    color = c.muted,
                    fontSize = 13.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        scope.launch {
                            busy = true
                            safeSuspendCatching {
                                app.catalogSync.runProviderMutation { app.api.deleteProvider(p.id) }
                            }
                                .onSuccess {
                                    applyResponse(it)
                                    Toast.makeText(context, "已移除 ${p.label}", Toast.LENGTH_SHORT).show()
                                    onDeleted()
                                }
                                .onFailure { Toast.makeText(context, "移除失败：${it.message}", Toast.LENGTH_SHORT).show() }
                            busy = false
                        }
                    },
                ) {
                    Text("移除", color = c.red, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("取消", color = c.muted)
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelsTabBody(
    provider: ProviderItem,
    filteredModels: List<ProviderModelItem>,
    query: String,
    busy: Boolean,
    onQueryChange: (String) -> Unit,
    onAddCustomModel: () -> Unit,
    onApplyExposurePreset: (ExposurePreset) -> Unit,
    onToggleModel: (ProviderModelItem, Boolean) -> Unit,
    onOpenModelSettings: (ProviderModelItem) -> Unit,
) {
    val c = MagpieTheme.colors
    val activePreset = when {
        provider.noModels -> ExposurePreset.NONE
        provider.freeOnly -> ExposurePreset.FREE_ONLY
        provider.bestInFamily -> ExposurePreset.BEST_IN_FAMILY
        provider.chosen.isEmpty() -> ExposurePreset.ALL
        else -> null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "toolbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillSearchField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = "搜索模型 ID 或名称…",
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = onAddCustomModel,
                    enabled = !busy,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("添加模型", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        item(key = "presets") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ExposurePreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onApplyExposurePreset(preset) },
                        enabled = !busy,
                        label = { Text(preset.label, fontSize = 11.5.sp) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.accentSoft,
                            selectedLabelColor = c.accent,
                            selectedLeadingIconColor = c.accent,
                        ),
                    )
                }
            }
        }

        if (provider.listError.isNotBlank()) {
            item(key = "list-err") {
                MagpieCard(backgroundColor = c.redSoft, cornerRadius = 14.dp) {
                    Text(
                        text = "模型列表提示：${provider.listError}",
                        color = c.red,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }
        }

        if (filteredModels.isEmpty()) {
            item(key = "empty") {
                MagpieCard(cornerRadius = 18.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (query.isBlank()) "暂无模型" else "没有匹配的模型",
                            color = c.fg,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "可点击右上角「+ 添加模型」手动录入中转站或插件自定义模型 ID，或点顶栏刷新按钮重新拉取。",
                            color = c.muted,
                            fontSize = 12.5.sp,
                        )
                    }
                }
            }
        } else {
            item(key = "models-card") {
                MagpieCard(cornerRadius = 20.dp) {
                    filteredModels.forEachIndexed { idx, model ->
                        if (idx > 0) MagpieCardDivider(indentStart = 14.dp)
                        ModelConfigRow(
                            provider = provider,
                            model = model,
                            busy = busy,
                            onToggle = { nextOn -> onToggleModel(model, nextOn) },
                            onOpenSettings = { onOpenModelSettings(model) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelConfigRow(
    provider: ProviderItem,
    model: ProviderModelItem,
    busy: Boolean,
    onToggle: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val c = MagpieTheme.colors
    val isExposed = model.on && !model.disabled
    val effectiveCtx = provider.contexts[model.id] ?: model.context
    val effectiveOut = provider.outputs[model.id] ?: model.output
    val customMarked = model.hasCustomSettings ||
        provider.contexts.containsKey(model.id) ||
        provider.outputs.containsKey(model.id) ||
        provider.compacts.containsKey(model.id)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenSettings)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = model.name.ifBlank { model.id },
                    color = if (isExposed) c.fg else c.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (customMarked) {
                    PillBadge("已设", bg = c.accentSoft, fg = c.accent)
                }
            }
            if (model.name.isNotBlank() && model.name != model.id) {
                Text(
                    text = model.id,
                    color = c.faint,
                    fontSize = 11.sp,
                    fontFamily = MagpieMono,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (model.free || model.zero) PillBadge("免费", bg = c.greenSoft, fg = c.green)
                if (effectiveCtx > 0) PillBadge("ctx ${ProviderModelEditMath.formatTokenCount(effectiveCtx)}", mono = true)
                if (effectiveOut > 0) PillBadge("out ${ProviderModelEditMath.formatTokenCount(effectiveOut)}", mono = true)
                if (model.api.isNotBlank()) PillBadge(model.api, bg = c.accentSoft, fg = c.accent, mono = true)
                if (model.images) PillBadge("视觉")
                if (model.reasonless) PillBadge("关思考")
                else if (model.kept.isNotEmpty()) PillBadge("推理 ${model.kept.size}档")
                else if (model.efforts.isNotEmpty()) PillBadge("推理 ${model.efforts.size}档")
                if (model.price != null) PillBadge("$${model.price.input}/${model.price.output}", mono = true)
                if (model.tag.isNotBlank()) PillBadge(model.tag)
            }
        }
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.Tune, contentDescription = "单模型设置", tint = c.fg2, modifier = Modifier.size(17.dp))
        }
        Spacer(Modifier.width(2.dp))
        Switch(
            checked = isExposed,
            onCheckedChange = onToggle,
            enabled = !busy,
            colors = magpieSwitchColors(),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SingleModelSettingsSheet(
    provider: ProviderItem,
    model: ProviderModelItem,
    busy: Boolean,
    onTestModel: suspend () -> com.magpie.mobile.data.ProviderTestResponse,
    onSave: (JsonObject, Int, Int, Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    val scope = rememberCoroutineScope()

    var displayName by remember(model.id) { mutableStateOf(if (model.default.isNotBlank()) model.name else "") }
    var remapId by remember(model.id) { mutableStateOf("") }
    var selectedApi by remember(model.id) { mutableStateOf(model.api) }
    var contextText by remember(model.id) {
        mutableStateOf((provider.contexts[model.id] ?: 0).let { if (it > 0) it.toString() else "" })
    }
    var outputText by remember(model.id) {
        mutableStateOf((provider.outputs[model.id] ?: 0).let { if (it > 0) it.toString() else "" })
    }
    var compactText by remember(model.id) {
        mutableStateOf((provider.compacts[model.id] ?: 0).let { if (it > 0) it.toString() else "" })
    }
    // null = vendor default, true = force on, false = force off
    var imagesChoice by remember(model.id) {
        mutableStateOf<Boolean?>(if (model.imageSet) model.images else null)
    }
    var reasonless by remember(model.id) { mutableStateOf(model.reasonless) }
    var selectedEfforts by remember(model.id) {
        mutableStateOf(model.kept.ifEmpty { if (model.override) model.efforts else emptyList() }.toSet())
    }
    var inputPrice by remember(model.id) {
        mutableStateOf(model.price?.input?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var outputPrice by remember(model.id) {
        mutableStateOf(model.price?.output?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var cacheReadPrice by remember(model.id) {
        mutableStateOf(model.price?.cacheRead?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var cacheWritePrice by remember(model.id) {
        mutableStateOf(model.price?.cacheWrite?.takeIf { it > 0.0 }?.toString().orEmpty())
    }
    var systemPrompt by remember(model.id) { mutableStateOf(model.system) }
    var proxy by remember(model.id) { mutableStateOf(model.proxy) }
    var upstream by remember(model.id) { mutableStateOf(model.upstream) }
    var headersText by remember(model.id) {
        mutableStateOf(model.headers.entries.joinToString("\n") { "${it.key}: ${it.value}" })
    }

    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.name.ifBlank { model.id },
                        color = c.fg,
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${provider.id}/${model.id}",
                        color = c.muted,
                        fontSize = 11.5.sp,
                        fontFamily = MagpieMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            testing = true
                            safeSuspendCatching { onTestModel() }
                                .onSuccess { r ->
                                    val first = r.results.firstOrNull()
                                    val ok = first?.ok == true
                                    val label = if (ok) {
                                        val ms = first?.ms ?: 0L
                                        if (ms > 0L) "响应正常 · ${ms}ms" else "响应正常"
                                    } else {
                                        first?.error?.ifBlank { null } ?: "测试失败"
                                    }
                                    testResult = ok to label
                                }
                                .onFailure { testResult = false to (it.message ?: "测试失败") }
                            testing = false
                        }
                    },
                    enabled = !testing && !busy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp),
                ) {
                    if (testing) CircularProgressIndicator(strokeWidth = 1.8.dp, modifier = Modifier.size(13.dp))
                    else Icon(Icons.Outlined.NetworkCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("单模型测速", fontSize = 12.sp)
                }
            }

            testResult?.let { (ok, msg) ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) c.greenSoft else c.redSoft,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        color = if (ok) c.green else c.red,
                        fontSize = 12.sp,
                        fontFamily = MagpieMono,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            // Name & ID remap
            SectionHeaderText("基础标识")
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("自定义显示名（留空使用原名 ${model.default.ifBlank { model.name }}）", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = remapId,
                onValueChange = { remapId = it },
                label = { Text("重映射暴露 ID（可选，留空保持 ${model.id}）", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Wire API protocol
            SectionHeaderText("上游接口协议（中转站多协议适配）")
            val configuredApis = remember(provider.speaks) {
                provider.speaks.map { it.lowercase() }.toSet()
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                API_CHOICES.forEach { (apiVal, label) ->
                    val available = apiVal.isBlank() ||
                        provider.isSubscription ||
                        configuredApis.isEmpty() ||
                        apiVal in configuredApis ||
                        selectedApi == apiVal
                    FilterChip(
                        selected = selectedApi == apiVal,
                        onClick = { selectedApi = apiVal },
                        enabled = available,
                        label = { Text(label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.accentSoft,
                            selectedLabelColor = c.accent,
                        ),
                    )
                }
            }
            if (!provider.isSubscription && configuredApis.isNotEmpty() && configuredApis.size < 4) {
                Text(
                    text = "当前已配置端点：${provider.speaks.joinToString(" / ")}；如需切换其他协议，请先在「接口与高级」填写对应 URL。",
                    color = c.muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                )
            }

            // Context / Output / Compact token limits
            SectionHeaderText("窗口与输出上限（留空跟随上游默认）")
            OutlinedTextField(
                value = contextText,
                onValueChange = { contextText = it.filter(Char::isDigit) },
                label = {
                    val hint = if (model.listed > 0) "默认 ${model.listed}" else if (model.context > 0) "当前 ${model.context}" else "上游默认"
                    Text("上下文窗口 Context Tokens（$hint）", fontSize = 12.sp)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CONTEXT_PRESETS.forEach { (value, label) ->
                    FilterChip(
                        selected = contextText == value.toString(),
                        onClick = { contextText = if (contextText == value.toString()) "" else value.toString() },
                        label = { Text(label, fontSize = 11.5.sp) },
                    )
                }
            }

            OutlinedTextField(
                value = outputText,
                onValueChange = { outputText = it.filter(Char::isDigit) },
                label = {
                    val hint = if (model.listedOutput > 0) "默认 ${model.listedOutput}" else if (model.output > 0) "当前 ${model.output}" else "上游默认"
                    Text("最大输出 Max Output Tokens（$hint）", fontSize = 12.sp)
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OUTPUT_PRESETS.forEach { (value, label) ->
                    FilterChip(
                        selected = outputText == value.toString(),
                        onClick = { outputText = if (outputText == value.toString()) "" else value.toString() },
                        label = { Text(label, fontSize = 11.5.sp) },
                    )
                }
            }

            OutlinedTextField(
                value = compactText,
                onValueChange = { compactText = it.filter(Char::isDigit) },
                label = { Text("自动压缩触发阈值 Compact At（可选，Tokens）", fontSize = 12.sp) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            // Vision & Reasoning Efforts
            SectionHeaderText("多模态视觉与思考档位")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(null to "跟随默认", true to "支持图片", false to "禁发图片").forEach { (choice, label) ->
                    FilterChip(
                        selected = imagesChoice == choice,
                        onClick = { imagesChoice = choice },
                        label = { Text(label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.accentSoft,
                            selectedLabelColor = c.accent,
                        ),
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.card2,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("关闭思考请求 (reasonless)", color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        Text("不向上游发送 reasoning_effort / thinking 参数", color = c.muted, fontSize = 11.5.sp)
                    }
                    Switch(
                        checked = reasonless,
                        onCheckedChange = { reasonless = it },
                        colors = magpieSwitchColors(),
                    )
                }
            }

            if (!reasonless) {
                Text("允许暴露的推理档位（不选则跟随默认）：", color = c.muted, fontSize = 11.5.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EFFORT_LEVELS.forEach { lvl ->
                        val picked = lvl in selectedEfforts
                        FilterChip(
                            selected = picked,
                            onClick = {
                                selectedEfforts = if (picked) selectedEfforts - lvl else selectedEfforts + lvl
                            },
                            label = { Text(lvl, fontSize = 11.5.sp, fontFamily = MagpieMono) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.accentSoft,
                                selectedLabelColor = c.accent,
                            ),
                        )
                    }
                }
            }

            // Custom pricing (huge for relays!)
            SectionHeaderText("单模型定价覆盖（美元 / 1M Tokens，中转站校准）")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = inputPrice,
                    onValueChange = { inputPrice = it },
                    label = { Text("输入价", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = outputPrice,
                    onValueChange = { outputPrice = it },
                    label = { Text("输出价", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = cacheReadPrice,
                    onValueChange = { cacheReadPrice = it },
                    label = { Text("缓存读价", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = cacheWritePrice,
                    onValueChange = { cacheWritePrice = it },
                    label = { Text("缓存写价", fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
            }

            // Advanced per-model overrides
            SectionHeaderText("高级覆盖（System Prompt / 代理 / 自定义请求头）")
            OutlinedTextField(
                value = systemPrompt,
                onValueChange = { systemPrompt = it },
                label = { Text("单模型 System Prompt（可选）", fontSize = 12.sp) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = proxy,
                onValueChange = { proxy = it },
                label = { Text("单模型独立代理（留空跟随供应商，direct 为直连）", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            if (provider.picksUpstream || upstream.isNotBlank()) {
                OutlinedTextField(
                    value = upstream,
                    onValueChange = { upstream = it },
                    label = { Text("指定上游路由 (OpenRouter Upstream)", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!provider.isSubscription || provider.takesModelHeaders || headersText.isNotBlank()) {
                OutlinedTextField(
                    value = headersText,
                    onValueChange = { headersText = it },
                    label = { Text("单模型自定义请求头（每行 Key: Value）", fontSize = 12.sp) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(13.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedButton(
                    onClick = {
                        val resetPref = ProviderModelEditMath.buildModelPrefJson(
                            displayName = "",
                            api = "",
                            resetImagesToVendor = true,
                            efforts = emptyList(),
                            overrideEfforts = true,
                            reasonless = false,
                            resetPriceToVendor = true,
                            systemPrompt = "",
                            proxy = "",
                            upstream = if (provider.picksUpstream) "" else null,
                            headers = if (!provider.isSubscription || provider.takesModelHeaders) emptyMap() else null,
                        )
                        onSave(resetPref, 0, 0, 0)
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text("恢复默认", fontSize = 13.sp)
                }
                Button(
                    onClick = {
                        val inP = inputPrice.trim().toDoubleOrNull()
                        val outP = outputPrice.trim().toDoubleOrNull()
                        val crP = cacheReadPrice.trim().toDoubleOrNull()
                        val cwP = cacheWritePrice.trim().toDoubleOrNull()
                        val hasAnyPrice = inP != null || outP != null || crP != null || cwP != null
                        val pref = ProviderModelEditMath.buildModelPrefJson(
                            displayName = displayName,
                            remapId = remapId.trim().takeIf { it.isNotBlank() && it != model.id },
                            api = selectedApi,
                            imagesChoice = imagesChoice,
                            resetImagesToVendor = imagesChoice == null && model.imageSet,
                            efforts = if (!reasonless) selectedEfforts.toList() else null,
                            overrideEfforts = !reasonless && selectedEfforts.isNotEmpty() && model.efforts.isEmpty(),
                            reasonless = reasonless,
                            inputPrice = inP,
                            outputPrice = outP,
                            cacheReadPrice = crP,
                            cacheWritePrice = cwP,
                            resetPriceToVendor = !hasAnyPrice && model.price != null,
                            systemPrompt = systemPrompt,
                            proxy = proxy,
                            upstream = if (provider.picksUpstream || upstream.isNotBlank()) upstream else null,
                            headers = if (!provider.isSubscription || provider.takesModelHeaders) {
                                ProviderModelEditMath.parseHeadersText(headersText)
                            } else null,
                        )
                        onSave(
                            pref,
                            contextText.toIntOrNull() ?: 0,
                            outputText.toIntOrNull() ?: 0,
                            compactText.toIntOrNull() ?: 0,
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                    modifier = Modifier.weight(1.4f),
                ) {
                    Text("保存模型设置", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ProviderAdvancedTabBody(
    provider: ProviderItem,
    pluginSub: PluginSubItem?,
    busy: Boolean,
    api: com.magpie.mobile.data.MagpieApiClient,
    onTogglePluginOption: (String, Boolean) -> Unit,
    onSaveAdvanced: (suspend () -> com.magpie.mobile.data.ProvidersResponse) -> Unit,
) {
    val c = MagpieTheme.colors

    var displayName by remember(provider.id) { mutableStateOf(provider.displayName.ifBlank { provider.name }) }
    var newApiKey by remember(provider.id) { mutableStateOf("") }
    var chatUrl by remember(provider.id) { mutableStateOf(provider.chat) }
    var responsesUrl by remember(provider.id) { mutableStateOf(provider.responses) }
    var anthropicUrl by remember(provider.id) { mutableStateOf(provider.anthropic) }
    var geminiUrl by remember(provider.id) { mutableStateOf(provider.gemini) }
    var modelsUrl by remember(provider.id) { mutableStateOf(provider.modelsURL) }
    var balanceUrl by remember(provider.id) { mutableStateOf(provider.balanceURL) }
    var listOff by remember(provider.id) { mutableStateOf(provider.listOff) }

    var globalContext by remember(provider.id) {
        mutableStateOf((provider.contexts["*"] ?: 0).let { if (it > 0) it.toString() else "" })
    }
    var globalOutput by remember(provider.id) {
        mutableStateOf((provider.outputs["*"] ?: 0).let { if (it > 0) it.toString() else "" })
    }
    var priceRate by remember(provider.id) {
        mutableStateOf(if (provider.priceRate > 0.0) provider.priceRate.toString() else "")
    }
    var countFree by remember(provider.id) { mutableStateOf(provider.countFree) }
    var maxConcurrency by remember(provider.id) {
        mutableStateOf(provider.maxConcurrency?.takeIf { it > 0 }?.toString().orEmpty())
    }
    var maxRpm by remember(provider.id) {
        mutableStateOf(if (provider.maxRPM > 0) provider.maxRPM.toString() else "")
    }
    var firstToken by remember(provider.id) {
        mutableStateOf(if (provider.firstToken > 0) provider.firstToken.toString() else "")
    }
    var streamMode by remember(provider.id) {
        mutableStateOf(
            when {
                provider.streamOff -> StreamModeChoice.STREAM_OFF
                provider.streamOnly -> StreamModeChoice.STREAM_ONLY
                else -> StreamModeChoice.DEFAULT
            },
        )
    }
    var replayReasoning by remember(provider.id) { mutableStateOf(provider.replayReasoning) }
    var passErrors by remember(provider.id) { mutableStateOf(provider.passErrors) }
    var unlisted by remember(provider.id) { mutableStateOf(provider.unlisted) }
    var unredacted by remember(provider.id) { mutableStateOf(provider.unredacted) }
    var proxy by remember(provider.id) { mutableStateOf(provider.proxy) }
    var http1 by remember(provider.id) { mutableStateOf(provider.http1) }
    var insecureTls by remember(provider.id) { mutableStateOf(provider.insecureTLS) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Plugin-provided options (kept seamlessly alongside Magpie's full controls!)
        val pluginOpts = pluginSub?.options.orEmpty()
        if (pluginOpts.isNotEmpty()) {
            SectionHeaderText("插件自带选项")
            MagpieCard(cornerRadius = 18.dp) {
                pluginOpts.forEachIndexed { idx, opt ->
                    if (idx > 0) MagpieCardDivider(indentStart = 14.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(opt.labelZh(), color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            val desc = opt.descriptionZh()
                            if (desc.isNotBlank()) {
                                Text(desc, color = c.muted, fontSize = 11.5.sp)
                            }
                        }
                        Switch(
                            checked = opt.on,
                            onCheckedChange = { onTogglePluginOption(opt.key, it) },
                            enabled = !busy,
                            colors = magpieSwitchColors(),
                        )
                    }
                }
            }
        }

        SectionHeaderText(if (provider.isSubscription) "名称与全局默认" else "中转站 / 接口端点与密钥")
        MagpieCard(cornerRadius = 18.dp) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("显示名称", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!provider.isSubscription) {
                    OutlinedTextField(
                        value = newApiKey,
                        onValueChange = { newApiKey = it },
                        label = {
                            val masked = provider.key.masked.ifBlank { "未设置" }
                            Text("更新 API Key（留空保持当前 $masked）", fontSize = 12.sp)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = chatUrl,
                        onValueChange = { chatUrl = it },
                        label = { Text("OpenAI Chat URL（如 https://relay/v1）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = responsesUrl,
                        onValueChange = { responsesUrl = it },
                        label = { Text("OpenAI Responses URL（可选）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = anthropicUrl,
                        onValueChange = { anthropicUrl = it },
                        label = { Text("Anthropic Base URL（可选，不含 /v1）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = geminiUrl,
                        onValueChange = { geminiUrl = it },
                        label = { Text("Gemini Base URL（可选，如 .../v1beta）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = modelsUrl,
                        onValueChange = { modelsUrl = it },
                        label = { Text("自定义模型列表 URL（可选）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = balanceUrl,
                        onValueChange = { balanceUrl = it },
                        label = { Text("余额查询 URL（可选）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = globalContext,
                        onValueChange = { globalContext = it.filter(Char::isDigit) },
                        label = { Text("全局默认上下文", fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = globalOutput,
                        onValueChange = { globalOutput = it.filter(Char::isDigit) },
                        label = { Text("全局默认输出上限", fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        SectionHeaderText("中转站计费、并发与流式控制")
        MagpieCard(cornerRadius = 18.dp) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = priceRate,
                        onValueChange = { priceRate = it },
                        label = { Text("价格倍率 (如 0.5)", fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = maxConcurrency,
                        onValueChange = { maxConcurrency = it.filter(Char::isDigit) },
                        label = { Text("并发上限", fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = maxRpm,
                        onValueChange = { maxRpm = it.filter(Char::isDigit) },
                        label = { Text("每分钟 RPM 上限", fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = firstToken,
                        onValueChange = { firstToken = it.filter(Char::isDigit) },
                        label = { Text("首字超时 (秒)", fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    )
                }

                if (!provider.isSubscription) {
                    Text("上游流式模式", color = c.muted, fontSize = 12.sp)
                    SegmentedControl(
                        options = StreamModeChoice.entries.map { it to it.label },
                        selected = streamMode,
                        onSelect = { streamMode = it },
                        compact = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = proxy,
                    onValueChange = { proxy = it },
                    label = { Text("独立代理（留空跟随全局，direct 为直连，或 http/socks5 地址）", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        MagpieCard(cornerRadius = 18.dp) {
            if (!provider.isSubscription) {
                SwitchRow("不拉取上游列表（仅用手动添加模型）", "适合中转站或火山方舟接入点 ID", listOff) { listOff = it }
                MagpieCardDivider(indentStart = 14.dp)
            }
            SwitchRow("所有模型计为免费", "在「免费优先 / 最低价」路由策略中优先使用", countFree) { countFree = it }
            MagpieCardDivider(indentStart = 14.dp)
            SwitchRow("回传思考内容 (replayReasoning)", "在 Chat 协议多轮工具调用中保留 reasoning_content", replayReasoning) { replayReasoning = it }
            if (!provider.isSubscription) {
                MagpieCardDivider(indentStart = 14.dp)
                SwitchRow("透传上游原始错误 (passErrors)", "不重试、不降级，将上游状态码与报错直接返回 Agent", passErrors) { passErrors = it }
            }
            MagpieCardDivider(indentStart = 14.dp)
            SwitchRow("仅通过路由组暴露 (unlisted)", "不在 Agent 全局模型列表中单独列出", unlisted) { unlisted = it }
            MagpieCardDivider(indentStart = 14.dp)
            SwitchRow("跳过隐私脱敏 (unredacted)", "本地或可信中转站免脱敏直发", unredacted) { unredacted = it }
            if (provider.takesHTTP1 || !provider.isSubscription) {
                MagpieCardDivider(indentStart = 14.dp)
                SwitchRow("强制使用 HTTP/1.1", "解决部分反代/中转站 HTTP/2 断流问题", http1) { http1 = it }
            }
            if (provider.takesInsecureTLS || (!provider.isSubscription && provider.preset.isBlank())) {
                MagpieCardDivider(indentStart = 14.dp)
                SwitchRow("忽略 HTTPS 证书校验", "仅用于内网自签名证书中转站或本地部署", insecureTls) { insecureTls = it }
            }
        }

        Button(
            onClick = {
                onSaveAdvanced {
                    val nextContexts = provider.contexts.toMutableMap().apply {
                        val v = globalContext.toIntOrNull() ?: 0
                        if (v > 0) put("*", v) else remove("*")
                    }
                    val nextOutputs = provider.outputs.toMutableMap().apply {
                        val v = globalOutput.toIntOrNull() ?: 0
                        if (v > 0) put("*", v) else remove("*")
                    }
                    val cc = maxConcurrency.toIntOrNull()
                    api.saveProviderConfig(
                        base = provider,
                        name = if (provider.isSubscription) provider.name else displayName.ifBlank { provider.name },
                        displayName = if (provider.isSubscription) displayName else null,
                        apiKey = newApiKey,
                        chat = if (provider.isSubscription) provider.chat else chatUrl,
                        responses = if (provider.isSubscription) provider.responses else responsesUrl,
                        anthropic = if (provider.isSubscription) provider.anthropic else anthropicUrl,
                        gemini = if (provider.isSubscription) provider.gemini else geminiUrl,
                        modelsURL = if (provider.isSubscription) provider.modelsURL else modelsUrl,
                        balanceURL = if (provider.isSubscription) provider.balanceURL else balanceUrl,
                        listOff = if (!provider.isSubscription) listOff else null,
                        unlisted = unlisted,
                        unredacted = unredacted,
                        countFree = countFree,
                        proxy = proxy,
                        priceRate = priceRate.trim().toDoubleOrNull() ?: 0.0,
                        maxConcurrency = cc,
                        clearMaxConcurrency = cc == null && provider.maxConcurrency != null,
                        maxRPM = maxRpm.toIntOrNull() ?: 0,
                        firstToken = firstToken.toIntOrNull() ?: 0,
                        replayReasoning = replayReasoning,
                        passErrors = if (!provider.isSubscription) passErrors else null,
                        streamOff = if (!provider.isSubscription) streamMode == StreamModeChoice.STREAM_OFF else null,
                        streamOnly = if (!provider.isSubscription) streamMode == StreamModeChoice.STREAM_ONLY else null,
                        http1 = if (provider.takesHTTP1 || !provider.isSubscription) http1 else null,
                        insecureTLS = if (provider.takesInsecureTLS || (!provider.isSubscription && provider.preset.isBlank())) insecureTls else null,
                        contexts = nextContexts,
                        outputs = nextOutputs,
                    )
                }
            },
            enabled = !busy,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text(if (busy) "保存中…" else "保存供应商设置", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = c.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = magpieSwitchColors(),
        )
    }
}

@Composable
private fun AddCustomModelsDialog(
    busy: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var input by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.card,
        title = { Text("手动添加模型 ID", color = c.fg, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "适用于中转站未列出模型、自定义部署/接入点 ID 或订阅隐藏模型；多个 ID 可用逗号或换行分隔。",
                    color = c.muted,
                    fontSize = 12.5.sp,
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text("例如：claude-sonnet-4-6, gpt-5.3-codex", fontSize = 12.5.sp) },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(input) }, enabled = !busy) {
                Text("添加并暴露", color = c.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = c.muted)
            }
        },
    )
}
