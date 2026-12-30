package com.magpie.mobile.ui.routing

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Exact Compose Canvas port of desktop Magpie's flying carrier bird (`FLIER` in
 * `internal/gui/assets/plugins/routing/client.js` & `routing.css`):
 * - Parsed once into immutable [Path] objects, beak tip anchored at (0, 0) so the carried
 *   packet sits cleanly at the tip of the beak.
 * - Flaps wings on a 420ms cycle (`rtflap`) with the far wing 30ms ahead.
 * - Aims smoothly along the Bézier tangent (±24°), flips horizontally on return legs.
 */
class MagpieFlierPaths {
    val wingFar: Path = parse("M-14.5 -3.4C-16.5 -9.5 -14.2 -15 -8.6 -18.6C-9.4 -12.6 -9.6 -7.4 -9.2 -3.2Z")
    val tail: Path = parse("M-31.5 3.1L-18.6 -1.8L-17.4 1.2L-30.8 4.6Z")
    val beak: Path = parse("M-2.3 -4.8L1.4 -3.3L-2.3 -2.2Z")
    val wingNear: Path = parse("M-15.6 -3.2C-17.8 -10.2 -15.2 -16.4 -8.4 -20.4C-9.3 -13.6 -9.4 -7.8 -8.8 -2.8Z")
    val wingBar: Path = parse("M-14.6 -5.6C-15.4 -10.4 -13.8 -14.4 -10.4 -17.2")

    val wingNearPivot = Offset(-12.2f, -2.8f)
    val wingFarPivot = Offset(-11.6f, -3.2f)

    private fun parse(d: String): Path = PathParser().parsePathString(d).toPath()
}

private val FlapEasing = CubicBezierEasing(0.45f, 0f, 0.3f, 1f)
private val LeaveEasing = CubicBezierEasing(0.3f, 0f, 0.2f, 1f)

private fun flapScaleY(phaseMs: Long): Float {
    val p = ((phaseMs % 420L + 420L) % 420L) / 420f
    return if (p <= 0.55f) {
        val e = FlapEasing.transform((p / 0.55f).coerceIn(0f, 1f))
        1f + (-0.62f - 1f) * e
    } else {
        val e = FlapEasing.transform(((p - 0.55f) / 0.45f).coerceIn(0f, 1f))
        -0.62f + (1f - (-0.62f)) * e
    }
}

fun DrawScope.drawMagpieFlier(
    paths: MagpieFlierPaths,
    anchor: Offset,
    headingDeg: Float,
    facingLeft: Boolean,
    nowMs: Long,
    bornAtMs: Long,
    leavingAtMs: Long?,
    bodyColor: Color,
    cardColor: Color,
    reducedMotion: Boolean,
) {
    val dp = density
    val ageMs = (nowMs - bornAtMs).coerceAtLeast(0L)

    // Enter (`rtcome`: 300ms ease-out) & Leave (`away`: 450ms ease)
    var liftTx = 0f
    var liftTy = 0f
    var liftScale = 1f
    var liftAlpha = 1f

    if (reducedMotion) {
        if (ageMs < 200L) liftAlpha = (ageMs / 200f).coerceIn(0f, 1f)
        if (leavingAtMs != null) {
            val lAge = (nowMs - leavingAtMs).coerceAtLeast(0L)
            liftAlpha *= (1f - (lAge / 250f).coerceIn(0f, 1f))
        }
    } else {
        if (ageMs < 300L) {
            val k = (ageMs / 300f).coerceIn(0f, 1f)
            val e = 1f - (1f - k) * (1f - k)
            liftTx = -6f * (1f - e)
            liftTy = -10f * (1f - e)
            liftScale = 0.85f + 0.15f * e
            liftAlpha = e
        }
        if (leavingAtMs != null) {
            val lAge = (nowMs - leavingAtMs).coerceAtLeast(0L)
            val e = LeaveEasing.transform((lAge / 450f).coerceIn(0f, 1f))
            liftTx += 14f * e
            liftTy += -16f * e
            liftScale *= (1f - 0.2f * e)
            liftAlpha *= (1f - e)
        }
    }
    if (liftAlpha <= 0.01f) return

    val nearSy = if (reducedMotion) 1f else flapScaleY(nowMs)
    val farSy = if (reducedMotion) 1f else flapScaleY(nowMs + 30L)
    val dirX = if (facingLeft) -1f else 1f
    val fg = bodyColor.copy(alpha = bodyColor.alpha * liftAlpha)
    val card = cardColor.copy(alpha = cardColor.alpha * liftAlpha)

    withTransform({
        translate(anchor.x, anchor.y)
        // Outer scale converts SVG px -> dp (scale 1.05 tuned for mobile proportions)
        scale(scaleX = dirX * dp * 0.92f, scaleY = dp * 0.92f, pivot = Offset.Zero)
        rotate(degrees = headingDeg, pivot = Offset.Zero)
        translate(liftTx, liftTy)
        scale(scaleX = liftScale, scaleY = liftScale, pivot = Offset.Zero)
        scale(scaleX = 1.2f, scaleY = 1.2f, pivot = Offset.Zero)
        translate(-6.5f, 3.2f)
    }) {
        // Far wing (30ms ahead, 45% opacity)
        withTransform({
            scale(scaleX = 1f, scaleY = farSy, pivot = paths.wingFarPivot)
        }) {
            drawPath(paths.wingFar, color = fg.copy(alpha = fg.alpha * 0.45f))
        }

        // Tail, body, white belly, head, beak
        drawPath(paths.tail, color = fg)
        drawOval(
            color = fg,
            topLeft = Offset(-12.2f - 7.6f, -1.4f - 3.9f),
            size = Size(15.2f, 7.8f),
        )
        drawOval(
            color = card,
            topLeft = Offset(-12.8f - 4.3f, 0.4f - 1.6f),
            size = Size(8.6f, 3.2f),
        )
        drawCircle(color = fg, radius = 3.1f, center = Offset(-4.9f, -3.7f))
        drawPath(paths.beak, color = fg)

        // Near wing + white wing bar
        withTransform({
            scale(scaleX = 1f, scaleY = nearSy, pivot = paths.wingNearPivot)
        }) {
            drawPath(paths.wingNear, color = fg)
            drawPath(
                path = paths.wingBar,
                color = card,
                style = Stroke(width = 1.3f, cap = StrokeCap.Round),
            )
        }
    }
}

enum class PacketVisualKind { REQUEST, REPLY, ERROR }

fun DrawScope.drawRoutePacket(
    center: Offset,
    agentColor: Color,
    cardColor: Color,
    errorColor: Color,
    kind: PacketVisualKind,
    alpha: Float = 1f,
) {
    when (kind) {
        PacketVisualKind.REQUEST -> {
            drawCircle(color = cardColor.copy(alpha = alpha), radius = 5.5.dp.toPx(), center = center)
            drawCircle(color = agentColor.copy(alpha = alpha), radius = 4.dp.toPx(), center = center)
        }
        PacketVisualKind.REPLY -> {
            drawCircle(color = cardColor.copy(alpha = alpha), radius = 4.5.dp.toPx(), center = center)
            drawCircle(
                color = agentColor.copy(alpha = alpha),
                radius = 4.dp.toPx(),
                center = center,
                style = Stroke(width = 1.6.dp.toPx()),
            )
        }
        PacketVisualKind.ERROR -> {
            drawCircle(color = cardColor.copy(alpha = alpha), radius = 5.5.dp.toPx(), center = center)
            drawCircle(color = errorColor.copy(alpha = alpha), radius = 4.dp.toPx(), center = center)
        }
    }
}

fun cosineEase(k: Float): Float = ((1.0 - cos(PI * k.coerceIn(0f, 1f))) * 0.5).toFloat()

fun routeBezierPath(start: Offset, end: Offset): Path {
    val dx = end.x - start.x
    return Path().apply {
        moveTo(start.x, start.y)
        cubicTo(
            start.x + dx * 0.5f, start.y,
            end.x - dx * 0.5f, end.y,
            end.x, end.y,
        )
    }
}

fun routeBezierPoint(start: Offset, end: Offset, t: Float): Offset {
    val u = 1f - t
    val dx = end.x - start.x
    val c1x = start.x + dx * 0.5f
    val c2x = end.x - dx * 0.5f
    val x = u * u * u * start.x + 3f * u * u * t * c1x + 3f * u * t * t * c2x + t * t * t * end.x
    val y = u * u * u * start.y + 3f * u * u * t * start.y + 3f * u * t * t * end.y + t * t * t * end.y
    return Offset(x, y)
}

/**
 * Evaluates a point along a multi-leg polyline of cubic Bézier segments, trimmed by [edgePx]
 * at both ends so dots and birds stay clear of card text (mirroring desktop `pose`).
 */
fun samplePolyLegs(
    legs: List<Pair<Offset, Offset>>,
    uRaw: Float,
    edgePx: Float,
): Pair<Offset, Offset> {
    if (legs.isEmpty()) return Offset.Zero to Offset(1f, 0f)
    val lens = FloatArray(legs.size)
    var total = 0f
    for (i in legs.indices) {
        val (a, b) = legs[i]
        val d = kotlin.math.hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat().coerceAtLeast(1f)
        lens[i] = d
        total += d
    }
    val edge = minOf(edgePx, total * 0.25f)
    val usable = (total - edge * 2f).coerceAtLeast(1f)
    val dist = edge + usable * uRaw.coerceIn(0f, 1f)

    fun atDist(target: Float): Offset {
        var acc = 0f
        for (i in legs.indices) {
            val l = lens[i]
            if (target <= acc + l || i == legs.lastIndex) {
                val localT = ((target - acc) / l).coerceIn(0f, 1f)
                return routeBezierPoint(legs[i].first, legs[i].second, localT)
            }
            acc += l
        }
        return legs.last().second
    }

    val pt = atDist(dist)
    val p0 = atDist((dist - 3f).coerceAtLeast(0f))
    val p1 = atDist((dist + 3f).coerceAtMost(total))
    return pt to Offset(p1.x - p0.x, p1.y - p0.y)
}

fun tangentToAimDeg(tangent: Offset): Float {
    val vx = abs(tangent.x).coerceAtLeast(0.001f)
    val deg = Math.toDegrees(atan2(tangent.y.toDouble(), vx.toDouble())).toFloat()
    return deg.coerceIn(-24f, 24f)
}

/** Hysteresis facing check so the carrier bird does not flip-flicker on vertical rail segments. */
fun resolveFacingLeft(tangent: Offset, previous: Boolean): Boolean {
    val mag = kotlin.math.hypot(tangent.x.toDouble(), tangent.y.toDouble()).toFloat()
    if (mag < 0.001f) return previous
    return if (abs(tangent.x) > 0.30f * mag) tangent.x < 0f else previous
}

fun agentHueColor(key: String, isDark: Boolean): Color {
    val idx = GlobalAgentHueRegistry.indexOf(key)
    return agentHueForIndex(idx, isDark)
}

fun shakeOffsetPx(nowMs: Long, startMs: Long, amplitudePx: Float): Float {
    val dt = nowMs - startMs
    if (dt < 0L || dt >= 450L) return 0f
    val k = dt / 450f
    val decay = 1f - k
    return sin(k * PI * 6.0).toFloat() * amplitudePx * decay
}
