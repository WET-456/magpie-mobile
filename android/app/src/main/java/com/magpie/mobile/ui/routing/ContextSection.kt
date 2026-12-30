package com.magpie.mobile.ui.routing

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import com.magpie.mobile.data.PromptInfo
import com.magpie.mobile.data.PromptItem
import com.magpie.mobile.ui.components.MagpieCard
import com.magpie.mobile.ui.components.MagpieCardDivider
import com.magpie.mobile.ui.components.MagpieMenuAction
import com.magpie.mobile.ui.components.MagpiePopupMenu
import com.magpie.mobile.ui.theme.MagpieMono
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.roundToInt

private val TreemapEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

@Composable
fun ContextWindowCard(
    view: ContextView,
    look: CtxLook,
    onLook: (CtxLook) -> Unit,
    selectedTile: String?,
    filterKind: String?,
    onTile: (CtxTile?) -> Unit,
    onSelectSession: (String) -> Unit,
    reducedMotion: Boolean,
    shape: Shape = RoundedCornerShape(20.dp),
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    val prompt = view.prompt
    var sessionMenuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
            // Header row: session title dropdown + right token/window fill summary
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = view.sessions.size > 1) { sessionMenuOpen = true }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = view.selectedTitle.ifBlank { "当前会话上下文" },
                            color = c.fg,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (view.sessions.size > 1) {
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = "切换会话",
                                tint = c.muted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    MagpiePopupMenu(
                        expanded = sessionMenuOpen,
                        onDismissRequest = { sessionMenuOpen = false },
                        actions = view.sessions.take(12).map { bar ->
                            MagpieMenuAction(
                                label = "${bar.title} (${fmtK(bar.tokens)})",
                                icon = Icons.Outlined.Dashboard,
                                onClick = {
                                    sessionMenuOpen = false
                                    onSelectSession(bar.key)
                                },
                            )
                        },
                    )
                }

                if (prompt != null) {
                    val used = max(prompt.tokens, prompt.parts.sumOf { it.tokens })
                    val win = max(view.window, used).coerceAtLeast(1)
                    val pct = ((used.toDouble() / win.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${fmtK(used)} / ${fmtK(win)} · $pct%",
                        color = c.muted,
                        fontSize = 12.sp,
                        fontFamily = MagpieMono,
                    )
                }
            }

            // 3dp Window fill bar (shimmers green while request is in flight)
            if (prompt != null) {
                val used = max(prompt.tokens, prompt.parts.sumOf { it.tokens })
                val win = max(view.window, used).coerceAtLeast(1)
                val fill = (used.toFloat() / win.toFloat()).coerceIn(0f, 1f)
                val barColor = when {
                    view.promptIsPrevious -> palette.liveBar
                    fill >= 0.90f -> palette.healthBad
                    fill >= 0.75f -> palette.healthWarn
                    else -> palette.healthOk
                }
                WindowHealthBar(
                    fill = fill,
                    color = barColor,
                    shimmer = view.promptIsPrevious && !reducedMotion,
                )
            }

            // Live / gone captions
            if (view.promptIsPrevious) {
                Text(
                    text = "上一个请求的 · 本次请求进行中",
                    color = c.muted,
                    fontSize = 12.sp,
                )
            } else if (view.gone) {
                Text(
                    text = "该请求的记录已不在保留范围内",
                    color = c.muted,
                    fontSize = 12.sp,
                )
            }

            // 2:1 Treemap or 20x10 Grid
            if (prompt != null) {
                if (look == CtxLook.Map) {
                    ContextTreemapCanvas(
                        prompt = prompt,
                        window = view.window,
                        selectedKey = selectedTile,
                        filterKind = filterKind,
                        reducedMotion = reducedMotion,
                        onTap = onTile,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f)
                            .heightIn(min = 132.dp, max = 200.dp),
                    )
                } else {
                    ContextGridCanvas(
                        prompt = prompt,
                        window = view.window,
                        filterKind = filterKind,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(2f)
                            .heightIn(min = 132.dp, max = 200.dp),
                    )
                }

                // Legend + Map/Grid toggle
                ContextLegend(
                    prompt = prompt,
                    window = view.window,
                    look = look,
                    onLook = onLook,
                )
            } else {
                Text(
                    text = "暂无上下文结构记录，Agent 发起对话后自动呈现提示词构成。",
                    color = c.muted,
                    fontSize = 12.5.sp,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
    }
}

@Composable
private fun WindowHealthBar(
    fill: Float,
    color: Color,
    shimmer: Boolean,
) {
    val c = MagpieTheme.colors
    val shimmerPhase = if (shimmer) {
        val tr = rememberInfiniteTransition(label = "ctx_shimmer")
        val p by tr.animateFloat(
            initialValue = -0.3f,
            targetValue = 1.3f,
            animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
            label = "phase",
        )
        p
    } else -1f

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(3.dp)
            .clip(RoundedCornerShape(1.5.dp)),
    ) {
        drawRect(color = c.pill)
        val fillW = size.width * fill.coerceIn(0f, 1f)
        if (fillW > 0f) {
            drawRect(color = color, size = Size(fillW, size.height))
            if (shimmer && shimmerPhase >= -0.25f) {
                val band = 40.dp.toPx()
                val cx = fillW * shimmerPhase
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                        startX = cx - band,
                        endX = cx + band,
                    ),
                    size = Size(fillW, size.height),
                )
            }
        }
    }
}

@Composable
fun ContextTreemapCanvas(
    prompt: PromptInfo,
    window: Int,
    selectedKey: String?,
    filterKind: String?,
    reducedMotion: Boolean,
    onTap: (CtxTile?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    var tooltipTile by remember { mutableStateOf<CtxTile?>(null) }
    LaunchedEffect(tooltipTile) {
        if (tooltipTile != null) {
            delay(2200)
            tooltipTile = null
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val widthDp = maxWidth.value
        val heightDp = maxHeight.value
        val targetTiles = remember(prompt, window, widthDp, heightDp) {
            ContextTreemap.tiles(prompt, window, widthDp, heightDp)
        }

        // Smooth 260ms morph between prompt snapshots keyed by tile key
        var prevTiles by remember { mutableStateOf<Map<String, CtxTile>>(emptyMap()) }
        var curTiles by remember { mutableStateOf<List<CtxTile>>(emptyList()) }
        val progress = remember { Animatable(1f) }

        LaunchedEffect(targetTiles) {
            if (curTiles.isEmpty() || reducedMotion) {
                prevTiles = emptyMap()
                curTiles = targetTiles
                progress.snapTo(1f)
            } else {
                prevTiles = curTiles.associateBy { it.key }
                curTiles = targetTiles
                progress.snapTo(0f)
                progress.animateTo(1f, tween(260, easing = TreemapEasing))
            }
        }

        val totalScale = max(max(window, prompt.tokens), 1)
        val gapPx = with(density) { 3.dp.toPx() }
        val cornerPx = with(density) { 7.dp.toPx() }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(maxHeight)
                .pointerInput(curTiles, density) {
                    detectTapGestures(
                        onTap = { pos ->
                            val dpX = pos.x / density.density
                            val dpY = pos.y / density.density
                            val hit = curTiles.firstOrNull { t ->
                                !t.free &&
                                    dpX >= t.rect.x && dpX <= t.rect.x + t.rect.w &&
                                    dpY >= t.rect.y && dpY <= t.rect.y + t.rect.h
                            }
                            onTap(hit)
                        },
                        onLongPress = { pos ->
                            val dpX = pos.x / density.density
                            val dpY = pos.y / density.density
                            val hit = curTiles.firstOrNull { t ->
                                dpX >= t.rect.x && dpX <= t.rect.x + t.rect.w &&
                                    dpY >= t.rect.y && dpY <= t.rect.y + t.rect.h
                            }
                            tooltipTile = hit
                        },
                    )
                },
        ) {
            val k = progress.value
            val dpScale = density.density
            val halfGap = gapPx * 0.5f

            for (tile in curTiles) {
                val old = prevTiles[tile.key]
                val rx = if (old != null) lerp(old.rect.x, tile.rect.x, k) else tile.rect.x
                val ry = if (old != null) lerp(old.rect.y, tile.rect.y, k) else tile.rect.y
                val rw = if (old != null) lerp(old.rect.w, tile.rect.w, k) else tile.rect.w
                val rh = if (old != null) lerp(old.rect.h, tile.rect.h, k) else tile.rect.h
                val enterAlpha = if (old == null && prevTiles.isNotEmpty()) k else 1f

                val left = rx * dpScale + halfGap
                val top = ry * dpScale + halfGap
                val wPx = (rw * dpScale - gapPx).coerceAtLeast(1f)
                val hPx = (rh * dpScale - gapPx).coerceAtLeast(1f)
                val rect = Rect(left, top, left + wPx, top + hPx)

                val dimmed = filterKind != null && !tile.free && tile.kind != filterKind
                val tileAlpha = (if (dimmed) 0.32f else 1f) * enterAlpha
                val selected = selectedKey != null && selectedKey == tile.key

                val tilePath = Path().apply {
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            rect = rect,
                            cornerRadius = CornerRadius(cornerPx, cornerPx),
                        ),
                    )
                }

                if (tile.free) {
                    drawRoundRect(
                        color = palette.freeFill.copy(alpha = tileAlpha),
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    )
                    clipPath(tilePath) {
                        drawHatchedRect(
                            rect = rect,
                            stripeColor = palette.freeStripe.copy(alpha = palette.freeStripe.alpha * tileAlpha),
                        )
                    }
                    drawRoundRect(
                        color = palette.freeBorder.copy(alpha = palette.freeBorder.alpha * tileAlpha),
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = 0.6.dp.toPx()),
                    )
                } else {
                    val kc = palette.forKind(tile.kind)
                    val fillCol = if (selected) kc.selectedFill else kc.fill
                    val borderCol = if (selected) kc.selectedBorder else kc.border
                    val strokeW = if (selected) 1.dp.toPx() else 0.6.dp.toPx()
                    drawRoundRect(
                        color = fillCol.copy(alpha = tileAlpha),
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                    )
                    drawRoundRect(
                        color = borderCol.copy(alpha = borderCol.alpha * tileAlpha),
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokeW),
                    )
                }

                // Draw labels cleanly when tile size passes `.bare` (>=28x18dp) and `.low` (>=34dp h)
                val innerWdp = rw - 3f
                val innerHdp = rh - 3f
                if (innerWdp >= 28f && innerHdp >= 18f) {
                    val padH = 9.dp.toPx()
                    val padV = 7.dp.toPx()
                    val availW = (wPx - padH * 2f).toInt().coerceAtLeast(1)
                    val nameColor = if (tile.free) palette.freeName else palette.forKind(tile.kind).name
                    val valColor = if (tile.free) palette.freeValue else palette.forKind(tile.kind).value

                    val nameLayout = textMeasurer.measure(
                        text = tile.label,
                        style = TextStyle(
                            fontSize = 11.5.sp,
                            fontWeight = if (tile.free) FontWeight.Medium else FontWeight.SemiBold,
                            color = nameColor.copy(alpha = tileAlpha),
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        constraints = androidx.compose.ui.unit.Constraints(maxWidth = availW),
                    )
                    drawText(
                        textLayoutResult = nameLayout,
                        topLeft = Offset(left + padH, top + padV),
                    )

                    if (innerHdp >= 34f) {
                        val sub = if (tile.free) {
                            "${fmtK(tile.tokens)} 剩余"
                        } else {
                            "${fmtK(tile.tokens)} · ${ContextTreemap.kindLabelZh(tile.kind)}"
                        }
                        val subLayout = textMeasurer.measure(
                            text = sub,
                            style = TextStyle(
                                fontSize = 10.5.sp,
                                color = valColor.copy(alpha = tileAlpha),
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            constraints = androidx.compose.ui.unit.Constraints(maxWidth = availW),
                        )
                        drawText(
                            textLayoutResult = subLayout,
                            topLeft = Offset(left + padH, top + padV + nameLayout.size.height + 2.dp.toPx()),
                        )
                    }
                }
            }
        }

        tooltipTile?.let { t ->
            val sharePct = ((t.tokens.toDouble() / totalScale.toDouble()) * 100.0)
            val pctStr = String.format(java.util.Locale.US, "%.1f%%", sharePct)
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -32),
                onDismissRequest = { tooltipTile = null },
            ) {
                Text(
                    text = "${t.label} · ${fmtK(t.tokens)} · $pctStr",
                    color = c.fg,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .background(c.card2, RoundedCornerShape(10.dp))
                        .border(0.6.dp, c.line, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
fun ContextGridCanvas(
    prompt: PromptInfo,
    window: Int,
    filterKind: String?,
    modifier: Modifier = Modifier,
) {
    val palette = LocalRoutingPalette.current
    val cells = remember(prompt, window) { ContextTreemap.cells(prompt, window, cols = 20, rows = 10) }

    Canvas(modifier = modifier) {
        val cols = 20
        val rows = 10
        val gap = 2.dp.toPx()
        val cellW = ((size.width - gap * (cols - 1)) / cols).coerceAtLeast(1f)
        val cellH = ((size.height - gap * (rows - 1)) / rows).coerceAtLeast(1f)
        val r = CornerRadius(2.dp.toPx(), 2.dp.toPx())

        for (cell in cells) {
            val col = cell.index % cols
            val row = cell.index / cols
            val left = col * (cellW + gap)
            val top = row * (cellH + gap)
            val rect = Rect(left, top, left + cellW, top + cellH)
            val dimmed = filterKind != null && !cell.free && cell.kind != filterKind
            val alpha = if (dimmed) 0.25f else 1f

            if (cell.free) {
                drawRoundRect(
                    color = palette.freeFill,
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = r,
                )
                drawHatchedRect(rect = rect, stripeColor = palette.freeStripe)
                drawRoundRect(
                    color = palette.freeBorder,
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = r,
                    style = Stroke(width = 0.6.dp.toPx()),
                )
            } else {
                val kc = palette.forKind(cell.kind)
                drawRoundRect(
                    color = kc.key.copy(alpha = alpha),
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = r,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ContextLegend(
    prompt: PromptInfo,
    window: Int,
    look: CtxLook,
    onLook: (CtxLook) -> Unit,
) {
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    val byKind = remember(prompt) { prompt.parts.associateBy { it.kind } }
    val used = max(prompt.tokens, prompt.parts.sumOf { it.tokens })
    val scale = max(window, used)
    val freeTok = (scale - used).coerceAtLeast(0)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ContextTreemap.PART_ORDER.forEach { kind ->
                val tok = byKind[kind]?.tokens ?: 0
                if (tok > 0) {
                    val dotColor = palette.forKind(kind).key
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(2.5.dp))
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(ContextTreemap.kindLabelZh(kind), color = c.fg2, fontSize = 12.sp)
                        Spacer(Modifier.width(4.dp))
                        Text(fmtK(tok), color = c.muted, fontSize = 12.sp, fontFamily = MagpieMono)
                    }
                }
            }
            if (freeTok > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(palette.freeFill)
                            .border(0.6.dp, c.line, RoundedCornerShape(2.5.dp)),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("剩余空间", color = c.fg2, fontSize = 12.sp)
                    Spacer(Modifier.width(4.dp))
                    Text(fmtK(freeTok), color = c.muted, fontSize = 12.sp, fontFamily = MagpieMono)
                }
            }
        }

        Spacer(Modifier.width(8.dp))

        // 2-segment Map / Grid look toggle
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(c.segTrack)
                .padding(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val mapSel = look == CtxLook.Map
            Box(
                modifier = Modifier
                    .size(width = 28.dp, height = 24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (mapSel) c.segThumb else Color.Transparent)
                    .clickable { onLook(CtxLook.Map) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Dashboard,
                    contentDescription = "块状视图",
                    tint = if (mapSel) c.fg else c.muted,
                    modifier = Modifier.size(15.dp),
                )
            }
            Box(
                modifier = Modifier
                    .size(width = 28.dp, height = 24.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (!mapSel) c.segThumb else Color.Transparent)
                    .clickable { onLook(CtxLook.Grid) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Apps,
                    contentDescription = "网格视图",
                    tint = if (!mapSel) c.fg else c.muted,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

@Composable
fun ContextItemsList(
    prompt: PromptInfo,
    filterKind: String?,
    onFilter: (String?) -> Unit,
    highlightKey: String?,
    onItem: (String, String) -> Unit,
    shape: Shape = RoundedCornerShape(20.dp),
    showTopDivider: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    var expanded by remember(prompt, filterKind) { mutableStateOf(false) }

    val presentKinds = remember(prompt) {
        ContextTreemap.PART_ORDER.filter { k -> prompt.parts.any { it.kind == k && it.tokens > 0 } }
    }

    data class FlatItem(val kind: String, val item: PromptItem, val key: String, val label: String)

    val allItems = remember(prompt, filterKind) {
        val list = ArrayList<FlatItem>()
        for (part in prompt.parts) {
            if (part.tokens <= 0) continue
            if (filterKind != null && part.kind != filterKind) continue
            if (part.items.isEmpty()) {
                val synthetic = PromptItem(name = ContextTreemap.kindLabelZh(part.kind), tokens = part.tokens)
                list.add(FlatItem(part.kind, synthetic, part.kind, ContextTreemap.kindLabelZh(part.kind)))
            } else {
                for (it in part.items) {
                    if (it.tokens <= 0) continue
                    list.add(
                        FlatItem(
                            kind = part.kind,
                            item = it,
                            key = ContextTreemap.itemKey(part.kind, it),
                            label = ContextTreemap.itemNameZh(it),
                        ),
                    )
                }
            }
        }
        list.sortedByDescending { it.item.tokens }
    }

    if (allItems.isEmpty() && presentKinds.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card),
    ) {
        if (showTopDivider) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("内容", color = c.fg2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

            // Filter tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ContextFilterChip(
                    label = "全部",
                    selected = filterKind == null,
                    onClick = { onFilter(null) },
                )
                presentKinds.forEach { kind ->
                    ContextFilterChip(
                        label = ContextTreemap.kindLabelZh(kind),
                        selected = filterKind == kind,
                        onClick = { onFilter(if (filterKind == kind) null else kind) },
                    )
                }
            }

            // Item rows (top 8 + inline expand)
            val visible = if (expanded) allItems else allItems.take(8)
            Column {
                visible.forEach { flat ->
                    val isHi = highlightKey != null && highlightKey == flat.key
                    val dotColor = palette.forKind(flat.kind).key
                    val isPath = (flat.kind == "files" || flat.kind == "memory") && flat.label.contains('/')
                    val baseName = if (isPath) flat.label.substringAfterLast('/') else flat.label
                    val dirName = if (isPath) flat.label.substringBeforeLast('/') else ""

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isHi) c.card2 else Color.Transparent)
                            .clickable { onItem(flat.kind, flat.key) }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(RoundedCornerShape(2.5.dp))
                                .background(dotColor),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = baseName,
                                color = c.fg,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (dirName.isNotEmpty()) {
                                Text(
                                    text = dirName,
                                    color = c.muted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (flat.item.n > 1 && flat.item.tag != "turns" && flat.item.tag != "more") {
                            Text(
                                text = "×${flat.item.n}",
                                color = c.muted,
                                fontSize = 12.sp,
                                fontFamily = MagpieMono,
                            )
                            Spacer(Modifier.width(14.dp))
                        }
                        Text(
                            text = fmtK(flat.item.tokens),
                            color = c.fg2,
                            fontSize = 13.sp,
                            fontFamily = MagpieMono,
                            textAlign = TextAlign.End,
                            modifier = Modifier.widthIn(min = 52.dp),
                        )
                    }
                }
            }

            if (allItems.size > 8) {
                Text(
                    text = if (expanded) "收起" else "显示全部 ${allItems.size} 项",
                    color = c.fg2,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { expanded = !expanded }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun ContextFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val c = MagpieTheme.colors
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(shape)
            .background(if (selected) c.segThumb else c.segTrack)
            .then(if (selected) Modifier.border(0.6.dp, c.line, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) c.fg else c.fg2,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

@Composable
fun SessionScrubber(
    view: ContextView,
    onSelectIndex: (Int) -> Unit,
    shape: Shape = RoundedCornerShape(20.dp),
    showTopDivider: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (view.points.size < 2 && view.breadcrumb.isBlank()) return
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    val haptics = LocalHapticFeedback.current

    var localIdx by remember(view.selectedKey, view.points.size) { mutableIntStateOf(view.selectedIndex) }
    LaunchedEffect(view.selectedIndex) {
        localIdx = view.selectedIndex
    }
    LaunchedEffect(localIdx) {
        if (localIdx != view.selectedIndex && view.points.isNotEmpty()) {
            delay(120)
            onSelectIndex(localIdx)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card),
    ) {
        if (showTopDivider) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Breadcrumb + turns
            if (view.breadcrumb.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = view.breadcrumb,
                        color = c.muted,
                        fontSize = 11.5.sp,
                        fontFamily = MagpieMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (view.turns > 0) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${view.turns} 轮",
                            color = c.fg2,
                            fontSize = 12.sp,
                        )
                    }
                }
            }

            // Timeline area slider
            if (view.points.isNotEmpty()) {
                val points = view.points
                val maxY = max(view.window, points.maxOfOrNull { it.tokens } ?: 1).coerceAtLeast(1)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("本会话", color = c.fg2, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .pointerInput(points.size) {
                                fun pickAt(x: Float) {
                                    if (points.size <= 1) return
                                    val step = size.width.toFloat() / (points.size - 1).coerceAtLeast(1)
                                    val idx = (x / step).roundToInt().coerceIn(0, points.lastIndex)
                                    if (idx != localIdx) {
                                        localIdx = idx
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                detectTapGestures { offset -> pickAt(offset.x) }
                            }
                            .pointerInput(points.size) {
                                detectHorizontalDragGestures { change, _ ->
                                    change.consume()
                                    if (points.size <= 1) return@detectHorizontalDragGestures
                                    val step = size.width.toFloat() / (points.size - 1).coerceAtLeast(1)
                                    val idx = (change.position.x / step).roundToInt().coerceIn(0, points.lastIndex)
                                    if (idx != localIdx) {
                                        localIdx = idx
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                            },
                    ) {
                        val padV = 5.dp.toPx()
                        val usableH = (size.height - padV * 2f).coerceAtLeast(1f)
                        val count = points.size
                        val stepX = if (count <= 1) size.width else size.width / (count - 1).toFloat()

                        fun ptX(i: Int): Float = if (count <= 1) size.width else i * stepX
                        fun ptY(i: Int): Float {
                            val frac = (points[i].tokens.toFloat() / maxY.toFloat()).coerceIn(0f, 1f)
                            return size.height - padV - frac * usableH
                        }

                        // Area fill + top line
                        val area = Path().apply {
                            moveTo(0f, size.height - padV)
                            for (i in 0 until count) lineTo(ptX(i), ptY(i))
                            lineTo(ptX(count - 1), size.height - padV)
                            close()
                        }
                        drawPath(area, color = palette.scrubFill)

                        val line = Path().apply {
                            moveTo(ptX(0), ptY(0))
                            for (i in 1 until count) lineTo(ptX(i), ptY(i))
                        }
                        drawPath(line, color = palette.scrubLine, style = Stroke(width = 1.2.dp.toPx()))

                        // Compaction drop vertical ticks (>40% drop)
                        for (i in 1 until count) {
                            val prev = points[i - 1].tokens
                            val cur = points[i].tokens
                            if (prev > 0 && cur < prev * 0.6f) {
                                val cx = ptX(i)
                                drawLine(
                                    color = c.faint,
                                    start = Offset(cx, padV),
                                    end = Offset(cx, size.height - padV),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                        }

                        // Selected guide + thumb
                        val sel = localIdx.coerceIn(0, count - 1)
                        val sx = ptX(sel)
                        val sy = ptY(sel)
                        drawLine(
                            color = palette.scrubLine.copy(alpha = 0.40f),
                            start = Offset(sx, padV),
                            end = Offset(sx, size.height - padV),
                            strokeWidth = 0.6.dp.toPx(),
                        )
                        drawCircle(color = c.card, radius = 4.5.dp.toPx(), center = Offset(sx, sy))
                        drawCircle(
                            color = palette.scrubLine,
                            radius = 4.5.dp.toPx(),
                            center = Offset(sx, sy),
                            style = Stroke(width = 1.5.dp.toPx()),
                        )
                    }

                    Text(
                        text = "${points.size} 个请求",
                        color = c.fg2,
                        fontSize = 12.5.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun SessionBarRow(
    bar: SessionBar,
    selected: Boolean,
    shape: Shape,
    showDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MagpieTheme.colors
    val palette = LocalRoutingPalette.current
    val win = max(bar.window, bar.tokens).coerceAtLeast(1)
    val pct = ((bar.tokens.toDouble() / win.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) c.card2 else c.card)
            .clickable(onClick = onClick),
    ) {
        if (showDivider) MagpieCardDivider(indentStart = 16.dp, indentEnd = 16.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = bar.title,
                color = c.fg,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${bar.agent} · ${fmtK(bar.tokens)} / ${fmtK(win)} · $pct%",
                color = c.muted,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Stacked 3dp part bar
            val prompt = bar.prompt
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(1.5.dp)),
            ) {
                drawRect(color = c.pill)
                if (prompt != null && prompt.parts.isNotEmpty()) {
                    val byKind = prompt.parts.associateBy { it.kind }
                    var cursor = 0f
                    for (kind in ContextTreemap.PART_ORDER) {
                        val tok = byKind[kind]?.tokens ?: 0
                        if (tok <= 0) continue
                        val segW = (tok.toFloat() / win.toFloat()) * size.width
                        if (segW > 0.3f) {
                            drawRect(
                                color = palette.forKind(kind).key,
                                topLeft = Offset(cursor, 0f),
                                size = Size(segW.coerceAtMost(size.width - cursor), size.height),
                            )
                            cursor += segW
                        }
                    }
                } else {
                    val fillW = (bar.tokens.toFloat() / win.toFloat()).coerceIn(0f, 1f) * size.width
                    drawRect(color = palette.chat.key, size = Size(fillW, size.height))
                }
            }
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
