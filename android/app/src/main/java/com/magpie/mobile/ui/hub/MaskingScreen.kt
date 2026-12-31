package com.magpie.mobile.ui.hub

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.MaskingPreviewResponse
import com.magpie.mobile.data.MaskingSummaryResponse
import com.magpie.mobile.data.SettingsSummary
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.PillBadge
import com.magpie.mobile.ui.components.ScreenHeader
import com.magpie.mobile.ui.components.SectionHeaderText
import com.magpie.mobile.ui.components.magpieSwitchColors
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive

/**
 * Pure-native Privacy Masking screen (no WebView redirect):
 * - 7-day stats summary
 * - Master toggle
 * - Native inline live preview tester via POST /api/masking/preview
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaskingScreen(
    app: MagpieApplication,
    status: DaemonStatus,
    onBack: (() -> Unit)? = null,
) {
    val c = MagpieTheme.colors
    val scope = rememberCoroutineScope()
    val cache = app.uiCache

    var summary by remember { mutableStateOf(cache.maskingSummary) }
    var settings by remember { mutableStateOf(cache.settingsSummary) }
    var loading by remember { mutableStateOf(false) }
    var updating by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }

    var previewInput by remember { mutableStateOf("Contact me at alice@example.com with key sk-proj-1234567890abcdef") }
    var previewResult by remember { mutableStateOf<MaskingPreviewResponse?>(null) }
    var previewBusy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val gatewayReady = status.phase == DaemonPhase.RUNNING
    val preloadVersion by app.preloader.preloadVersion.collectAsState()

    LaunchedEffect(preloadVersion) {
        if (preloadVersion > 0L) {
            cache.maskingSummary?.let { summary = it }
            cache.settingsSummary?.let { settings = it }
        }
    }

    LaunchedEffect(gatewayReady, refreshTick) {
        if (!gatewayReady) return@LaunchedEffect
        if (refreshTick == 0 && cache.maskingLoaded && summary != null && settings != null && app.preloader.isFresh()) {
            return@LaunchedEffect
        }
        loading = true
        errorMsg = null
        try {
            safeSuspendCatching {
                val s = app.api.getMaskingSummary(7)
                val cfg = app.api.getSettings()
                summary = s
                settings = cfg
                cache.maskingSummary = s
                cache.maskingOff = cfg.maskingOff
                cache.maskingLoaded = true
            }.onFailure { errorMsg = it.message }
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.canvas),
    ) {
        ScreenHeader(
            title = "隐私脱敏",
            leading = onBack?.let { back ->
                {
                    IconButton(onClick = back, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回", tint = c.fg)
                    }
                }
            },
            actions = {
                IconButton(onClick = { refreshTick++ }, enabled = gatewayReady && !loading, modifier = Modifier.size(38.dp)) {
                    if (loading) CircularProgressIndicator(strokeWidth = 2.dp, color = c.accent, modifier = Modifier.size(16.dp))
                    else Icon(Icons.Outlined.Refresh, contentDescription = "刷新", tint = c.fg2, modifier = Modifier.size(20.dp))
                }
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!errorMsg.isNullOrBlank()) {
                item {
                    MagpieCard(backgroundColor = c.redSoft, cornerRadius = 16.dp) {
                        Text(errorMsg.orEmpty(), color = c.red, fontSize = 12.5.sp, modifier = Modifier.padding(14.dp))
                    }
                }
            }

            val s = summary ?: MaskingSummaryResponse()

            item {
                MagpieCard(cornerRadius = 22.dp) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = c.green, modifier = Modifier.size(22.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("近 7 天已脱敏", color = c.muted, fontSize = 12.5.sp)
                                Text(
                                    text = "${s.n} 次",
                                    color = c.fg,
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                )
                            }
                            Switch(
                                checked = settings?.redact == true,
                                onCheckedChange = { enabled ->
                                    updating = true
                                    scope.launch {
                                        safeSuspendCatching { settings = app.api.updateSettings(mapOf("redact" to JsonPrimitive(enabled))) }
                                            .onFailure { errorMsg = it.message }
                                        updating = false
                                    }
                                },
                                enabled = gatewayReady && settings != null && !updating,
                                colors = magpieSwitchColors(),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        MagpieCardDivider()
                        Spacer(Modifier.height(12.dp))
                        Row(modifier = Modifier.fillMaxWidth()) {
                            StatCol("不同值", s.distinct.toString(), Modifier.weight(1f))
                            StatCol("请求数", s.requests.toString(), Modifier.weight(1f))
                            StatCol("已回填", s.putBack.toString(), Modifier.weight(1f))
                            StatCol("拦截", s.blocked.toString(), Modifier.weight(1f))
                        }
                    }
                }
            }

            if (s.kinds.isNotEmpty()) {
                item {
                    SectionHeaderText("脱敏类别")
                    MagpieCard(cornerRadius = 20.dp) {
                        FlowRow(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            s.kinds.forEach { k ->
                                PillBadge("${k.name} · ${k.n}", mono = true)
                            }
                        }
                    }
                }
            }

            // Native redaction live preview (replaces old Web Console button!)
            item {
                SectionHeaderText("实时脱敏测试")
                MagpieCard(cornerRadius = 20.dp) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("输入一段包含邮箱、手机号或 API Key 的文本，验证转发上游前的实际脱敏效果。", color = c.muted, fontSize = 12.5.sp)
                        OutlinedTextField(
                            value = previewInput,
                            onValueChange = { previewInput = it },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Button(
                            onClick = {
                                previewBusy = true
                                scope.launch {
                                    safeSuspendCatching { app.api.previewMasking(previewInput) }
                                        .onSuccess { previewResult = it }
                                        .onFailure { errorMsg = it.message }
                                    previewBusy = false
                                }
                            },
                            enabled = gatewayReady && !previewBusy && previewInput.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = c.primaryBtn, contentColor = c.onPrimaryBtn),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (previewBusy) "测试中…" else "预览脱敏结果", fontSize = 13.5.sp)
                        }
                        previewResult?.let { res ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.card2)
                                    .padding(12.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (res.hits.isEmpty()) "未命中敏感规则" else "命中 ${res.hits.size} 处敏感信息",
                                        color = if (res.hits.isEmpty()) c.muted else c.green,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(res.text, color = c.fg, fontSize = 12.sp, fontFamily = MagpieMono)
                                }
                            }
                        }
                    }
                }
            }

            if (s.values.isNotEmpty()) {
                item {
                    SectionHeaderText("近期脱敏记录")
                    MagpieCard(cornerRadius = 20.dp) {
                        s.values.take(15).forEachIndexed { idx, v ->
                            if (idx > 0) MagpieCardDivider(indentStart = 16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(v.kind.ifBlank { "MASK" }, color = c.fg, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                    Text(
                                        v.head.ifBlank { v.p.ifBlank { "***" } },
                                        color = c.muted,
                                        fontSize = 11.5.sp,
                                        fontFamily = MagpieMono,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text("${v.n} 次", color = c.fg2, fontSize = 12.5.sp, fontFamily = MagpieMono)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCol(label: String, value: String, modifier: Modifier = Modifier) {
    val c = MagpieTheme.colors
    Column(modifier = modifier) {
        Text(value, color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
        Text(label, color = c.muted, fontSize = 11.5.sp)
    }
}
