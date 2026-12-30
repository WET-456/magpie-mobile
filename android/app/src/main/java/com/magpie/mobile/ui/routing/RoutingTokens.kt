package com.magpie.mobile.ui.routing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp
import com.magpie.mobile.ui.theme.MagpieTheme
import kotlin.math.abs
import kotlin.math.sqrt

@Immutable
data class CtxKindColors(
    val key: Color,
    val fill: Color,
    val border: Color,
    val name: Color,
    val value: Color,
    val selectedFill: Color,
    val selectedBorder: Color,
)

@Immutable
data class RoutingPalette(
    val system: CtxKindColors,
    val tools: CtxKindColors,
    val skills: CtxKindColors,
    val memory: CtxKindColors,
    val files: CtxKindColors,
    val results: CtxKindColors,
    val chat: CtxKindColors,
    val upstream: CtxKindColors,
    val freeFill: Color,
    val freeStripe: Color,
    val freeBorder: Color,
    val freeName: Color,
    val freeValue: Color,
    val connectorIdle: Color,
    val railIdle: Color,
    val connectorReroute: Color,
    val agentHues: List<Color>,
    val liveBar: Color,
    val healthOk: Color,
    val healthWarn: Color,
    val healthBad: Color,
    val scrubFill: Color,
    val scrubLine: Color,
) {
    fun forKind(kind: String): CtxKindColors = when (kind) {
        "system" -> system
        "tools" -> tools
        "skills" -> skills
        "memory" -> memory
        "files" -> files
        "results" -> results
        "chat" -> chat
        else -> upstream
    }
}

private fun kindColors(
    key: Long,
    fill: Long,
    border: Long,
    name: Long,
    value: Long,
    cardColor: Color,
): CtxKindColors {
    val k = Color(key)
    val selFill = Color(
        red = k.red * 0.19f + cardColor.red * 0.81f,
        green = k.green * 0.19f + cardColor.green * 0.81f,
        blue = k.blue * 0.19f + cardColor.blue * 0.81f,
        alpha = 1f,
    )
    return CtxKindColors(
        key = k,
        fill = Color(fill),
        border = Color(border),
        name = Color(name),
        value = Color(value),
        selectedFill = selFill,
        selectedBorder = k.copy(alpha = 0.48f),
    )
}

private val LightCard = Color(0xFFFFFFFF)
private val DarkCard = Color(0xFF1F1F25)

val LightRoutingPalette = RoutingPalette(
    system = kindColors(0xFF7C3AED, 0xFFF1E9FD, 0x4D7C3AED, 0xFF5F2FB1, 0xFF7458A9, LightCard),
    tools = kindColors(0xFF0891B2, 0xFFE4F3F7, 0x4D0891B2, 0xFF0B6E87, 0xFF437D90, LightCard),
    skills = kindColors(0xFF64748B, 0xFFEEF0F2, 0x4D64748B, 0xFF4E596A, 0xFF6A717F, LightCard),
    memory = kindColors(0xFFD97706, 0xFFFBF0E4, 0x4DD97706, 0xFFA25B0B, 0xFF9B7248, LightCard),
    files = kindColors(0xFF059669, 0xFFE4F3EF, 0x4D059669, 0xFF097252, 0xFF427F71, LightCard),
    results = kindColors(0xFFEA580C, 0xFFFDEDE4, 0x4DEA580C, 0xFFAE450F, 0xFFA2654A, LightCard),
    chat = kindColors(0xFF2563EB, 0xFFE7EEFD, 0x4D2563EB, 0xFF204DB0, 0xFF4F69A8, LightCard),
    upstream = kindColors(0x57141417, 0xFFF2F2F3, 0x33141417, 0xFF3E3E46, 0xFF6E6E77, LightCard),
    freeFill = Color(0xFFFCFCFC),
    freeStripe = Color(0x0E141417),
    freeBorder = Color(0x17141417),
    freeName = Color(0xFF6E6E77),
    freeValue = Color(0xB36E6E77),
    connectorIdle = Color(0xFFC9C9D3),
    railIdle = Color(0xFFC9C9D3),
    connectorReroute = Color(0xC7B45309),
    agentHues = listOf(
        Color(0xFF6D5BD0), // violet
        Color(0xFFD63384), // pink
        Color(0xFF0F9488), // teal
        Color(0xFF2563EB), // blue
        Color(0xFFC2700A), // amber
        Color(0xFF16A34A), // green
        Color(0xFF0891B2), // cyan
        Color(0xFFE11D48), // rose
    ),
    liveBar = Color(0xFF168A4E),
    healthOk = Color(0xFF168A4E),
    healthWarn = Color(0xFFB45309),
    healthBad = Color(0xFFCC3333),
    scrubFill = Color(0xFFEBF1FE),
    scrubLine = Color(0xFF1D4ED8),
)

val DarkRoutingPalette = RoutingPalette(
    system = kindColors(0xFFA78BFA, 0xFF322E43, 0x4DA78BFA, 0xFFBCA8F9, 0xFF9A8EC4, DarkCard),
    tools = kindColors(0xFF22D3EE, 0xFF1F3841, 0x4D22D3EE, 0xFF5CDCF0, 0xFF62ACBE, DarkCard),
    skills = kindColors(0xFF94A3B8, 0xFF2F323A, 0x4D94A3B8, 0xFFAEB9C9, 0xFF9298A8, DarkCard),
    memory = kindColors(0xFFFBBF24, 0xFF3E3525, 0x4DFBBF24, 0xFFF9CD5F, 0xFFBDA46A, DarkCard),
    files = kindColors(0xFF34D399, 0xFF223835, 0x4D34D399, 0xFF69DCB3, 0xFF69AC9B, DarkCard),
    results = kindColors(0xFFFDBA74, 0xFF3E3530, 0x4DFDBA74, 0xFFFACA98, 0xFFBEA28B, DarkCard),
    chat = kindColors(0xFF60A5FA, 0xFF283243, 0x4D60A5FA, 0xFF89BBF9, 0xFF7C99C4, DarkCard),
    upstream = kindColors(0x57F2F2F6, 0xFF2C2C33, 0x33F2F2F6, 0xFFC2C2CC, 0xFF90909C, DarkCard),
    freeFill = Color(0xFF222228),
    freeStripe = Color(0x0EF2F2F6),
    freeBorder = Color(0x17F2F2F6),
    freeName = Color(0xFF90909C),
    freeValue = Color(0xB390909C),
    connectorIdle = Color(0xFF3A3A46),
    railIdle = Color(0xFF3A3A46),
    connectorReroute = Color(0xC7F2B544),
    agentHues = listOf(
        Color(0xFFA594E8), // violet
        Color(0xFFF472B6), // pink
        Color(0xFF2DD4BF), // teal
        Color(0xFF60A5FA), // blue
        Color(0xFFFBBF24), // amber
        Color(0xFF4ADE80), // green
        Color(0xFF22D3EE), // cyan
        Color(0xFFFB7185), // rose
    ),
    liveBar = Color(0xFF5AD290),
    healthOk = Color(0xFF5AD290),
    healthWarn = Color(0xFFF2B544),
    healthBad = Color(0xFFF28B82),
    scrubFill = Color(0xFF1E2B4D),
    scrubLine = Color(0xFF6B93FF),
)

val LocalRoutingPalette = staticCompositionLocalOf { LightRoutingPalette }

@Composable
fun routingPalette(): RoutingPalette =
    if (MagpieTheme.colors.isDark) DarkRoutingPalette else LightRoutingPalette

/**
 * Assigns distinct 8-hue palette indices in first-seen order so concurrent agents on the stage,
 * request list, and junction dots share harmonious, distinct hues (matches desktop pink/teal/violet).
 */
class AgentHueRegistry {
    private val map = LinkedHashMap<String, Int>()

    @Synchronized
    fun indexOf(agentKey: String): Int {
        val norm = agentKey.trim().lowercase().ifBlank { "agent" }
        map[norm]?.let { return it }
        val next = if (map.size < 8) map.size else abs(norm.hashCode()) % 8
        map[norm] = next
        return next
    }
}

val GlobalAgentHueRegistry = AgentHueRegistry()

fun agentHueForIndex(idx: Int, isDark: Boolean): Color {
    val palette = if (isDark) DarkRoutingPalette.agentHues else LightRoutingPalette.agentHues
    return palette[((idx % palette.size) + palette.size) % palette.size]
}

/**
 * Draws desktop-faithful world-anchored -45° diagonal hatch stripes (`/` direction, 6dp spacing)
 * inside [rect] so stripes remain continuous across adjacent tiles and never shimmer during resize.
 */
fun DrawScope.drawHatchedRect(
    rect: Rect,
    stripeColor: Color,
    periodDp: Float = 6f,
    strokeDp: Float = 1f,
) {
    if (rect.width <= 0.5f || rect.height <= 0.5f) return
    val step = periodDp.dp.toPx() * sqrt(2f)
    val strokePx = strokeDp.dp.toPx()
    val rawMod = (-(rect.left + rect.top)) % step
    val startPhase = if (rawMod < 0f) rawMod + step else rawMod
    val limit = rect.width + rect.height + step
    clipRect(left = rect.left, top = rect.top, right = rect.right, bottom = rect.bottom) {
        var c = startPhase - step
        while (c <= limit) {
            drawLine(
                color = stripeColor,
                start = Offset(rect.left + c, rect.top),
                end = Offset(rect.left + c - rect.height, rect.bottom),
                strokeWidth = strokePx,
            )
            c += step
        }
    }
}
