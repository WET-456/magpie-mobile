package com.magpie.mobile.ui.routing

import com.magpie.mobile.data.ContextPoint
import com.magpie.mobile.data.ContextResponse
import com.magpie.mobile.data.ContextSession
import com.magpie.mobile.data.PromptInfo
import com.magpie.mobile.data.RouteHistoryResponse
import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.RouteTally
import com.magpie.mobile.data.RouteTry
import com.magpie.mobile.data.RouteWeighed
import com.magpie.mobile.data.ServedProvider
import com.magpie.mobile.data.TraceResponse
import com.magpie.mobile.ui.components.DotKind
import com.magpie.mobile.ui.components.formatCost
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val TIME_HMS: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)
private val TIME_HM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val DAY_YMD: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

const val STAGE_LINGER_MS = 6000L
private const val RECENT_SESSION_MS = 30L * 60L * 1000L

/** Parses Go RFC3339 / RFC3339Nano timestamps (including local offsets like `+08:00`). */
fun parseGoTime(s: String): Instant? {
    val trimmed = s.trim()
    if (trimmed.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(trimmed).toInstant() }
        .recoverCatching { Instant.parse(trimmed) }
        .getOrNull()
}

fun formatLocalHms(iso: String, zone: ZoneId = ZoneId.systemDefault()): String {
    val inst = parseGoTime(iso) ?: return iso.takeLast(8)
    return TIME_HMS.format(inst.atZone(zone))
}

fun formatLocalHm(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
    if (epochMs <= 0L) return ""
    return TIME_HM.format(Instant.ofEpochMilli(epochMs).atZone(zone))
}

fun formatLocalHmIso(iso: String, zone: ZoneId = ZoneId.systemDefault()): String {
    val inst = parseGoTime(iso) ?: return ""
    return TIME_HM.format(inst.atZone(zone))
}

fun localDayOf(iso: String, zone: ZoneId = ZoneId.systemDefault()): String {
    val inst = parseGoTime(iso) ?: return LocalDate.now(zone).format(DAY_YMD)
    return DAY_YMD.format(inst.atZone(zone))
}

fun fmtDuration(ms: Long): String {
    if (ms <= 0L) return "0 毫秒"
    if (ms < 1000L) return "$ms 毫秒"
    if (ms < 10_000L) {
        val s = ms / 1000.0
        val txt = String.format(Locale.US, "%.1f", s).removeSuffix(".0")
        return "$txt 秒"
    }
    if (ms < 60_000L) return "${(ms / 1000.0).roundToInt()} 秒"
    val totalSec = (ms / 1000.0).roundToInt()
    val m = totalSec / 60
    val s = totalSec % 60
    return if (s == 0) "$m 分" else "$m 分 $s 秒"
}

/** Lowercase k / uppercase M token formatter matching desktop request rows (`813.6k`, `1.05M`). */
fun fmtTok(tokens: Int): String = fmtTok(tokens.toLong())

fun fmtTok(tokens: Long): String {
    val n = tokens.coerceAtLeast(0L)
    return when {
        n < 1_000L -> n.toString()
        n < 1_000_000L -> {
            val v = n / 1_000.0
            val raw = if (v >= 100.0) String.format(Locale.US, "%.1f", v) else String.format(Locale.US, "%.1f", v)
            raw.removeSuffix(".0") + "k"
        }
        else -> {
            val v = n / 1_000_000.0
            String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.') + "M"
        }
    }
}

/** Uppercase K / M formatter matching desktop context cards (`825K`, `19.6K`, `1.05M`). */
fun fmtK(tokens: Int): String {
    val n = tokens.coerceAtLeast(0)
    return when {
        n < 1_000 -> n.toString()
        n < 100_000 -> String.format(Locale.US, "%.1f", n / 1_000.0).removeSuffix(".0") + "K"
        n < 1_000_000 -> "${(n / 1_000.0).roundToInt()}K"
        else -> String.format(Locale.US, "%.2f", n / 1_000_000.0).trimEnd('0').trimEnd('.') + "M"
    }
}

fun fmtBytes(bytes: Long): String {
    val b = bytes.coerceAtLeast(0L)
    return when {
        b < 1024L -> "$b B"
        b < 1024L * 1024L -> String.format(Locale.US, "%.1f KiB", b / 1024.0)
        else -> String.format(Locale.US, "%.1f MiB", b / (1024.0 * 1024.0))
    }
}

fun formatRelativeAgo(agoMs: Long): String {
    val clamped = agoMs.coerceAtLeast(0L)
    return when {
        clamped < 1500L -> "刚刚"
        clamped < 60_000L -> "${(clamped / 1000L)} 秒前"
        clamped < 3_600_000L -> "${(clamped / 60_000L)} 分钟前"
        else -> "${(clamped / 3_600_000L)} 小时前"
    }
}

/** Desktop `cacheOf`: returns formatted cache percentage (e.g. `99.82%` or `84.5%`) or null. */
fun cacheRate(route: RouteItem): String? {
    val u = route.usage.lastOrNull() ?: return null
    if (u.cacheUnknown) return null
    val totalIn = u.input + u.cacheRead + u.cacheWrite
    if (totalIn <= 0 || u.cacheRead <= 0) return null
    val pct = (u.cacheRead.toDouble() / totalIn.toDouble()) * 100.0
    return if (pct >= 99.0) {
        String.format(Locale.US, "%.2f%%", pct)
    } else {
        String.format(Locale.US, "%.1f%%", pct).replace(".0%", "%")
    }
}

/** Desktop decode speed: `(out - reasoning) / (flow > 0 ? flow : ms - ttft)`. */
fun tokPerSec(route: RouteItem): Int? {
    if (!route.done) {
        if (route.estTok > 0 && route.liveMs >= 300L) {
            return (route.estTok / (route.liveMs / 1000.0)).roundToInt().coerceAtLeast(1)
        }
        return null
    }
    val decode = (route.out - route.reasoning).coerceAtLeast(0)
    if (decode <= 0) return null
    val span = if (route.flow > 0L) route.flow else (route.ms - route.ttft)
    if (span < 200L) return null
    return (decode / (span / 1000.0)).roundToInt().coerceAtLeast(1)
}

fun routingStrategyZh(routing: String): String = when (routing.trim().lowercase()) {
    "order" -> "顺序"
    "rotate" -> "轮询"
    "usage" -> "用量"
    "pace" -> "配速"
    "smart", "" -> "智能"
    else -> routing
}

fun failWordZh(fail: String, status: Int): String = when {
    fail.contains("rate", ignoreCase = true) || status == 429 -> "限流"
    fail.contains("quota", ignoreCase = true) || status == 402 -> "额度不足"
    fail.contains("auth", ignoreCase = true) || status == 401 || status == 403 -> "鉴权失败"
    fail.contains("timeout", ignoreCase = true) || status == 408 || status == 504 -> "超时"
    fail.contains("cancel", ignoreCase = true) -> "已取消"
    status >= 500 -> "上游异常"
    fail.isNotBlank() -> fail.take(12)
    else -> "失败"
}

fun formatKeyWho(who: String, kind: String): String {
    val t = who.trim()
    if (t.isEmpty()) return if (kind == "key") "API key" else ""
    if (kind == "key" && (t.startsWith(".") || t.startsWith("…"))) return "API key $t"
    return t
}

fun formatBalance(balance: Double, unit: String): String {
    val u = unit.trim()
    return if (u.isEmpty() || u.equals("usd", ignoreCase = true)) {
        String.format(Locale.US, "余额 $%.2f", balance)
    } else if (u.equals("cny", ignoreCase = true) || u == "¥") {
        String.format(Locale.US, "余额 ¥%.2f", balance)
    } else {
        String.format(Locale.US, "余额 %.2f %s", balance, u)
    }
}

/**
 * Line-2 rule shared across stage inner seat cards and `账号与密钥` cards:
 * 1. balance != null -> `余额 $x`
 * 2. known -> `剩余 N%`
 * 3. kind == key / account -> `剩余额度未知`
 * 4. kind == provider -> seatCount <= 1 ? `一个密钥` : `N 个密钥`
 */
fun seatLine2(weighed: RouteWeighed?, seatCount: Int): String {
    if (weighed == null) return if (seatCount <= 1) "一个密钥" else "$seatCount 个密钥"
    weighed.balance?.let { return formatBalance(it, weighed.unit) }
    if (weighed.known) {
        val rem = ((1.0 - weighed.used).coerceIn(0.0, 1.0) * 100.0).roundToInt()
        return "剩余 $rem%"
    }
    return when (weighed.kind) {
        "key", "account" -> "剩余额度未知"
        else -> if (seatCount <= 1) "一个密钥" else "$seatCount 个密钥"
    }
}

/** Pure diff merge for `/api/gateway/trace` preserving identity of unchanged [RouteItem]s. */
fun mergeTrace(
    old: Map<Long, RouteItem>,
    lastSeq: Long,
    resp: TraceResponse,
    keep: Int = 60,
): Map<Long, RouteItem> {
    val reset = resp.seq < lastSeq && lastSeq > 0L
    val out = LinkedHashMap<Long, RouteItem>(if (reset) emptyMap() else old)
    for (r in resp.routes) {
        val prev = out[r.id]
        if (prev != r) out[r.id] = r
    }
    if (resp.ids.isNotEmpty()) {
        val keepSet = resp.ids.toHashSet()
        out.keys.retainAll(keepSet)
    }
    if (out.size <= keep) {
        return out.entries.sortedByDescending { it.key }.associate { it.toPair() }
    }
    return out.entries.sortedByDescending { it.key }.take(keep).associate { it.toPair() }
}

/** Collects custom provider display names, account names, keys, and caller-key names for [AccountMasker]. */
fun collectMaskWords(
    routes: Collection<RouteItem>,
    history: RouteHistoryResponse?,
): Set<String> {
    val words = LinkedHashSet<String>()
    history?.serves?.values?.forEach { sp ->
        if (sp.name.isNotBlank()) words.add(sp.name)
    }
    history?.tallies?.forEach { t ->
        if (t.name.isNotBlank() && !t.name.equals(t.preset, ignoreCase = true)) words.add(t.name)
        if (t.who.isNotBlank()) words.add(t.who)
        if (t.user.isNotBlank()) words.add(t.user)
    }
    for (r in routes) {
        if (r.callerKeyName.isNotBlank()) words.add(r.callerKeyName)
        for (w in r.order) {
            if (w.name.isNotBlank() && !w.name.equals(w.preset, ignoreCase = true)) words.add(w.name)
            if (w.who.isNotBlank()) words.add(w.who)
            if (w.user.isNotBlank()) words.add(w.user)
        }
    }
    return words
}

fun buildStage(
    gatewayReady: Boolean,
    hubAddress: String,
    routes: List<RouteItem>,
    replayRoutes: List<RouteItem>?,
    serves: Map<String, ServedProvider>?,
    masker: AccountMasker,
    hueRegistry: AgentHueRegistry,
    nowMs: Long,
    skewMs: Long,
    failureTags: Map<String, AccountFailureTag> = emptyMap(),
): StageModel {
    if (!gatewayReady && replayRoutes == null) {
        return StageModel(
            mode = StageMode.Down,
            agents = emptyList(),
            moreAgents = 0,
            providers = emptyList(),
            moreProviders = 0,
            banner = null,
            footnotes = emptyList(),
            hubAddress = hubAddress,
            inFlight = 0,
        )
    }

    val isReplay = !replayRoutes.isNullOrEmpty()
    val inFlightRoutes = if (isReplay) emptyList() else routes.filter { !it.done }
    val activeRoutes: List<RouteItem> = when {
        isReplay -> replayRoutes!!
        inFlightRoutes.isNotEmpty() -> {
            val recentEnded = routes.filter { it.done && endedWithinLinger(it, nowMs, skewMs) }
            (inFlightRoutes + recentEnded).distinctBy { it.id }
        }
        else -> routes.filter { it.done && endedWithinLinger(it, nowMs, skewMs) }
    }

    if (activeRoutes.isEmpty()) {
        return StageModel(
            mode = StageMode.Idle,
            agents = emptyList(),
            moreAgents = 0,
            providers = emptyList(),
            moreProviders = 0,
            banner = null,
            footnotes = emptyList(),
            hubAddress = hubAddress,
            inFlight = 0,
        )
    }

    val sortedActive = activeRoutes.sortedByDescending { it.id }

    // 1. Agents (max 4 + overflow count)
    val agentLatest = LinkedHashMap<String, RouteItem>()
    for (r in sortedActive) {
        val id = shortRouteCaller(r)
        if (id !in agentLatest) agentLatest[id] = r
    }
    val allAgents = agentLatest.entries.map { (id, r) ->
        val agentKey = r.agent.ifBlank { id }.lowercase()
        val effort = r.effort.ifBlank { r.tries.lastOrNull()?.effort.orEmpty() }
        StageAgent(
            id = id,
            label = id,
            agentKey = agentKey,
            modelLine = r.model.ifBlank { r.served },
            effort = effort,
            hueIdx = hueRegistry.indexOf(id),
        )
    }
    val shownAgents = allAgents.take(4)
    val moreAgents = (allAgents.size - shownAgents.size).coerceAtLeast(0)

    // 2. Providers & nested seats (max 4 providers, max 3 seats each)
    data class ProvAcc(
        val id: String,
        var rawName: String,
        var icon: String,
        var modelRef: String,
        var routing: String,
        val seats: LinkedHashMap<String, StageSeat>,
        val routeAgents: MutableSet<String>,
        var seatKind: String,
    )

    val provMap = LinkedHashMap<String, ProvAcc>()
    for (r in sortedActive) {
        val callerId = shortRouteCaller(r)
        val callerHue = hueRegistry.indexOf(callerId)
        val orderById = r.order.associateBy { it.id }
        val activeTry = r.tries.lastOrNull()
        val pId = r.provider.ifBlank {
            activeTry?.let { orderById[it.id]?.provider }.orEmpty()
                .ifBlank { r.order.firstOrNull()?.provider.orEmpty() }
                .ifBlank { shortRouteProvider(r.served.ifBlank { r.model }) }
        }
        val servedInfo = serves?.get(pId)
        val firstOrder = r.order.firstOrNull { it.provider == pId } ?: r.order.firstOrNull()
        val pName = servedInfo?.name?.takeIf { it.isNotBlank() }
            ?: firstOrder?.name?.takeIf { it.isNotBlank() }
            ?: pId
        val pIcon = firstOrder?.icon?.takeIf { it.isNotBlank() } ?: pId
        val modelRefRaw = r.model.ifBlank {
            val m = r.served.ifBlank { activeTry?.model.orEmpty() }
            if (m.contains('/')) m else "$pId/$m"
        }

        val acc = provMap.getOrPut(pId) {
            ProvAcc(
                id = pId,
                rawName = pName,
                icon = pIcon,
                modelRef = modelRefRaw,
                routing = r.group?.routing?.takeIf { it.isNotBlank() } ?: firstOrder?.routing.orEmpty(),
                seats = LinkedHashMap(),
                routeAgents = LinkedHashSet(),
                seatKind = firstOrder?.kind ?: "key",
            )
        }
        acc.routeAgents.add(callerId)

        val seatCountForProv = max(
            servedInfo?.accounts?.size ?: 0,
            r.order.count { it.provider.isBlank() || it.provider == pId }.coerceAtLeast(1),
        )

        // Seats from tries first (active/tried), then remaining order candidates
        val candidateIds = LinkedHashSet<String>()
        r.tries.forEach { candidateIds.add(seatKeyOf(r, it)) }
        r.order.forEach { if (it.id.isNotBlank()) candidateIds.add(it.id) }
        if (candidateIds.isEmpty()) candidateIds.add("$pId:${r.served.ifBlank { r.model }}")

        for (sid in candidateIds) {
            if (sid in acc.seats) continue
            val w = orderById[sid] ?: r.order.firstOrNull { it.id == sid }
            val tr = r.tries.lastOrNull { seatKeyOf(r, it) == sid }
            val seatState = when {
                tr != null && !tr.done && !r.done -> SeatState.Live
                tr != null && isTryOk(tr) -> SeatState.Ok
                tr != null -> SeatState.Failed
                w?.rest != null && w.rest.until.isNotBlank() -> SeatState.Resting
                else -> SeatState.Untried
            }
            val rawSeatName = when {
                w != null && w.who.isNotBlank() -> formatKeyWho(w.who, w.kind)
                w != null && w.name.isNotBlank() -> w.name
                else -> pName
            }
            val maskedSeatName = when (w?.kind) {
                "key" -> masker.key(rawSeatName)
                "account" -> masker.name(rawSeatName)
                else -> masker.name(rawSeatName)
            }
            val seatModel = (tr?.served?.ifBlank { tr.model } ?: w?.model ?: r.served.ifBlank { r.model })
                .substringAfter('/')
            val statusTxt = when {
                r.phase == "redact" && seatState == SeatState.Live -> "打码中…"
                seatState == SeatState.Live -> {
                    val isLastTry = tr != null && tr == r.tries.lastOrNull()
                    if (isLastTry && r.bytes > 0L) "回答中… · ${fmtBytes(r.bytes)}" else "回答中…"
                }
                seatState == SeatState.Ok -> if (tr != null && tr.ms > 0L) "已应答 · ${fmtDuration(tr.ms)}" else "已应答"
                seatState == SeatState.Failed -> {
                    val code = tr?.status ?: r.status
                    val word = failWordZh(tr?.fail ?: r.fail, code)
                    if (code > 0) "$code · $word" else word
                }
                seatState == SeatState.Resting -> {
                    val until = formatLocalHmIso(w?.rest?.until.orEmpty())
                    if (until.isNotBlank()) "休息至 $until" else "休息中"
                }
                else -> "待命"
            }
            val activeTag = failureTags[sid]?.takeIf { nowMs - it.startedAtMs <= AccountFailureTag.DURATION_MS }?.text
            acc.seats[sid] = StageSeat(
                seatId = sid,
                providerId = pId,
                name = maskedSeatName,
                icon = w?.icon?.takeIf { it.isNotBlank() } ?: acc.icon,
                model = seatModel,
                line2 = seatLine2(w, seatCountForProv),
                status = statusTxt,
                statusIsError = seatState == SeatState.Failed || seatState == SeatState.Resting,
                state = seatState,
                junctionHueIdx = if (tr != null) callerHue else null,
                failTag = activeTag,
            )
        }
    }

    val allProviders = provMap.values.map { p ->
        val allSeats = p.seats.values.toList()
        val shownSeats = allSeats.take(3)
        val servedCount = serves?.get(p.id)?.accounts?.size ?: 0
        val singleSeat = (if (servedCount > 0) servedCount else allSeats.size) <= 1
        StageProvider(
            id = p.id,
            name = masker.name(p.rawName),
            icon = p.icon,
            modelRef = masker.inText(p.modelRef),
            seats = shownSeats,
            moreSeats = (allSeats.size - shownSeats.size).coerceAtLeast(0),
            singleSeat = singleSeat,
            seatKind = p.seatKind,
        )
    }
    val shownProviders = allProviders.take(4)
    val moreProviders = (allProviders.size - shownProviders.size).coerceAtLeast(0)

    // 3. Top banner (subject = top live provider)
    val topProv = provMap.values.firstOrNull()
    val banner = topProv?.let { p ->
        val servedCount = serves?.get(p.id)?.accounts?.size ?: 0
        val enabledCount = (if (servedCount > 0) servedCount else p.seats.size).coerceAtLeast(1)
        val isSingle = enabledCount <= 1
        val explain = if (isSingle) {
            "此处只启用了一个账号或密钥，无需选择。在供应商编辑页启用更多后，可在「多账号 / 多密钥」中设置路由方式。"
        } else {
            "按「${routingStrategyZh(p.routing)}」在 $enabledCount 个账号或密钥间选择"
        }
        StageBanner(
            provider = masker.name(p.rawName),
            enabled = enabledCount,
            agentsSending = allAgents.size,
            explain = explain,
            moreProviders = (allProviders.size - 1).coerceAtLeast(0),
            singleSeat = isSingle,
        )
    }

    val footnotes = shownProviders.filter { it.singleSeat }.map { p ->
        val unit = if (p.seatKind == "account") "账号" else "密钥"
        "${p.name.shown} 只启用了一个$unit，无需选择。"
    }

    return StageModel(
        mode = if (isReplay) StageMode.Replay else StageMode.Live,
        agents = shownAgents,
        moreAgents = moreAgents,
        providers = shownProviders,
        moreProviders = moreProviders,
        banner = banner,
        footnotes = footnotes,
        hubAddress = hubAddress,
        inFlight = inFlightRoutes.size,
    )
}

private fun endedWithinLinger(r: RouteItem, nowMs: Long, skewMs: Long): Boolean {
    val startMs = parseGoTime(r.time)?.toEpochMilli() ?: return false
    val endMs = startMs + r.ms.coerceAtLeast(0L)
    val serverNow = nowMs + skewMs
    val elapsed = serverNow - endMs
    return elapsed in -3000L..STAGE_LINGER_MS
}

fun buildRequestRows(
    filter: ReqFilter,
    day: String?,
    bySession: Boolean,
    traceRoutes: List<RouteItem>,
    todayHistory: RouteHistoryResponse?,
    dayHistory: RouteHistoryResponse?,
    metrics: Set<String>,
    masker: AccountMasker,
    hueRegistry: AgentHueRegistry,
): RequestsModel {
    val sourceRoutes = when (filter) {
        ReqFilter.Live -> traceRoutes.sortedByDescending { it.id }
        ReqFilter.Today -> (todayHistory?.routes ?: emptyList()).sortedByDescending { it.id }
        ReqFilter.Day -> (dayHistory?.routes ?: emptyList()).sortedByDescending { it.id }
    }
    val serves = todayHistory?.serves

    val rows = sourceRoutes.map { r ->
        val callerId = shortRouteCaller(r)
        val agentKey = r.agent.ifBlank { callerId }.lowercase()
        val hueIdx = hueRegistry.indexOf(callerId)
        val lastTry = r.tries.lastOrNull()
        val seat = lastTry?.let { tr -> r.order.firstOrNull { it.id == tr.id } } ?: r.order.firstOrNull()
        val pId = r.provider.ifBlank { seat?.provider.orEmpty() }
        val provLabelRaw = serves?.get(pId)?.name?.takeIf { it.isNotBlank() }
            ?: seat?.name?.takeIf { it.isNotBlank() }
            ?: pId.ifBlank { "gateway" }
        val seatLabel = if (seat?.kind == "key" && seat.who.isNotBlank()) {
            masker.key(formatKeyWho(seat.who, "key"))
        } else {
            masker.name(provLabelRaw)
        }
        val servedModel = (r.served.ifBlank { lastTry?.served.orEmpty().ifBlank { lastTry?.model.orEmpty() } })
            .substringAfter('/')
            .ifBlank { r.model.substringAfter('/') }
        val line2Combined = MaskedText(
            shown = "${seatLabel.shown} · $servedModel",
            raw = "${seatLabel.raw} · $servedModel",
            maskable = seatLabel.maskable,
        )

        val dot = when {
            !r.done -> DotKind.LIVE
            r.canceled -> DotKind.IDLE
            r.error.isNotBlank() || r.fail.isNotBlank() || r.status >= 400 -> DotKind.ERROR
            r.tries.size > 1 -> DotKind.WARN
            else -> DotKind.OK
        }

        val m1 = mutableListOf<String>()
        var speedTxt: String? = null
        var costTxt: String? = null
        var saveTxt: String? = null
        var errTxt: String? = null
        var rerouteTxt: String? = null

        if (!r.done) {
            if (r.bytes > 0L) m1.add(fmtBytes(r.bytes))
            if (r.estTok > 0) m1.add("≈ ${fmtTok(r.estTok)} token")
        } else if (!r.canceled) {
            if ("dur" in metrics && r.ms > 0L) m1.add(fmtDuration(r.ms))
            if ("ttft" in metrics && r.ttft > 0L) m1.add("首字耗时 ${fmtDuration(r.ttft)}")
            if ("tok" in metrics && r.tokens > 0) m1.add("${fmtTok(r.tokens)} token")
            if ("cache" in metrics) cacheRate(r)?.let { m1.add("缓存 $it") }
            if ("speed" in metrics) tokPerSec(r)?.let { speedTxt = "$it token/秒" }
            if ("cost" in metrics && r.priced) {
                costTxt = formatCost(r.cost)
                if (r.alone > r.cost + 0.0005) {
                    saveTxt = "省 ${formatCost(r.alone - r.cost)}"
                }
            }
            if (r.error.isNotBlank() || r.fail.isNotBlank() || r.status >= 400) {
                val word = failWordZh(r.fail.ifBlank { r.error }, r.status)
                errTxt = if (r.status > 0) "${r.status} · $word" else word
            }
            if (r.tries.size > 1) {
                rerouteTxt = "已改道 ${r.tries.size - 1} 次"
            }
        }

        val sessKey = r.parentSession.ifBlank { r.session }
        RequestRow(
            id = r.id,
            time = formatLocalHms(r.time),
            agentLabel = callerId,
            agentKey = agentKey,
            hueIdx = hueIdx,
            modelAsked = masker.inText(r.model.ifBlank { r.served }).shown,
            line2 = line2Combined,
            providerIcon = seat?.icon?.takeIf { it.isNotBlank() } ?: pId,
            effort = r.effort.ifBlank { lastTry?.effort.orEmpty() },
            live = !r.done,
            dot = dot,
            metricsLine1 = m1,
            speedText = speedTxt,
            costText = costTxt,
            saveText = saveTxt,
            contentAtMs = r.contentAt,
            errorText = errTxt,
            rerouteText = rerouteTxt,
            canceled = r.canceled,
            sessionKey = sessKey,
            sessionTitle = r.sessionTitle,
            route = r,
        )
    }

    val days = (todayHistory?.days ?: dayHistory?.days ?: emptyList()).sortedDescending()
    return RequestsModel(
        filter = filter,
        day = day,
        bySession = bySession,
        rows = rows,
        keptCount = traceRoutes.size,
        todayCount = todayHistory?.routes?.size ?: 0,
        days = days,
        cut = when (filter) {
            ReqFilter.Today -> todayHistory?.cut == true
            ReqFilter.Day -> dayHistory?.cut == true
            ReqFilter.Live -> false
        },
    )
}

/**
 * Builds the `账号与密钥` provider health cards from today's `/api/gateway/history` tallies & serves,
 * mirroring desktop #5895 rename (`was`) and deleted-account filtering.
 */
fun buildAccounts(
    history: RouteHistoryResponse?,
    traceRoutes: List<RouteItem>,
    masker: AccountMasker,
    nowMs: Long = System.currentTimeMillis(),
): List<AcctProviderCard> {
    val tallies = history?.tallies ?: return emptyList()
    if (tallies.isEmpty()) return emptyList()
    val serves = history.serves

    // Map old provider ids (via `was`) -> current provider id
    val aliasToCurrent = HashMap<String, String>()
    serves?.forEach { (curId, sp) ->
        aliasToCurrent[curId] = curId
        sp.was.forEach { oldId -> aliasToCurrent[oldId] = curId }
    }

    // Latest weighed info per seat id from trace + today's history (gives live balance & quota)
    val latestWeighed = HashMap<String, RouteWeighed>()
    val allRoutesDesc = (traceRoutes + history.routes).sortedByDescending { it.id }
    for (r in allRoutesDesc) {
        for (w in r.order) {
            if (w.id.isNotBlank() && w.id !in latestWeighed) {
                latestWeighed[w.id] = w
            }
        }
    }

    val filtered = tallies.mapNotNull { t ->
        if (serves == null) {
            t.provider to t
        } else {
            val curId = aliasToCurrent[t.provider] ?: return@mapNotNull null
            val sp = serves[curId] ?: return@mapNotNull null
            if (t.accountId.isNotBlank() && sp.accounts.isNotEmpty() && t.accountId !in sp.accounts) {
                return@mapNotNull null
            }
            curId to t
        }
    }

    val grouped = LinkedHashMap<String, MutableList<RouteTally>>()
    for ((provId, tally) in filtered) {
        grouped.getOrPut(provId) { mutableListOf() }.add(tally)
    }

    data class RankedCard(val bestRank: Int, val bestLast: Long, val card: AcctProviderCard)

    val cards = grouped.entries.map { (provId, list) ->
        val sortedSeats = list.sortedWith(compareBy<RouteTally> { it.rank }.thenByDescending { it.last })
        val sp = serves?.get(provId)
        val rawProvName = sp?.name?.takeIf { it.isNotBlank() }
            ?: sortedSeats.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            ?: provId
        val provIcon = sortedSeats.firstOrNull()?.icon?.takeIf { it.isNotBlank() } ?: provId
        val seatCount = sp?.accounts?.size?.takeIf { it > 0 } ?: sortedSeats.size

        val seatRows = sortedSeats.map { t ->
            val w = latestWeighed[t.id]
            val restUntilInst = t.rest?.until?.let { parseGoTime(it) }
            val restActive = restUntilInst != null && restUntilInst.toEpochMilli() > nowMs
            val dot = when {
                restActive -> DotKind.ERROR
                t.last > 0L -> DotKind.OK
                t.tried > 0 && t.ok == 0 -> DotKind.ERROR
                else -> DotKind.IDLE
            }
            val label: MaskedText = when (t.kind) {
                "key" -> {
                    val formatted = formatKeyWho(t.who.ifBlank { t.name }, "key")
                    masker.key(formatted)
                }
                "account" -> masker.name(t.who.ifBlank { t.user.ifBlank { t.name } })
                else -> MaskedText.plain(t.model.ifBlank { t.models.firstOrNull().orEmpty().ifBlank { t.id } })
            }
            val line2: String? = when {
                w?.balance != null -> formatBalance(w.balance, w.unit)
                w?.known == true -> {
                    val rem = ((1.0 - w.used).coerceIn(0.0, 1.0) * 100.0).roundToInt()
                    "剩余 $rem%"
                }
                t.kind == "key" || t.kind == "account" -> "剩余额度未知"
                else -> null
            }
            val tallyStr = buildString {
                append("尝试 ").append(t.tried)
                append("  应答 ").append(t.ok)
                if (t.last > 0L) {
                    append("  最近应答 ").append(formatLocalHm(t.last))
                }
            }
            val restStr = if (restActive) {
                val hm = formatLocalHm(restUntilInst!!.toEpochMilli())
                val why = failWordZh(t.rest?.why.orEmpty(), t.rest?.status ?: 0)
                "休息至 $hm · $why"
            } else null

            AcctSeatRow(
                id = t.id.ifBlank { "${provId}_${t.model}_${t.who}" },
                label = label,
                line2 = line2,
                tally = tallyStr,
                rest = restStr,
                dot = dot,
            )
        }

        val best = sortedSeats.first()
        RankedCard(
            bestRank = best.rank,
            bestLast = sortedSeats.maxOf { it.last },
            card = AcctProviderCard(
                id = provId,
                name = masker.name(rawProvName),
                icon = provIcon,
                seats = seatRows,
            ),
        )
    }

    return cards.sortedWith(compareBy<RankedCard> { it.bestRank }.thenByDescending { it.bestLast }).map { it.card }
}

/**
 * Merges live/recent trace sessions with `/api/context` sessions into the Context view model.
 */
fun buildContextView(
    ctxResp: ContextResponse?,
    traceRoutes: List<RouteItem>,
    selectedSessionKey: String?,
    sessionDetail: ContextSession?,
    selectedPointIndex: Int?,
    promptCache: Map<Long, PromptInfo?>,
    gonePointIds: Set<Long>,
    masker: AccountMasker,
    nowMs: Long,
): ContextView {
    val merged = LinkedHashMap<String, SessionBar>()
    val liveSessionKeys = HashSet<String>()

    // 1. Sessions from live / recent trace routes
    for (r in traceRoutes.sortedByDescending { it.id }) {
        val rawSess = r.parentSession.ifBlank { r.session }
        if (rawSess.isBlank()) continue
        val agent = r.agent.ifBlank { shortRouteCaller(r) }
        val compositeKey = "$agent::$rawSess"
        if (!r.done) liveSessionKeys.add(compositeKey)
        val ts = parseGoTime(r.time)?.toEpochMilli() ?: nowMs
        val existing = merged[compositeKey]
        if (existing == null || ts > existing.lastMs) {
            val prompt = r.prompt ?: existing?.prompt
            val titleRaw = r.sessionTitle.ifBlank { existing?.title.orEmpty() }.ifBlank { rawSess.take(14) }
            merged[compositeKey] = SessionBar(
                key = compositeKey,
                agent = agent,
                sessionId = rawSess,
                title = masker.emailsOnly(titleRaw).shown,
                tokens = prompt?.tokens ?: r.tokens,
                window = prompt?.window ?: existing?.window ?: 0,
                prompt = prompt,
                lastMs = ts,
                live = compositeKey in liveSessionKeys,
            )
        }
    }

    // 2. Sessions from /api/context (all recent within 30m, or if none live/recent, keep top sessions)
    val ctxSessions = ctxResp?.sessions ?: emptyList()
    val hasAnyRecent = ctxSessions.any { s ->
        val t = parseGoTime(s.last)?.toEpochMilli() ?: 0L
        nowMs - t <= RECENT_SESSION_MS
    }
    for (s in ctxSessions) {
        val compositeKey = "${s.agent}::${s.key}"
        val ts = parseGoTime(s.last)?.toEpochMilli() ?: 0L
        if (hasAnyRecent && merged.size >= 8 && nowMs - ts > RECENT_SESSION_MS && compositeKey !in merged) {
            continue
        }
        val existing = merged[compositeKey]
        val titleRaw = s.title.ifBlank { existing?.title.orEmpty() }.ifBlank { s.key.take(14) }
        val prompt = existing?.prompt ?: s.latest
        val tokens = prompt?.tokens ?: s.points.lastOrNull()?.tokens ?: s.peak
        val window = max(prompt?.window ?: 0, s.window)
        merged[compositeKey] = SessionBar(
            key = compositeKey,
            agent = s.agent,
            sessionId = s.key,
            title = masker.emailsOnly(titleRaw).shown,
            tokens = tokens,
            window = window,
            prompt = prompt,
            lastMs = max(ts, existing?.lastMs ?: 0L),
            live = compositeKey in liveSessionKeys,
        )
    }

    val bars = merged.values.sortedByDescending { it.lastMs }
    val activeKey = selectedSessionKey?.takeIf { k -> bars.any { it.key == k } }
        ?: bars.firstOrNull { it.live }?.key
        ?: bars.firstOrNull()?.key
    val activeBar = bars.firstOrNull { it.key == activeKey }
    val matchingCtxSess = ctxSessions.firstOrNull { "${it.agent}::${it.key}" == activeKey }

    val points: List<ContextPoint> = when {
        sessionDetail != null && "${sessionDetail.agent}::${sessionDetail.key}" == activeKey && sessionDetail.points.isNotEmpty() ->
            sessionDetail.points
        matchingCtxSess != null && matchingCtxSess.points.isNotEmpty() -> matchingCtxSess.points
        else -> emptyList()
    }

    val clampedIdx = if (points.isEmpty()) 0 else (selectedPointIndex ?: points.lastIndex).coerceIn(0, points.lastIndex)
    val selectedPt = points.getOrNull(clampedIdx)
    val isLatestPoint = points.isEmpty() || clampedIdx == points.lastIndex

    // Resolve prompt: if live and on latest point, show last answered prompt (`promptIsPrevious = true`)
    val basePrompt = when {
        selectedPt != null && !isLatestPoint -> {
            if (selectedPt.id == matchingCtxSess?.latestId) matchingCtxSess.latest
            else promptCache[selectedPt.id] ?: activeBar?.prompt ?: matchingCtxSess?.latest
        }
        else -> matchingCtxSess?.latest ?: activeBar?.prompt
    }

    val window = max(
        basePrompt?.window ?: 0,
        max(selectedPt?.window ?: 0, activeBar?.window ?: 0),
    )

    val isLiveSession = activeBar?.live == true && isLatestPoint
    val ptId = selectedPt?.id ?: matchingCtxSess?.latestId ?: 0L
    val breadcrumb = if (activeBar != null) {
        val shortKey = if (activeBar.sessionId.length > 12) activeBar.sessionId.take(12) + "…" else activeBar.sessionId
        if (ptId > 0L) "${activeBar.agent} › $shortKey › #$ptId" else "${activeBar.agent} › $shortKey"
    } else ""

    return ContextView(
        sessions = bars,
        selectedKey = activeKey,
        selectedTitle = activeBar?.title.orEmpty(),
        prompt = basePrompt,
        window = window,
        promptIsPrevious = isLiveSession && basePrompt != null,
        points = points,
        selectedIndex = clampedIdx,
        breadcrumb = breadcrumb,
        turns = basePrompt?.turns ?: 0,
        gone = selectedPt != null && selectedPt.id in gonePointIds,
    )
}
