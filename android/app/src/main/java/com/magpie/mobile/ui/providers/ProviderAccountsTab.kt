package com.magpie.mobile.ui.providers

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PauseCircleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.data.CheckinResultItem
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.data.ProviderKeyListItem
import com.magpie.mobile.data.ProviderLoginItem
import com.magpie.mobile.data.SubscriptionQuotaItem
import com.magpie.mobile.plugins.QuotaPaceMath
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme

private val ROUTING_CHOICES = listOf(
    "smart" to "智能 Smart",
    "order" to "按顺序",
    "rotate" to "轮询",
    "usage" to "最少使用",
    "pace" to "临期优先",
)

/**
 * Full Desktop-Magpie-style Account & Multi-Key Pool management tab inside [ProviderModelsScreen]:
 * - Subscription / Proxy Plugin providers: live account list, plan chips, per-account concurrency,
 *   active/pause/switch controls, live quota & error status, daily Check-in Now (立即签到),
 *   usage cap %, alias rename, remove account, multi-account routing strategy, and "+ 添加另一个账号".
 * - API Key / Relay providers: multi-key pool management (add/bulk-import/switch/pause/rename/remove),
 *   per-key concurrency, routing strategy, and relay daily check-in when supported.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProviderAccountsTabBody(
    provider: ProviderItem,
    pluginSub: PluginSubItem?,
    loginQuotas: List<SubscriptionQuotaItem>,
    quotasLoading: Boolean = false,
    busy: Boolean,
    checkingInKey: String?,
    onAddAnotherAccount: () -> Unit,
    onRefreshAccount: (String) -> Unit,
    onLoginAction: (action: String, agent: String, user: String, first: Boolean) -> Unit,
    onRenameAccount: (account: String, alias: String) -> Unit,
    onSetConcurrency: (account: String, limit: Int) -> Unit,
    onSetAccountCap: (account: String, capPercent: Double) -> Unit,
    onSetRouting: (routing: String) -> Unit,
    onCheckinAccount: (by: String, key: String, label: String) -> Unit,
    onToggleAutoCheckin: (key: String, on: Boolean) -> Unit = { _, _ -> },
    onCheckinRelay: () -> Unit,
    onAddApiKeys: (name: String, rawKeys: String, bulk: Boolean) -> Unit,
    onKeyAction: (action: String, ref: String, name: String) -> Unit,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current

    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // account/ref -> currentName
    var renameIsKey by remember { mutableStateOf(false) }
    var concurrencyTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var capTarget by remember { mutableStateOf<Pair<String, Double>?>(null) }
    var removeAccountTarget by remember { mutableStateOf<Pair<String, String>?>(null) } // agent -> user
    var removeKeyTarget by remember { mutableStateOf<ProviderKeyListItem?>(null) }
    var showAddKeyDialog by remember { mutableStateOf(false) }

    val agentId = provider.account?.agent?.ifBlank { provider.id } ?: provider.id
    val logins = remember(provider.account, provider.off, provider.id) {
        val list = provider.account?.logins.orEmpty()
        if (list.isNotEmpty()) list
        else {
            val acct = provider.account
            if (acct != null && acct.user.isNotBlank()) {
                listOf(
                    ProviderLoginItem(
                        agent = acct.agent.ifBlank { provider.id },
                        user = acct.user,
                        plan = acct.plan,
                        active = true,
                        on = !provider.off,
                    ),
                )
            } else emptyList()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Website shortcut (mirrors desktop header's zcode.z.ai ↗)
        if (provider.website.isNotBlank()) {
            item(key = "website") {
                val url = if (provider.website.startsWith("http")) provider.website else "https://${provider.website}"
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = provider.website.removePrefix("https://").removePrefix("http://").trimEnd('/'),
                        color = c.accent,
                        fontSize = 12.5.sp,
                        fontFamily = MagpieMono,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        if (provider.isSubscription) {
            item(key = "accounts-section") {
                SectionHeaderText("账号 (${logins.size})")
            }

            item(key = "accounts-card") {
                MagpieCard(cornerRadius = 20.dp) {
                    if (logins.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("尚未登录账号", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Text("点击下方按钮登录首个订阅账号，支持添加多个账号自动轮换容灾。", color = c.muted, fontSize = 12.sp)
                        }
                    } else {
                        logins.forEachIndexed { idx, login ->
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                            val keyLower = login.user.lowercase()
                            val shownName = provider.accountNames[keyLower]?.takeIf { it.isNotBlank() }
                                ?: provider.accountUsers[keyLower]?.takeIf { it.isNotBlank() }
                                ?: provider.accountSeats[keyLower]?.takeIf { it.isNotBlank() }
                                ?: login.user
                            val matchedQuota = loginQuotas.firstOrNull { q ->
                                (q.accountKey.isNotBlank() && q.accountKey.equals(login.user, ignoreCase = true)) ||
                                    q.user.equals(login.user, ignoreCase = true) ||
                                    q.user.equals(shownName, ignoreCase = true) ||
                                    (logins.size == 1 && (
                                        q.provider.equals(provider.id, ignoreCase = true) ||
                                            q.provider.equals(agentId, ignoreCase = true) ||
                                            q.name.equals(provider.label, ignoreCase = true)
                                        ))
                            }
                            val ownConc = provider.accountConcurrency[keyLower] ?: 0
                            val effectiveConc = when {
                                ownConc > 0 -> ownConc
                                (provider.maxConcurrency ?: 0) > 0 -> provider.maxConcurrency!!
                                provider.pluginConcurrency > 0 -> provider.pluginConcurrency
                                else -> 0
                            }
                            val capPct = provider.accountCaps[keyLower] ?: 0.0
                            val isUsing = login.active && login.on && !login.paused

                            AccountEntryRow(
                                login = login,
                                shownName = shownName,
                                quota = matchedQuota,
                                quotasLoading = quotasLoading,
                                concurrency = effectiveConc,
                                capPct = capPct,
                                isUsing = isUsing,
                                multipleAccounts = logins.size > 1,
                                busy = busy,
                                checkingIn = checkingInKey != null && checkingInKey == matchedQuota?.checkinKey,
                                onToggleOn = {
                                    val nextAction = if (login.on && !login.paused) "off" else "on"
                                    onLoginAction(nextAction, login.agent.ifBlank { agentId }, login.user, false)
                                },
                                onSetActive = {
                                    onLoginAction("switch", login.agent.ifBlank { agentId }, login.user, true)
                                },
                                onRefresh = { onRefreshAccount(login.user) },
                                onEditConcurrency = { concurrencyTarget = login.user to ownConc },
                                onEditRename = {
                                    renameIsKey = false
                                    renameTarget = login.user to (provider.accountNames[keyLower] ?: "")
                                },
                                onEditCap = { capTarget = login.user to capPct },
                                onCheckin = {
                                    val q = matchedQuota
                                    if (q != null && q.checkinKey.isNotBlank()) {
                                        onCheckinAccount(q.checkinBy, q.checkinKey, shownName)
                                    }
                                },
                                onToggleAutoCheckin = { nextOn ->
                                    val q = matchedQuota
                                    if (q != null && q.checkinKey.isNotBlank()) {
                                        onToggleAutoCheckin(q.checkinKey, nextOn)
                                    }
                                },
                                onRemove = {
                                    removeAccountTarget = login.agent.ifBlank { agentId } to login.user
                                },
                            )
                        }
                    }

                    // Bottom "+ 添加另一个 <供应商> 账号" row — mirrors Desktop Magpie ZCode modal!
                    if (pluginSub?.single != true || logins.isEmpty()) {
                        MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy, onClick = onAddAnotherAccount)
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.AddCircleOutline,
                                contentDescription = null,
                                tint = c.fg,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (logins.isEmpty()) "登录 ${provider.label} 账号" else "添加另一个 ${provider.label} 账号",
                                color = c.fg,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }

            // Running mode note (mirrors "运行方式：社区 ZCode 插件，沿用你在这里的账号。")
            if (pluginSub != null || provider.move?.state == "plugin") {
                item(key = "run-mode") {
                    MagpieCard(backgroundColor = c.card2, cornerRadius = 16.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("运行方式", color = c.muted, fontSize = 12.5.sp, modifier = Modifier.width(68.dp))
                            Text(
                                text = "社区 ${provider.label} 插件，沿用你在这里的账号与模型设置。",
                                color = c.fg2,
                                fontSize = 12.5.sp,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (logins.size > 1) {
                item(key = "routing-strategy") {
                    RoutingStrategyCard(
                        current = provider.routing.ifBlank { "smart" },
                        busy = busy,
                        onPick = onSetRouting,
                    )
                }
            }
        } else {
            // API Key / Relay multi-key pool management
            val keys = provider.keyList
            item(key = "keys-section") {
                SectionHeaderText("API 密钥池 (${keys.size.coerceAtLeast(if (provider.key.set) 1 else 0)})")
            }

            item(key = "keys-card") {
                MagpieCard(cornerRadius = 20.dp) {
                    if (keys.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Key, contentDescription = null, tint = c.fg2, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (provider.key.set) "默认主密钥" else "未设置 API Key",
                                    color = c.fg,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                                if (provider.key.masked.isNotBlank()) {
                                    Text(provider.key.masked, color = c.muted, fontSize = 12.sp, fontFamily = MagpieMono)
                                }
                            }
                            if (provider.key.set) {
                                PillBadge("使用中", bg = c.greenSoft, fg = c.green)
                            }
                        }
                    } else {
                        keys.forEachIndexed { idx, item ->
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                            val ownConc = provider.accountConcurrency[item.id] ?: 0
                            ApiKeyEntryRow(
                                item = item,
                                concurrency = ownConc.takeIf { it > 0 } ?: (provider.maxConcurrency ?: 0),
                                multipleKeys = keys.size > 1,
                                busy = busy,
                                onToggleOn = { onKeyAction(if (item.on) "off" else "on", item.id, "") },
                                onSetActive = { onKeyAction("use", item.id, "") },
                                onEditConcurrency = { concurrencyTarget = item.id to ownConc },
                                onRename = {
                                    renameIsKey = true
                                    renameTarget = item.id to item.name
                                },
                                onRemove = { removeKeyTarget = item },
                            )
                        }
                    }

                    MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !busy) { showAddKeyDialog = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.AddCircleOutline, contentDescription = null, tint = c.fg, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("添加 / 批量导入 API Key", color = c.fg, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }

                    if (provider.takesCheckin) {
                        MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !busy, onClick = onCheckinRelay)
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.EventAvailable, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Text("中转站立即签到", color = c.accent, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            if (keys.size > 1) {
                item(key = "key-routing-strategy") {
                    RoutingStrategyCard(
                        current = provider.routing.ifBlank { "smart" },
                        busy = busy,
                        onPick = onSetRouting,
                    )
                }
            }
        }
    }

    // Rename Account / Key Dialog
    renameTarget?.let { (ref, current) ->
        var text by remember(ref) { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = c.sheet,
            title = { Text(if (renameIsKey) "重命名 API Key" else "设置账号备注名", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("例如：主号 / 团队号（留空恢复默认）", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    renameTarget = null
                    if (renameIsKey) onKeyAction("rename", ref, text)
                    else onRenameAccount(ref, text)
                }) {
                    Text("保存", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("取消", color = c.muted) }
            },
        )
    }

    // Per-account Concurrency Dialog
    concurrencyTarget?.let { (accountRef, currentLimit) ->
        var limitText by remember(accountRef) {
            mutableStateOf(if (currentLimit > 0) currentLimit.toString() else "")
        }
        AlertDialog(
            onDismissRequest = { concurrencyTarget = null },
            containerColor = c.sheet,
            title = { Text("单账号并发上限", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("限制该账号同时发往上游的最大并发请求数；填 0 或留空跟随供应商默认。", color = c.muted, fontSize = 12.5.sp)
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it.filter(Char::isDigit) },
                        label = { Text("并发数（如 3）", fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    concurrencyTarget = null
                    onSetConcurrency(accountRef, limitText.toIntOrNull() ?: 0)
                }) {
                    Text("保存", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { concurrencyTarget = null }) { Text("取消", color = c.muted) }
            },
        )
    }

    // Per-account Usage Cap % Dialog
    capTarget?.let { (accountRef, currentCap) ->
        var capText by remember(accountRef) {
            mutableStateOf(if (currentCap > 0.0) currentCap.toInt().toString() else "")
        }
        AlertDialog(
            onDismissRequest = { capTarget = null },
            containerColor = c.sheet,
            title = { Text("账号用量上限 (%)", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("当额度消耗达到此百分比时自动停止路由至该账号（保留余量给主力设备）；留空或 0 表示不限制。", color = c.muted, fontSize = 12.5.sp)
                    OutlinedTextField(
                        value = capText,
                        onValueChange = { capText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = { Text("例如 80（表示用到 80% 停用）", fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    capTarget = null
                    onSetAccountCap(accountRef, capText.toDoubleOrNull() ?: 0.0)
                }) {
                    Text("保存", color = c.accent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { capTarget = null }) { Text("取消", color = c.muted) }
            },
        )
    }

    // Confirm Remove Account
    removeAccountTarget?.let { (agent, user) ->
        AlertDialog(
            onDismissRequest = { removeAccountTarget = null },
            containerColor = c.sheet,
            title = { Text("移除此账号？", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = { Text("将从 Magpie 移除账号「$user」的本地登录态，不影响上游平台本身。", color = c.muted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    removeAccountTarget = null
                    onLoginAction("forget", agent, user, false)
                }) {
                    Text("移除", color = c.red, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { removeAccountTarget = null }) { Text("取消", color = c.muted) }
            },
        )
    }

    // Confirm Remove Key
    removeKeyTarget?.let { k ->
        AlertDialog(
            onDismissRequest = { removeKeyTarget = null },
            containerColor = c.sheet,
            title = { Text("移除此 API Key？", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = { Text("确定移除「${k.name.ifBlank { k.masked }}」？", color = c.muted, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    removeKeyTarget = null
                    onKeyAction("remove", k.id, "")
                }) {
                    Text("移除", color = c.red, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { removeKeyTarget = null }) { Text("取消", color = c.muted) }
            },
        )
    }

    // Add / Bulk Import API Key Dialog
    if (showAddKeyDialog) {
        var keyName by remember { mutableStateOf("") }
        var keyValue by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddKeyDialog = false },
            containerColor = c.sheet,
            title = { Text("添加 API Key", color = c.fg, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("支持单个添加或每行粘贴一个 Key 批量导入，网关将自动在多 Key 间容灾轮换。", color = c.muted, fontSize = 12.sp)
                    OutlinedTextField(
                        value = keyName,
                        onValueChange = { keyName = it },
                        label = { Text("备注名（单个 Key 可选）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = keyValue,
                        onValueChange = { keyValue = it },
                        label = { Text("API Key（多个可换行或逗号分隔）", fontSize = 12.sp) },
                        minLines = 2,
                        maxLines = 5,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = keyValue.trim()
                        if (trimmed.isEmpty()) {
                            Toast.makeText(context, "请粘贴 API Key", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val bulk = trimmed.contains('\n') || trimmed.contains(',')
                        showAddKeyDialog = false
                        onAddApiKeys(keyName.trim(), trimmed, bulk)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = c.ink, contentColor = c.onInk),
                ) {
                    Text("添加")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddKeyDialog = false }) { Text("取消", color = c.muted) }
            },
        )
    }
}

@Composable
private fun AccountEntryRow(
    login: ProviderLoginItem,
    shownName: String,
    quota: SubscriptionQuotaItem?,
    quotasLoading: Boolean = false,
    concurrency: Int,
    capPct: Double,
    isUsing: Boolean,
    multipleAccounts: Boolean,
    busy: Boolean,
    checkingIn: Boolean,
    onToggleOn: () -> Unit,
    onSetActive: () -> Unit,
    onRefresh: () -> Unit,
    onEditConcurrency: () -> Unit,
    onEditRename: () -> Unit,
    onEditCap: () -> Unit,
    onCheckin: () -> Unit,
    onToggleAutoCheckin: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val c = MagpieTheme.colors
    val isOn = login.on && !login.paused
    val planText = login.plan.ifBlank { quota?.plan.orEmpty() }
    val checkedToday = quota?.checkin?.outcome == "claimed" || quota?.checkin?.outcome == "done"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Line 1: [✓] Name · Plan · Balance  |  Status/Switch (single crisp flat row!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isOn) c.ink else c.pill)
                    .clickable(enabled = !busy, onClick = onToggleOn),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isOn) Icons.Outlined.Check else Icons.Outlined.PauseCircleOutline,
                    contentDescription = if (isOn) "已启用" else "已暂停",
                    tint = if (isOn) c.onInk else c.muted,
                    modifier = Modifier.size(14.dp),
                )
            }
            Spacer(Modifier.width(9.dp))
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = shownName,
                    color = if (isOn) c.fg else c.muted,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (planText.isNotBlank()) {
                    PillBadge(planText)
                }
                if (!quota?.balance.isNullOrBlank()) {
                    PillBadge(quota!!.balance, bg = c.greenSoft, fg = c.green, mono = true)
                }
            }
            Spacer(Modifier.width(6.dp))
            if (isUsing) {
                PillBadge("使用中", bg = c.greenSoft, fg = c.green)
            } else if (multipleAccounts) {
                Surface(
                    shape = CircleShape,
                    color = c.accentSoft,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !busy, onClick = onSetActive),
                ) {
                    Text(
                        text = "设为首选",
                        color = c.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            } else {
                PillBadge("已暂停", bg = c.pill, fg = c.muted)
            }
        }

        // Line 2: Account quota windows (same rich details as 用量 → 限制) & check-in status
        val statusError = login.lapsed.ifBlank { quota?.error.orEmpty() }
        if (statusError.isNotBlank()) {
            Text(
                text = statusError,
                color = c.amber,
                fontSize = 11.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 33.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(c.amberSoft)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
        if (quota != null && (quota.windows.isNotEmpty() || (quota.checkin != null && quota.checkin.outcome.isNotBlank()))) {
            Column(
                modifier = Modifier
                    .padding(start = 33.dp, end = 36.dp)
                    .widthIn(max = 264.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val ci = quota.checkin
                if (ci != null && ci.outcome.isNotBlank()) {
                    val ciLine = buildString {
                        when (ci.outcome) {
                            "claimed", "done" -> {
                                append("今日已签到")
                                if (ci.credit.isNotBlank()) append(" +${ci.credit}")
                                if (ci.streak > 0) append(" · 连签 ${ci.streak} 天")
                            }
                            "ineligible" -> append("暂不符合签到条件")
                            "inactive" -> append("暂无签到活动")
                            "captcha" -> append("需验证码手动签到")
                            "own-app" -> append("需在官方 App 内签到")
                            else -> append(ci.msg.ifBlank { "签到状态：${ci.outcome}" })
                        }
                    }
                    Text(
                        text = ciLine,
                        color = if (checkedToday) c.green else c.muted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                quota.windows.forEach { w ->
                    val meter = QuotaPaceMath.compute(w)
                    val pct = meter.remainingPercent.toInt().coerceIn(0, 100)
                    val qColor = when {
                        pct <= 10 -> c.red
                        pct <= 25 -> c.amber
                        else -> c.quotaFill
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = w.name.ifBlank { "额度" },
                                color = c.fg2,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = meter.rightLabel,
                                color = c.fg,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = MagpieMono,
                                maxLines = 1,
                            )
                        }
                        if (!meter.isTextOnly) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(c.quotaTrack),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((pct / 100f).coerceIn(0.03f, 1f))
                                        .clip(CircleShape)
                                        .background(qColor),
                                )
                            }
                        }
                        if (meter.resetCaptionZh.isNotBlank()) {
                            Text(
                                text = "↻ ${meter.resetCaptionZh}",
                                color = c.muted,
                                fontSize = 10.5.sp,
                                lineHeight = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        } else if (quotasLoading) {
            Text(
                text = "正在读取账号额度…",
                color = c.muted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(start = 33.dp),
            )
        }

        // Line 3: Single flat horizontal-scroll action bar (NEVER multi-line wrapped!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 33.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (quota != null && quota.checkinKey.isNotBlank()) {
                Surface(
                    shape = CircleShape,
                    color = if (checkedToday) c.greenSoft else c.accentSoft,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !busy && !checkingIn, onClick = onCheckin),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (checkingIn) {
                            CircularProgressIndicator(strokeWidth = 1.6.dp, color = c.accent, modifier = Modifier.size(11.dp))
                        } else {
                            Icon(
                                Icons.Outlined.EventAvailable,
                                contentDescription = null,
                                tint = if (checkedToday) c.green else c.accent,
                                modifier = Modifier.size(12.5.dp),
                            )
                        }
                        Text(
                            text = when {
                                checkingIn -> "签到中"
                                checkedToday -> "今日已签${if (!quota.checkin?.credit.isNullOrBlank()) " +${quota.checkin!!.credit}" else ""}"
                                else -> "立即签到"
                            },
                            color = if (checkedToday) c.green else c.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        val pastDots = quota.checkin?.past.orEmpty().takeLast(6)
                        if (pastDots.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                pastDots.forEach { d ->
                                    val dc = when (d.outcome) {
                                        "claimed", "done" -> c.green
                                        "action_required" -> c.amber
                                        "inactive", "ineligible", "captcha", "own-app" -> c.faint
                                        else -> c.red
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(dc),
                                    )
                                }
                            }
                        }
                    }
                }
                val autoOn = !quota.checkinOff
                Surface(
                    shape = CircleShape,
                    color = if (autoOn) c.pill else c.card2,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !busy) { onToggleAutoCheckin(!autoOn) },
                ) {
                    Text(
                        text = if (autoOn) "自动签到:开" else "自动签到:关",
                        color = if (autoOn) c.fg2 else c.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = c.pill,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !busy, onClick = onEditConcurrency),
            ) {
                Text(
                    text = if (concurrency > 0) "并发 $concurrency" else "并发 不限",
                    color = c.fg2,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Surface(
                shape = CircleShape,
                color = if (capPct > 0.0) c.amberSoft else c.pill,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !busy, onClick = onEditCap),
            ) {
                Text(
                    text = if (capPct > 0.0) "上限 ${capPct.toInt()}%" else "用量上限",
                    color = if (capPct > 0.0) c.amber else c.fg2,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            SmallActionChip(icon = Icons.Outlined.Refresh, label = "刷新", enabled = !busy, onClick = onRefresh)
            SmallActionChip(icon = Icons.Outlined.Edit, label = "改名", enabled = !busy, onClick = onEditRename)
            SmallActionChip(
                icon = Icons.Outlined.DeleteOutline,
                label = "移除",
                tintRed = true,
                enabled = !busy,
                onClick = onRemove,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApiKeyEntryRow(
    item: ProviderKeyListItem,
    concurrency: Int,
    multipleKeys: Boolean,
    busy: Boolean,
    onToggleOn: () -> Unit,
    onSetActive: () -> Unit,
    onEditConcurrency: () -> Unit,
    onRename: () -> Unit,
    onRemove: () -> Unit,
) {
    val c = MagpieTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(if (item.on) c.ink else c.pill)
                    .clickable(enabled = !busy, onClick = onToggleOn),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (item.on) Icons.Outlined.Check else Icons.Outlined.PauseCircleOutline,
                    contentDescription = null,
                    tint = if (item.on) c.onInk else c.muted,
                    modifier = Modifier.size(15.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.name.ifBlank { item.masked.ifBlank { item.id } },
                    color = if (item.on) c.fg else c.muted,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.masked.isNotBlank()) {
                    Text(item.masked, color = c.faint, fontSize = 11.5.sp, fontFamily = MagpieMono)
                }
            }
            if (item.active && item.on) {
                PillBadge("使用中", bg = c.greenSoft, fg = c.green)
            } else if (multipleKeys) {
                Surface(
                    shape = CircleShape,
                    color = c.accentSoft,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(enabled = !busy, onClick = onSetActive),
                ) {
                    Text(
                        text = "设为首选",
                        color = c.accent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 36.dp),
        ) {
            if (item.protocol.isNotBlank()) PillBadge(item.protocol, mono = true)
            Surface(
                shape = CircleShape,
                color = c.pill,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(enabled = !busy, onClick = onEditConcurrency),
            ) {
                Text(
                    text = if (concurrency > 0) "并发 $concurrency" else "并发 不限",
                    color = c.fg2,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            SmallActionChip(icon = Icons.Outlined.Edit, label = "改名", enabled = !busy, onClick = onRename)
            SmallActionChip(
                icon = Icons.Outlined.DeleteOutline,
                label = "移除",
                tintRed = true,
                enabled = !busy,
                onClick = onRemove,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutingStrategyCard(
    current: String,
    busy: Boolean,
    onPick: (String) -> Unit,
) {
    val c = MagpieTheme.colors
    MagpieCard(cornerRadius = 18.dp) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("多账号调度策略", color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ROUTING_CHOICES.forEach { (id, label) ->
                    val selected = current.equals(id, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = { onPick(id) },
                        enabled = !busy,
                        label = { Text(label, fontSize = 11.5.sp) },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp)) }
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
    }
}

@Composable
private fun SmallActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tintRed: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val c = MagpieTheme.colors
    Surface(
        shape = CircleShape,
        color = if (tintRed) c.redSoft else c.pill,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = if (tintRed) c.red else c.fg2, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text(label, color = if (tintRed) c.red else c.fg2, fontSize = 11.5.sp)
        }
    }
}

internal fun formatCheckinToast(res: CheckinResultItem, who: String): String {
    val why = if (res.msg.isNotBlank()) " · ${res.msg}" else ""
    return when (res.outcome) {
        "claimed", "done" -> {
            if (res.outcome == "claimed" && res.asked) {
                buildString {
                    append("签到成功：").append(who)
                    if (res.credit.isNotBlank()) append(" +").append(res.credit)
                    if (res.streak > 0) append("（连签 ${res.streak} 天）")
                }
            } else {
                "$who 今日已签到"
            }
        }
        "ineligible" -> "$who 无签到资格$why"
        "inactive" -> "$who 当前无签到活动$why"
        "captcha" -> "$who 需要验证码$why"
        "action_required" -> "$who 需要手动处理$why"
        "own-app" -> "$who 需在官方 App 内签到$why"
        else -> "$who 签到失败：${res.msg.ifBlank { res.outcome.ifBlank { "未知错误" } }}"
    }
}
