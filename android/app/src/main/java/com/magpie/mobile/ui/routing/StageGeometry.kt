package com.magpie.mobile.ui.routing

import android.graphics.PathMeasure
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Plain (non-Compose-state-map) stage-local anchor store so LazyColumn scrolling NEVER invalidates
 * or recomposes the portrait stage. Only [version] is read inside draw lambdas.
 */
class AnchorTable {
    private val rects = HashMap<String, Rect>()
    val version = mutableIntStateOf(0)

    fun put(key: String, r: Rect) {
        val prev = rects[key]
        if (prev == null || differs(prev, r)) {
            rects[key] = r
            version.intValue++
        }
    }

    operator fun get(key: String): Rect? = rects[key]

    fun retain(keys: Set<String>) {
        if (rects.keys.retainAll(keys)) {
            version.intValue++
        }
    }

    private fun differs(a: Rect, b: Rect): Boolean =
        abs(a.left - b.left) > 0.5f ||
            abs(a.top - b.top) > 0.5f ||
            abs(a.right - b.right) > 0.5f ||
            abs(a.bottom - b.bottom) > 0.5f
}

/**
 * Caches exact portrait-stage paths (`android.graphics.Path` + `PathMeasure`) keyed by
 * `(segmentKey, anchorsVersion)` so animated carriers smoothly follow the dotted hub→rail→seat paths.
 */
class StagePaths {
    private var cachedVersion = -1
    private val measures = HashMap<String, PathMeasure>()
    private val composePaths = HashMap<String, Path>()

    fun ensureVersion(version: Int) {
        if (cachedVersion != version) {
            cachedVersion = version
            measures.clear()
            composePaths.clear()
        }
    }

    fun getOrPutPath(key: String, builder: () -> Path): Path {
        return composePaths.getOrPut(key) {
            val p = builder()
            measures[key] = PathMeasure(p.asAndroidPath(), false)
            p
        }
    }

    /** Samples position + tangent along a cached path (reversing when [reverse] is true). */
    fun sample(key: String, tRaw: Float, reverse: Boolean = false): Pair<Offset, Offset>? {
        val pm = measures[key] ?: return null
        val len = pm.length
        if (len <= 1f) return null
        val t = if (reverse) (1f - tRaw.coerceIn(0f, 1f)) else tRaw.coerceIn(0f, 1f)
        val pos = FloatArray(2)
        val tan = FloatArray(2)
        if (!pm.getPosTan(t * len, pos, tan)) return null
        val tx = if (reverse) -tan[0] else tan[0]
        val ty = if (reverse) -tan[1] else tan[1]
        return Offset(pos[0], pos[1]) to Offset(tx, ty)
    }
}

/**
 * Builds the desktop narrow-window dotted path from `HubOut` down, sweeping left to the primary
 * vertical rail (`railX`), descending to the provider branch, stepping to the secondary rail
 * (`subRailX`), and meeting the seat's junction dot at `(subRailX, seatCy)`.
 */
fun buildHubToSeatPath(
    hubOut: Offset,
    descentY: Float,
    railX: Float,
    providerCy: Float,
    subRailX: Float,
    seatCy: Float,
    cornerRadiusPx: Float,
): Path {
    val r = cornerRadiusPx.coerceAtLeast(2f)
    return Path().apply {
        moveTo(hubOut.x, hubOut.y)
        // Drop from HubOut toward horizontal sweep
        val dropBottom = (descentY - r).coerceAtLeast(hubOut.y)
        lineTo(hubOut.x, dropBottom)
        // Sweep left onto primary rail
        if (hubOut.x > railX + r * 2f) {
            quadraticTo(hubOut.x, descentY, hubOut.x - r, descentY)
            lineTo(railX + r, descentY)
            quadraticTo(railX, descentY, railX, descentY + r)
        } else {
            lineTo(railX, descentY)
        }
        // Descend along primary rail to provider header level or seat level
        val branchY = providerCy.coerceAtLeast(descentY + r)
        lineTo(railX, branchY)
        // Step over to secondary rail and drop to junction dot
        if (seatCy > branchY + 4f) {
            lineTo(subRailX, branchY)
            lineTo(subRailX, seatCy)
        } else {
            lineTo(subRailX, seatCy)
        }
    }
}

/** Builds only the descent + primary rail segment (HubOut → down → sweep left → primary rail bottom). */
fun buildDescentAndPrimaryRailPath(
    hubOut: Offset,
    descentY: Float,
    railX: Float,
    railBottomY: Float,
    cornerRadiusPx: Float,
): Path {
    val r = cornerRadiusPx.coerceAtLeast(2f)
    return Path().apply {
        moveTo(hubOut.x, hubOut.y)
        val dropBottom = (descentY - r).coerceAtLeast(hubOut.y)
        lineTo(hubOut.x, dropBottom)
        if (hubOut.x > railX + r * 2f) {
            quadraticTo(hubOut.x, descentY, hubOut.x - r, descentY)
            lineTo(railX + r, descentY)
            quadraticTo(railX, descentY, railX, descentY + r)
        } else {
            lineTo(railX, descentY)
        }
        lineTo(railX, railBottomY.coerceAtLeast(descentY + r))
    }
}

fun DrawScope.drawDottedPath(
    path: Path,
    color: Color,
    strokeDp: Float = 1.2f,
    dashPhasePx: Float = 0f,
) {
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokeDp.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(
                floatArrayOf(2.dp.toPx(), 4.dp.toPx()),
                dashPhasePx,
            ),
        ),
    )
}

/** Active dotted dash phase moving smoothly toward the destination (700ms cycle, 6dp pitch). */
fun activeDashPhasePx(nowMs: Long, density: Float, reducedMotion: Boolean): Float {
    if (reducedMotion) return 0f
    val pitchPx = 6f * density
    val p = ((nowMs % 700L + 700L) % 700L) / 700f
    return -p * pitchPx
}
