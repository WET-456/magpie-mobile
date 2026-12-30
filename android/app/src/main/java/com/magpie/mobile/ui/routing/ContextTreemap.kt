package com.magpie.mobile.ui.routing

import androidx.compose.runtime.Immutable
import com.magpie.mobile.data.PromptInfo
import com.magpie.mobile.data.PromptItem
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

@Immutable
data class TileRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
)

@Immutable
data class CtxTile(
    val key: String,
    val kind: String,
    val label: String,
    val item: PromptItem?,
    val items: List<PromptItem>,
    val tokens: Int,
    val free: Boolean,
    val rect: TileRect,
)

@Immutable
data class CtxCell(
    val index: Int,
    val kind: String,
    val free: Boolean,
)

/**
 * Deterministic Kotlin port of desktop Magpie's `context.js` squarified treemap (`squarify` +
 * `tilesOf`) and 20x10 largest-remainder grid (`cells`):
 * - Uses dp dimensions directly so mobile tile legibility matches desktop proportions.
 * - Preserves wire part order (`system`, `tools`, `skills`, `memory`, `files`, `results`, `chat`,
 *   `upstream`) and collapses overflow/tiny items into one `另外 N 项` tile (`kind\u0001rest`).
 */
object ContextTreemap {
    const val TILE_MIN = 1500f
    const val TILE_MAX = 12
    const val TILE_FLOOR = 700f
    const val TILE_SIDE = 16f
    const val STRIP_MIN = 14f

    val PART_ORDER: List<String> = listOf(
        "system",
        "tools",
        "skills",
        "memory",
        "files",
        "results",
        "chat",
        "upstream",
    )

    fun kindLabelZh(kind: String): String = when (kind) {
        "system" -> "系统提示词"
        "tools" -> "工具"
        "skills" -> "技能"
        "memory" -> "记忆"
        "files" -> "文件"
        "results" -> "工具结果"
        "chat" -> "会话内容"
        "upstream" -> "上游附加"
        "free" -> "剩余空间"
        else -> kind
    }

    fun itemNameZh(item: PromptItem): String {
        val base = when (item.tag) {
            "turn" -> "第 ${item.name} 轮"
            "turns" -> "更早的 ${item.n.coerceAtLeast(1)} 轮"
            "more" -> "另外 ${item.n.coerceAtLeast(1)} 项"
            else -> when (item.name) {
                "prompt" -> "Agent 提示词"
                "harness" -> "Harness 消息"
                "billing" -> "计费头"
                "environment" -> "环境说明"
                "context" -> "上下文"
                "skills" -> "技能"
                "reminders" -> "系统提醒"
                "compacted" -> "压缩摘要"
                "image" -> "图片"
                "document" -> "文档"
                else -> item.name.ifBlank { item.tag }
            }
        }
        return if (item.tag != "turns" && item.tag != "more" && item.n > 1) {
            "$base ×${item.n}"
        } else {
            base
        }
    }

    fun itemKey(kind: String, item: PromptItem): String =
        if (item.tag == "more") "$kind\u0001rest" else "$kind\u0000${item.tag}\u0000${item.name}"

    /**
     * Bruls / Huizing / van Wijk squarified treemap laid along the shorter side in input order.
     * Deterministic: identical inputs produce bit-identical [TileRect] outputs.
     */
    fun <T> squarify(
        vals: List<Pair<Float, T>>,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
    ): List<Pair<T, TileRect>> {
        val positive = vals.filter { it.first > 0f }
        if (positive.isEmpty() || w <= 0f || h <= 0f) return emptyList()
        val total = positive.sumOf { it.first.toDouble() }.toFloat()
        if (total <= 0f) return emptyList()

        val area = w * h
        val scale = area / total
        val scaled = positive.map { (v, tag) -> (v * scale) to tag }

        val out = ArrayList<Pair<T, TileRect>>(scaled.size)
        var rx = x
        var ry = y
        var rw = w
        var rh = h
        var i = 0

        fun worst(row: List<Pair<Float, T>>, side: Float): Float {
            if (row.isEmpty() || side <= 0f) return Float.POSITIVE_INFINITY
            var sum = 0f
            var hi = 0f
            var lo = Float.POSITIVE_INFINITY
            for ((a, _) in row) {
                sum += a
                if (a > hi) hi = a
                if (a < lo) lo = a
            }
            if (lo <= 0f || sum <= 0f) return Float.POSITIVE_INFINITY
            val s2 = side * side
            val sum2 = sum * sum
            return max((s2 * hi) / sum2, sum2 / (s2 * lo))
        }

        fun layoutRow(row: List<Pair<Float, T>>) {
            val rowSum = row.sumOf { it.first.toDouble() }.toFloat()
            if (rowSum <= 0f || rw <= 0f || rh <= 0f) return
            if (rw >= rh) {
                // Lay vertically along left edge (height = rh, strip width = rowSum / rh)
                val stripW = (rowSum / rh).coerceAtMost(rw)
                var cy = ry
                for (idx in row.indices) {
                    val (a, tag) = row[idx]
                    val tileH = if (idx == row.lastIndex) (ry + rh - cy).coerceAtLeast(0f) else (a / stripW).coerceAtLeast(0f)
                    out.add(tag to TileRect(rx, cy, stripW, tileH))
                    cy += tileH
                }
                rx += stripW
                rw = (rw - stripW).coerceAtLeast(0f)
            } else {
                // Lay horizontally along top edge (width = rw, strip height = rowSum / rw)
                val stripH = (rowSum / rw).coerceAtMost(rh)
                var cx = rx
                for (idx in row.indices) {
                    val (a, tag) = row[idx]
                    val tileW = if (idx == row.lastIndex) (rx + rw - cx).coerceAtLeast(0f) else (a / stripH).coerceAtLeast(0f)
                    out.add(tag to TileRect(cx, ry, tileW, stripH))
                    cx += tileW
                }
                ry += stripH
                rh = (rh - stripH).coerceAtLeast(0f)
            }
        }

        while (i < scaled.size) {
            val side = min(rw, rh)
            val row = ArrayList<Pair<Float, T>>()
            row.add(scaled[i++])
            var curWorst = worst(row, side)
            while (i < scaled.size) {
                row.add(scaled[i])
                val nextWorst = worst(row, side)
                if (nextWorst <= curWorst) {
                    curWorst = nextWorst
                    i++
                } else {
                    row.removeAt(row.lastIndex)
                    break
                }
            }
            layoutRow(row)
        }
        return out
    }

    private fun <T> floored(vals: List<Pair<Float, T>>, area: Float): List<Pair<Float, T>> {
        if (vals.isEmpty() || area <= 0f) return vals
        val sum = vals.sumOf { it.first.toDouble() }.toFloat()
        if (sum <= 0f) return vals
        val lo = sum * TILE_FLOOR / area
        return vals.map { (v, tag) -> max(v, lo) to tag }
    }

    fun tiles(p: PromptInfo, window: Int, widthDp: Float, heightDp: Float): List<CtxTile> {
        if (widthDp <= 1f || heightDp <= 1f) return emptyList()
        val totalTokens = max(p.tokens, p.parts.sumOf { it.tokens })
        val scale = max(max(window, totalTokens), 1)
        val across = widthDp >= heightDp
        val longSide = if (across) widthDp else heightDp

        val usedLen = if (totalTokens < scale && totalTokens > 0) {
            val ratio = (totalTokens.toDouble() / scale.toDouble()).pow(0.35).toFloat()
            min(longSide, max(longSide * ratio, min(longSide, 36f)))
        } else if (totalTokens == 0) {
            0f
        } else {
            longSide
        }

        val usedRect = if (across) {
            TileRect(0f, 0f, usedLen, heightDp)
        } else {
            TileRect(0f, 0f, widthDp, usedLen)
        }

        val partByKind = p.parts.associateBy { it.kind }
        val presentParts = PART_ORDER.mapNotNull { kind ->
            val part = partByKind[kind]
            if (part != null && part.tokens > 0) part else null
        }

        val out = ArrayList<CtxTile>()

        if (presentParts.isNotEmpty() && usedRect.w > 0.5f && usedRect.h > 0.5f) {
            val usedArea = usedRect.w * usedRect.h
            var partVals = floored(presentParts.map { it.tokens.toFloat() to it }, usedArea).toMutableList()
            var partRects = squarify(partVals, usedRect.x, usedRect.y, usedRect.w, usedRect.h)

            // Up to 8 passes raising thin parts so each part reaches >= TILE_SIDE when space allows
            for (pass in 0 until 8) {
                var adjusted = false
                val rectByKind = partRects.associate { (part, r) -> part.kind to r }
                for (idx in partVals.indices) {
                    val (v, part) = partVals[idx]
                    val r = rectByKind[part.kind] ?: continue
                    val minSide = min(r.w, r.h)
                    if (minSide < TILE_SIDE && minSide > 0f) {
                        val factor = (TILE_SIDE / max(1f, minSide)) * 1.05f
                        partVals[idx] = (v * factor) to part
                        adjusted = true
                    }
                }
                if (!adjusted) break
                partRects = squarify(partVals, usedRect.x, usedRect.y, usedRect.w, usedRect.h)
            }

            for ((part, pRect) in partRects) {
                val pArea = pRect.w * pRect.h
                val posItems = part.items.filter { it.tokens > 0 }.sortedByDescending { it.tokens }
                if (posItems.isEmpty() || pArea < TILE_MIN * 2f) {
                    out.add(
                        CtxTile(
                            key = part.kind,
                            kind = part.kind,
                            label = kindLabelZh(part.kind),
                            item = null,
                            items = posItems,
                            tokens = part.tokens,
                            free = false,
                            rect = pRect,
                        ),
                    )
                    continue
                }

                val isum = posItems.sumOf { it.tokens }.coerceAtLeast(1)
                val kept = ArrayList<PromptItem>()
                val rest = ArrayList<PromptItem>()
                for (it in posItems) {
                    val share = it.tokens.toFloat() / isum.toFloat()
                    if (kept.size < TILE_MAX && share * pArea >= TILE_MIN) {
                        kept.add(it)
                    } else {
                        rest.add(it)
                    }
                }
                if (rest.size == 1) {
                    kept.add(rest.removeAt(0))
                }

                val entries = ArrayList<Pair<PromptItem, List<PromptItem>>>()
                for (it in kept) entries.add(it to listOf(it))
                if (rest.isNotEmpty()) {
                    val restTokens = rest.sumOf { it.tokens }
                    val moreItem = PromptItem(name = "", tag = "more", n = rest.size, tokens = restTokens)
                    entries.add(moreItem to rest)
                }

                val laid = squarify(
                    floored(entries.map { it.first.tokens.toFloat() to it }, pArea),
                    pRect.x,
                    pRect.y,
                    pRect.w,
                    pRect.h,
                )

                val tooThin = laid.any { (_, r) -> min(r.w, r.h) < STRIP_MIN }
                if (tooThin || laid.isEmpty()) {
                    out.add(
                        CtxTile(
                            key = part.kind,
                            kind = part.kind,
                            label = kindLabelZh(part.kind),
                            item = null,
                            items = posItems,
                            tokens = part.tokens,
                            free = false,
                            rect = pRect,
                        ),
                    )
                } else {
                    for ((entry, r) in laid) {
                        val (item, grouped) = entry
                        val scaledTok = ((item.tokens.toDouble() / isum.toDouble()) * part.tokens.toDouble())
                            .toInt()
                            .coerceAtLeast(1)
                        out.add(
                            CtxTile(
                                key = itemKey(part.kind, item),
                                kind = part.kind,
                                label = itemNameZh(item),
                                item = item,
                                items = grouped,
                                tokens = scaledTok,
                                free = false,
                                rect = r,
                            ),
                        )
                    }
                }
            }
        }

        // Remaining-space strip when totalTokens < scale
        if (totalTokens < scale) {
            val freeRect = if (across) {
                TileRect(usedLen, 0f, (widthDp - usedLen).coerceAtLeast(0f), heightDp)
            } else {
                TileRect(0f, usedLen, widthDp, (heightDp - usedLen).coerceAtLeast(0f))
            }
            if (freeRect.w > 0.5f && freeRect.h > 0.5f) {
                out.add(
                    CtxTile(
                        key = "\u0000free",
                        kind = "free",
                        label = "剩余空间",
                        item = null,
                        items = emptyList(),
                        tokens = (scale - totalTokens).coerceAtLeast(0),
                        free = true,
                        rect = freeRect,
                    ),
                )
            }
        }

        return out
    }

    /**
     * 20 x 10 = 200-cell grid (0.5% per cell) using largest-remainder apportionment across
     * [PART_ORDER] (minimum 1 cell per present part), with remaining cells filled as free.
     */
    fun cells(p: PromptInfo, window: Int, cols: Int = 20, rows: Int = 10): List<CtxCell> {
        val totalCells = (cols * rows).coerceAtLeast(1)
        val totalTokens = max(p.tokens, p.parts.sumOf { it.tokens })
        val scale = max(max(window, totalTokens), 1)
        val partByKind = p.parts.associateBy { it.kind }
        val present = PART_ORDER.mapNotNull { k ->
            val part = partByKind[k]
            if (part != null && part.tokens > 0) k to part.tokens else null
        }

        val usedTarget = ((totalTokens.toDouble() / scale.toDouble()) * totalCells)
            .toInt()
            .coerceIn(present.size.coerceAtMost(totalCells), totalCells)

        data class Share(val kind: String, val exact: Double, var count: Int, val rem: Double)

        val shares = present.map { (k, tok) ->
            val exact = (tok.toDouble() / scale.toDouble()) * totalCells
            val floor = exact.toInt().coerceAtLeast(1)
            Share(kind = k, exact = exact, count = floor, rem = exact - exact.toInt())
        }.toMutableList()

        var sum = shares.sumOf { it.count }
        while (sum < usedTarget && shares.isNotEmpty()) {
            val pick = shares.maxByOrNull { it.rem } ?: break
            val idx = shares.indexOf(pick)
            shares[idx] = pick.copy(count = pick.count + 1, rem = -1.0)
            sum++
        }
        while (sum > usedTarget && shares.any { it.count > 1 }) {
            val pick = shares.filter { it.count > 1 }.minByOrNull { it.rem } ?: break
            val idx = shares.indexOf(pick)
            shares[idx] = pick.copy(count = pick.count - 1, rem = 2.0)
            sum--
        }

        val out = ArrayList<CtxCell>(totalCells)
        var idx = 0
        for (s in shares) {
            repeat(s.count) {
                if (idx < totalCells) {
                    out.add(CtxCell(index = idx++, kind = s.kind, free = false))
                }
            }
        }
        while (idx < totalCells) {
            out.add(CtxCell(index = idx++, kind = "free", free = true))
        }
        return out
    }
}
