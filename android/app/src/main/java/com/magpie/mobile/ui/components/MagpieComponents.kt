package com.magpie.mobile.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import androidx.core.graphics.drawable.toBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.plugins.QuotaMeterModel
import com.magpie.mobile.plugins.QuotaPaceKind
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme

fun copyToClipboard(context: Context, label: String, text: String, toast: String = "已复制") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    if (toast.isNotBlank()) {
        Toast.makeText(context, toast, Toast.LENGTH_SHORT).show()
    }
}

/**
 * Single clean Orca / T3 Code style page header (no redundant double status bar).
 */
@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    val c = MagpieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(6.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.fg,
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = c.muted,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            content = actions,
        )
    }
}

/**
 * Google Material 3 Expressive morphing shape LoadingIndicator.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ExpressiveLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = MagpieTheme.colors.accent,
    size: Dp = 36.dp,
) {
    LoadingIndicator(
        modifier = modifier.size(size),
        color = color,
    )
}

/**
 * T3 Code Mobile / Orca Mobile borderless rounded white card surface on soft gray canvas.
 * Uses zero-ripple crisp tapping matching the bottom navigation bar.
 */
@Composable
fun MagpieCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = MagpieTheme.colors.card,
    cornerRadius: Dp = 20.dp,
    borderColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(shape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onClick,
                        )
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = backgroundColor,
        border = borderColor?.let { BorderStroke(0.65.dp, it) },
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun MagpieCardDivider(
    indentStart: Dp = 0.dp,
    indentEnd: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = Modifier.padding(start = indentStart, end = indentEnd),
        color = MagpieTheme.colors.line2,
        thickness = 0.6.dp,
    )
}

/**
 * Clean Orca-style grouped list row (icon + title + optional subtitle + trailing value/chevron).
 */
@Composable
fun GroupedListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = MagpieTheme.colors.fg,
    trailingText: String? = null,
    showChevron: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            val tintedBg = if (iconTint != c.fg && iconTint != c.fg2) {
                iconTint.copy(alpha = if (c.isDark) 0.16f else 0.12f)
            } else {
                c.pill
            }
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tintedBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = c.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = c.muted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                color = c.muted,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        } else if (showChevron) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                contentDescription = null,
                tint = c.faint,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
fun SectionHeaderText(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        color = MagpieTheme.colors.muted,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.2.sp,
        modifier = modifier.padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
    )
}

enum class DotKind { OK, WARN, ERROR, IDLE, LIVE }

/**
 * Colorblind-safe status dot (draws an X for errors).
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
            animationSpec = infiniteRepeatable(tween(950), RepeatMode.Reverse),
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
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 3.dp),
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (mono) MagpieMono else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * T3 Code Mobile full-pill segmented control enhanced with Material 3 Expressive
 * spring-gliding thumb pill and zero touch-darken overlay.
 */
@Composable
fun <T> SegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    if (options.isEmpty()) return
    val c = MagpieTheme.colors
    val view = LocalView.current
    val pad = if (compact) 3.dp else 4.dp
    val trackHeight = if (compact) 34.dp else 40.dp
    val fontSize = if (compact) 12.5.sp else 13.5.sp
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .clip(CircleShape)
            .background(c.segTrack)
            .padding(pad)
            .height(trackHeight),
    ) {
        val segWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = segWidth * selectedIndex,
            animationSpec = spring(
                dampingRatio = 0.74f,
                stiffness = 620f,
            ),
            label = "seg-thumb-offset",
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(c.segThumb),
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (value, label) ->
                val isOn = value == selected
                val interaction = remember { MutableInteractionSource() }
                val textColor by animateColorAsState(
                    targetValue = if (isOn) c.mark else c.muted,
                    animationSpec = tween(durationMillis = 120),
                    label = "seg-label-color",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable(interactionSource = interaction, indication = null) {
                            if (!isOn) {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelect(value)
                            }
                        }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        fontSize = fontSize,
                        fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Authentic mobile Agent app icon:
 * 1. Reads pre-decoded launcher bitmap from [com.magpie.mobile.data.MagpieUiCache.agentLauncherBitmaps]
 *    (populated off-main-thread by AppPreloader) to guarantee zero frame drops on Frame 1.
 * 2. Falls back to PackageManager or bundled official artwork (`R.drawable.ic_agent_*`).
 * 3. For `Custom Agent` (no single app), renders a crisp tinted hub tile.
 */
@Composable
fun MobileAgentIcon(
    @DrawableRes iconRes: Int,
    installedPackage: String?,
    accent: Color,
    size: Dp = 38.dp,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val context = LocalContext.current
    val shape = RoundedCornerShape((size.value * 0.29f).dp)
    val installedBitmap = remember(installedPackage) {
        if (installedPackage.isNullOrBlank()) null
        else {
            val cache = (context.applicationContext as? MagpieApplication)?.uiCache?.agentLauncherBitmaps
            cache?.get(installedPackage) ?: runCatching {
                context.packageManager.getApplicationIcon(installedPackage)
                    .toBitmap(width = 160, height = 160)
                    .also { cache?.put(installedPackage, it) }
            }.getOrNull()
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(if (iconRes == 0 && installedBitmap == null) accent.copy(alpha = 0.12f) else c.card)
            .border(0.5.dp, c.line.copy(alpha = if (c.isDark) 0.42f else 0.48f), shape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            installedBitmap != null -> Image(
                bitmap = installedBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(shape),
            )
            iconRes != 0 -> Image(
                painter = painterResource(id = iconRes),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(shape),
            )
            else -> Icon(
                imageVector = Icons.Outlined.Hub,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(size * 0.48f),
            )
        }
    }
}

/**
 * Exact T3 Code Mobile subscription quota meter:
 * - Soft lavender fill showing remaining quota (left-to-right)
 * - Diagonal hatched track for consumed portion
 * - Crisp vertical pace marker tick showing remaining time share
 * - Reset countdown + pace indicator caption underneath
 */
@Composable
fun T3QuotaBarRow(
    title: String,
    meter: QuotaMeterModel,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val c = MagpieTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title.ifBlank { "Quota" },
                color = c.fg,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = meter.rightLabel,
                color = c.fg,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            if (onClick != null) {
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.faint,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (!meter.isTextOnly) {
            Spacer(Modifier.height(8.dp))
            val targetFill = (meter.remainingPercent / 100.0).toFloat().coerceIn(0f, 1f)
            val fillFrac by animateFloatAsState(
                targetValue = targetFill,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 360f),
                label = "quota-fill-frac",
            )
            val tickFrac = meter.remainingTimePercent?.let { (it / 100.0).toFloat().coerceIn(0.02f, 0.98f) }
            val fillColor = when {
                meter.remainingPercent <= 10.0 -> c.red
                meter.remainingPercent <= 25.0 -> c.amber
                else -> c.quotaFill
            }
            val trackBg = c.quotaTrack
            val hatchColor = c.quotaHatch
            val tickColor = c.fg
            val haloColor = c.card

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
            ) {
                val h = size.height
                val w = size.width
                val barH = 7.dp.toPx()
                val top = (h - barH) / 2f
                val rad = barH / 2f

                val trackPath = Path().apply {
                    addRoundRect(
                        RoundRect(
                            left = 0f,
                            top = top,
                            right = w,
                            bottom = top + barH,
                            cornerRadius = CornerRadius(rad, rad),
                        )
                    )
                }
                clipPath(trackPath) {
                    drawRect(color = trackBg, topLeft = Offset(0f, top), size = Size(w, barH))
                    // Diagonal hatched lines for the unfilled portion
                    val step = 6.dp.toPx()
                    val strokeW = 1.4.dp.toPx()
                    var x = -barH
                    while (x < w + barH) {
                        drawLine(
                            color = hatchColor,
                            start = Offset(x, top + barH),
                            end = Offset(x + barH, top),
                            strokeWidth = strokeW,
                        )
                        x += step
                    }
                    // Remaining quota fill from left
                    if (fillFrac > 0f) {
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(0f, top),
                            size = Size(w * fillFrac, barH),
                            cornerRadius = CornerRadius(rad, rad),
                        )
                    }
                }

                // Vertical pace tick showing where remaining time stands
                if (tickFrac != null) {
                    val tx = (w * tickFrac).coerceIn(3.dp.toPx(), w - 3.dp.toPx())
                    val tickTop = top - 1.5.dp.toPx()
                    val tickBottom = top + barH + 1.5.dp.toPx()
                    drawLine(
                        color = haloColor,
                        start = Offset(tx, tickTop),
                        end = Offset(tx, tickBottom),
                        strokeWidth = 4.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = tickColor,
                        start = Offset(tx, tickTop + 0.5.dp.toPx()),
                        end = Offset(tx, tickBottom - 0.5.dp.toPx()),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        if (meter.resetCaptionZh.isNotBlank() || meter.paceLabelZh.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = meter.resetCaptionZh,
                    color = c.muted,
                    fontSize = 12.sp,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                    modifier = Modifier.weight(1f),
                )
                if (meter.paceLabelZh.isNotBlank()) {
                    Text(
                        text = meter.paceLabelZh,
                        color = when (meter.paceKind) {
                            QuotaPaceKind.FAST -> c.amber
                            QuotaPaceKind.SLOW -> c.muted
                            else -> c.muted
                        },
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

/**
 * Sleek compact Orca / T3 Code mobile pill search bar (fixed 40.dp height, single-line placeholder).
 */
@Composable
fun PillSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    Surface(
        shape = CircleShape,
        color = c.pill,
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 13.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = c.muted,
                modifier = Modifier.size(17.dp),
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        color = c.muted,
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = TextStyle(
                        color = c.fg,
                        fontSize = 13.5.sp,
                    ),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (value.isNotBlank()) {
                IconButton(onClick = { onValueChange("") }, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "清空",
                        tint = c.muted,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

/**
 * Saves a crisp white-bordered QR PNG directly to the device gallery (`Pictures/Magpie`) so
 * single-phone users can import into apps like RikkaHub via "从相册选择二维码".
 */
fun saveQrCodeToGallery(context: Context, payload: String, filePrefix: String = "magpie_qr"): Boolean =
    runCatching {
        val qrSize = 600
        val pad = 48
        val qr = generateQrBitmap(payload, qrSize) ?: return false
        val framed = Bitmap.createBitmap(qrSize + pad * 2, qrSize + pad * 2, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(framed)
        canvas.drawColor(AndroidColor.WHITE)
        canvas.drawBitmap(qr, pad.toFloat(), pad.toFloat(), null)

        val fileName = "${filePrefix}_${System.currentTimeMillis()}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Magpie")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        resolver.openOutputStream(uri)?.use { out ->
            framed.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        framed.recycle()
        qr.recycle()
        true
    }.getOrDefault(false)

@Composable
fun QrCodeDialog(
    title: String,
    payload: String,
    subtitle: String = "",
    filePrefix: String = "magpie_qr",
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val c = MagpieTheme.colors
    val bitmap = remember(payload) { generateQrBitmap(payload, 560) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = c.sheet,
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, color = c.fg, fontSize = 16.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "关闭", tint = c.muted, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (bitmap != null) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White)
                            .padding(14.dp),
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "QR Code",
                            modifier = Modifier.size(216.dp),
                        )
                    }
                }
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(subtitle, color = c.muted, fontSize = 11.5.sp, fontFamily = MagpieMono, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        val saved = saveQrCodeToGallery(context, payload, filePrefix)
                        Toast.makeText(
                            context,
                            if (saved) "已保存到相册 Pictures/Magpie" else "保存失败，请直接截屏或复制内容",
                            Toast.LENGTH_SHORT,
                        ).show()
                    }) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("存相册", fontSize = 13.sp)
                    }
                    TextButton(onClick = { copyToClipboard(context, title, payload) }) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("复制", fontSize = 13.sp)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("关闭", fontSize = 13.sp)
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
    MagpieBottomSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Text(title, color = c.fg, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            PillSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = "搜索模型或路由组…",
            )
            Spacer(Modifier.height(12.dp))
            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (options.isEmpty()) "请先在「供应商」添加账号或 API Key" else "没有匹配的模型",
                        color = c.muted,
                        fontSize = 13.5.sp,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 400.dp),
                ) {
                    items(filtered, key = { it.id }) { opt ->
                        val isSel = opt.id == current
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSel) c.accentSoft else Color.Transparent)
                                .clickable {
                                    onPick(opt.id)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = opt.label,
                                    color = if (isSel) c.accent else c.fg,
                                    fontSize = 14.sp,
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
                                    fontSize = 11.5.sp,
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
}

@Composable
fun magpieSwitchColors(): SwitchColors {
    val c = MagpieTheme.colors
    return SwitchDefaults.colors(
        checkedThumbColor = if (c.hasCustomAccent) c.accentFg else c.onInk,
        checkedTrackColor = if (c.hasCustomAccent) c.accent else c.ink,
        checkedBorderColor = Color.Transparent,
        uncheckedThumbColor = if (c.isDark) c.fg2 else Color.White,
        uncheckedTrackColor = if (c.isDark) Color(0xFF3A3A46) else Color(0xFFD2D2DA),
        uncheckedBorderColor = Color.Transparent,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagpieBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MagpieTheme.colors.sheet,
    cornerRadius: Dp = 28.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = MagpieTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = containerColor,
        contentColor = c.fg,
        shape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
        modifier = modifier,
        content = content,
    )
}

@Composable
fun MagpieConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    cancelLabel: String = "取消",
    destructive: Boolean = false,
    confirmEnabled: Boolean = true,
) {
    val c = MagpieTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text(title, color = c.fg, fontWeight = FontWeight.SemiBold) },
        text = { Text(message, color = c.muted, fontSize = 13.sp, lineHeight = 19.sp) },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmLabel, color = if (destructive) c.red else c.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(cancelLabel, color = c.muted) }
        },
    )
}

@Composable
fun MagpieInputDialog(
    title: String,
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    confirmLabel: String = "保存",
    cancelLabel: String = "取消",
    keyboardType: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    confirmEnabled: Boolean = true,
) {
    val c = MagpieTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.sheet,
        title = { Text(title, color = c.fg, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = c.muted, fontSize = 12.5.sp, lineHeight = 18.sp)
                }
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    label = { Text(label, fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    singleLine = singleLine,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(confirmLabel, color = c.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(cancelLabel, color = c.muted) }
        },
    )
}

@Composable
fun MagpieSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    verticalPadding: Dp = 12.dp,
) {
    val c = MagpieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = c.fg, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, color = c.muted, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = magpieSwitchColors(),
        )
    }
}

@Composable
fun MagpieErrorBanner(
    message: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
) {
    val c = MagpieTheme.colors
    MagpieCard(modifier = modifier, backgroundColor = c.redSoft, cornerRadius = cornerRadius) {
        Text(
            text = message,
            color = c.red,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(14.dp),
        )
    }
}

@Composable
fun MagpieActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    busy: Boolean = false,
    primary: Boolean = true,
    destructive: Boolean = false,
    height: Dp = 44.dp,
    cornerRadius: Dp = 14.dp,
) {
    val c = MagpieTheme.colors
    val (bg, fg) = when {
        destructive -> c.red to Color.White
        primary -> c.primaryBtn to c.onPrimaryBtn
        else -> c.pill to c.fg
    }
    Button(
        onClick = onClick,
        enabled = enabled && !busy,
        shape = RoundedCornerShape(cornerRadius),
        colors = ButtonDefaults.buttonColors(containerColor = bg, contentColor = fg),
        modifier = modifier.height(height),
    ) {
        if (busy) {
            CircularProgressIndicator(strokeWidth = 2.dp, color = fg, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(8.dp))
        } else if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun MagpieIconStat(
    icon: ImageVector,
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = MagpieTheme.colors.muted,
    iconSize: Dp = 12.dp,
    mono: Boolean = false,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.padding(top = 1.dp)) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
        Spacer(Modifier.width(2.5.dp))
        Text(text, color = tint, fontSize = 11.sp, fontFamily = if (mono) MagpieMono else null)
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

// ---------------------------------------------------------------------------------------------
// Expressive floating popover menu (replaces boxy Material DropdownMenu)
// ---------------------------------------------------------------------------------------------

@Immutable
data class MagpieMenuAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val destructive: Boolean = false,
    val onClick: () -> Unit,
)

@Composable
fun MagpiePopupMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    actions: List<MagpieMenuAction>,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset(0.dp, 6.dp),
    minWidth: Dp = 196.dp,
    maxWidth: Dp = 264.dp,
) {
    val transitionState = remember { MutableTransitionState(false) }
    transitionState.targetState = expanded
    if (!transitionState.currentState && !transitionState.targetState) return

    val c = MagpieTheme.colors
    val density = LocalDensity.current
    val positionProvider = remember(offset, density) {
        val offsetPxX = with(density) { offset.x.roundToPx() }
        val offsetPxY = with(density) { offset.y.roundToPx() }
        val marginPx = with(density) { 12.dp.roundToPx() }
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val rawX = if (layoutDirection == LayoutDirection.Ltr) {
                    anchorBounds.right - popupContentSize.width + offsetPxX
                } else {
                    anchorBounds.left - offsetPxX
                }
                val x = rawX.coerceIn(marginPx, (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx))
                val belowY = anchorBounds.bottom + offsetPxY
                val aboveY = anchorBounds.top - popupContentSize.height - offsetPxY
                val y = if (belowY + popupContentSize.height + marginPx <= windowSize.height || aboveY < marginPx) {
                    belowY.coerceIn(marginPx, (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx))
                } else {
                    aboveY
                }
                return IntOffset(x, y)
            }
        }
    }

    val shape = RoundedCornerShape(18.dp)
    val surfaceBg = c.sheet
    val normalActions = actions.filterNot { it.destructive }
    val destructiveActions = actions.filter { it.destructive }

    Popup(
        popupPositionProvider = positionProvider,
        onDismissRequest = onDismissRequest,
        properties = PopupProperties(focusable = true),
    ) {
        AnimatedVisibility(
            visibleState = transitionState,
            enter = scaleIn(
                initialScale = 0.92f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 900f),
            ) + fadeIn(animationSpec = tween(110)),
            exit = scaleOut(
                targetScale = 0.96f,
                transformOrigin = TransformOrigin(1f, 0f),
                animationSpec = tween(90),
            ) + fadeOut(animationSpec = tween(90)),
        ) {
            Column(
                modifier = modifier
                    .width(IntrinsicSize.Max)
                    .widthIn(min = minWidth, max = maxWidth)
                    .shadow(
                        elevation = if (c.isDark) 18.dp else 14.dp,
                        shape = shape,
                        ambientColor = Color.Black.copy(alpha = if (c.isDark) 0.45f else 0.06f),
                        spotColor = Color.Black.copy(alpha = if (c.isDark) 0.45f else 0.10f),
                    )
                    .clip(shape)
                    .background(surfaceBg)
                    .border(0.75.dp, c.line, shape)
                    .padding(6.dp),
            ) {
                normalActions.forEach { item ->
                    MagpiePopupMenuRow(item = item, onDismissRequest = onDismissRequest)
                }
                if (normalActions.isNotEmpty() && destructiveActions.isNotEmpty()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        thickness = 0.7.dp,
                        color = c.line2,
                    )
                }
                destructiveActions.forEach { item ->
                    MagpiePopupMenuRow(item = item, onDismissRequest = onDismissRequest)
                }
            }
        }
    }
}

@Composable
private fun MagpiePopupMenuRow(
    item: MagpieMenuAction,
    onDismissRequest: () -> Unit,
) {
    val c = MagpieTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val iconPillBg = if (item.destructive) c.redSoft else c.pill
    val iconTint = if (item.destructive) c.red else c.fg2
    val labelColor = if (item.destructive) c.red else c.fg

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (pressed && item.enabled) c.pill else Color.Transparent)
            .alpha(if (item.enabled) 1f else 0.38f)
            .clickable(
                enabled = item.enabled,
                interactionSource = interactionSource,
                indication = null,
            ) {
                onDismissRequest()
                item.onClick()
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(iconPillBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = item.label,
            color = labelColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
