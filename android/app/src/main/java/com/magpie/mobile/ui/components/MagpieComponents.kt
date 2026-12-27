package com.magpie.mobile.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.widget.Toast
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.magpie.mobile.R
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.DaemonStatus
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme

fun copyToClipboard(context: Context, label: String, text: String, toast: String = "已复制") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
}

@Composable
fun MagpieCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = MagpieTheme.colors.card,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = backgroundColor,
        border = BorderStroke(0.8.dp, c.line),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun MagpieCardDivider() {
    HorizontalDivider(
        color = MagpieTheme.colors.line2,
        thickness = 0.8.dp,
    )
}

enum class DotKind { OK, WARN, ERROR, IDLE, LIVE }

/**
 * Colorblind-safe status dot matching Magpie's app.css (--x-mark draws an X for errors).
 */
@Composable
fun StatusDot(
    kind: DotKind,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val pulse = if (kind == DotKind.LIVE) {
        val tr = rememberInfiniteTransition(label = "pulse")
        val a by tr.animateFloat(
            initialValue = 1f,
            targetValue = 0.35f,
            animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
            label = "alpha",
        )
        a
    } else 1f

    val color = when (kind) {
        DotKind.OK, DotKind.LIVE -> c.green
        DotKind.WARN -> c.amber
        DotKind.ERROR -> c.red
        DotKind.IDLE -> c.faint
    }

    Canvas(modifier = modifier.size(size).alpha(pulse)) {
        if (kind == DotKind.ERROR) {
            val pad = this.size.minDimension * 0.16f
            val stroke = this.size.minDimension * 0.22f
            drawLine(color, Offset(pad, pad), Offset(this.size.width - pad, this.size.height - pad), stroke, StrokeCap.Round)
            drawLine(color, Offset(this.size.width - pad, pad), Offset(pad, this.size.height - pad), stroke, StrokeCap.Round)
        } else {
            drawCircle(color = color)
        }
    }
}

@Composable
fun PillBadge(
    text: String,
    modifier: Modifier = Modifier,
    bg: Color = MagpieTheme.colors.pill,
    fg: Color = MagpieTheme.colors.fg2,
    mono: Boolean = false,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.5.dp),
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (mono) MagpieMono else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Segmented control with flat pill track and elevated thumb (follows Magpie's segsOO style).
 */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(c.segTrack)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { (value, label) ->
            val isOn = value == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(7.5.dp))
                    .background(if (isOn) c.segThumb else Color.Transparent)
                    .border(
                        width = if (isOn) 0.5.dp else 0.dp,
                        color = if (isOn) c.line else Color.Transparent,
                        shape = RoundedCornerShape(7.5.dp),
                    )
                    .clickable { onSelect(value) }
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = if (isOn) c.fg else c.muted,
                    fontSize = 12.sp,
                    fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun MonogramBadge(
    text: String,
    accent: Color,
    size: Dp = 34.dp,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(0.6.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.take(2).uppercase(),
            color = accent,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = MagpieMono,
        )
    }
}

@Composable
fun TopStatusBar(
    status: DaemonStatus,
    onOpenQr: () -> Unit,
    onOpenConsole: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val shortAddr = status.gatewayUrl.removePrefix("http://").removePrefix("https://")
    val dotKind = when (status.phase) {
        DaemonPhase.RUNNING -> DotKind.LIVE
        DaemonPhase.STARTING -> DotKind.WARN
        DaemonPhase.ERROR -> DotKind.ERROR
        DaemonPhase.STOPPED -> DotKind.IDLE
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(c.bg)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(id = R.drawable.ic_stat_magpie),
            contentDescription = "Magpie",
            tint = c.fg,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = "magpie",
            color = c.fg,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.3).sp,
        )
        if (status.isRemote) {
            Spacer(Modifier.width(6.dp))
            PillBadge("远程", bg = c.accentSoft, fg = c.accent)
        }
        Spacer(Modifier.weight(1f))

        // Live Orca/T3-style gateway capsule
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(c.card)
                .border(0.8.dp, c.line, CircleShape)
                .clickable {
                    copyToClipboard(context, "Gateway URL", "${status.gatewayUrl}/v1", "已复制网关地址")
                }
                .padding(horizontal = 9.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(kind = dotKind, size = 7.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (status.phase == DaemonPhase.STARTING) "启动中…" else shortAddr.take(18),
                color = c.fg2,
                fontSize = 11.sp,
                fontFamily = MagpieMono,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        IconButton(onClick = onOpenQr, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.QrCode2, contentDescription = "QR", tint = c.fg2, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onOpenConsole, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Outlined.OpenInBrowser, contentDescription = "Web Console", tint = c.fg2, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
fun QrCodeDialog(
    title: String,
    payload: String,
    subtitle: String = "",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val c = MagpieTheme.colors
    val bitmap = remember(payload) { generateQrBitmap(payload, 560) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = c.card,
            border = BorderStroke(0.8.dp, c.line),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = c.muted, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (bitmap != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(12.dp),
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier.size(210.dp),
                        )
                    }
                }
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(subtitle, color = c.muted, fontSize = 12.sp, fontFamily = MagpieMono, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { copyToClipboard(context, title, payload) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("复制内容")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("关闭")
                    }
                }
            }
        }
    }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? =
    runCatching {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
            }
        }
        bmp
    }.getOrNull()

data class ModelPickOption(
    val id: String,
    val label: String,
    val group: String,
    val note: String = "",
    val isFree: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelPickerSheet(
    title: String,
    options: List<ModelPickOption>,
    current: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val c = MagpieTheme.colors
    var query by remember { mutableStateOf("") }
    val filtered = remember(options, query) {
        if (query.isBlank()) options
        else options.filter {
            it.id.contains(query, ignoreCase = true) ||
                it.label.contains(query, ignoreCase = true) ||
                it.group.contains(query, ignoreCase = true)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = c.card,
        contentColor = c.fg,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(title, color = c.fg, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索模型或路由组…", color = c.muted, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = c.muted, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.accent,
                    unfocusedBorderColor = c.line,
                    focusedContainerColor = c.card2,
                    unfocusedContainerColor = c.card2,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
            ) {
                items(filtered, key = { it.id }) { opt ->
                    val isSel = opt.id == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSel) c.accentSoft else Color.Transparent)
                            .clickable {
                                onPick(opt.id)
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opt.label,
                                color = if (isSel) c.accent else c.fg,
                                fontSize = 13.5.sp,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    if (opt.group.isNotBlank()) append(opt.group).append(" · ")
                                    append(opt.id)
                                },
                                color = c.muted,
                                fontSize = 11.sp,
                                fontFamily = MagpieMono,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (opt.isFree) {
                            Spacer(Modifier.width(6.dp))
                            PillBadge("免费", bg = c.greenSoft, fg = c.green)
                        }
                        if (opt.note.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            PillBadge(opt.note)
                        }
                    }
                }
            }
        }
    }
}

fun formatTokens(n: Long): String = when {
    n >= 1_000_000 -> "%.1fM".format(n / 1_000_000.0)
    n >= 1_000 -> "%.1fK".format(n / 1_000.0)
    else -> n.toString()
}

fun formatCost(cost: Double, currency: String = "usd"): String {
    val sym = if (currency.equals("cny", ignoreCase = true)) "¥" else "$"
    return when {
        cost == 0.0 -> "${sym}0.00"
        cost < 0.01 -> "${sym}%.4f".format(cost)
        else -> "${sym}%.2f".format(cost)
    }
}
