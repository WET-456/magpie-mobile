package com.magpie.mobile.ui.routing

import android.provider.Settings
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.core.DaemonPhase
import com.magpie.mobile.core.safeSuspendCatching
import com.magpie.mobile.data.ContextResponse
import com.magpie.mobile.data.ContextSession
import com.magpie.mobile.data.MagpieApiException
import com.magpie.mobile.data.PromptInfo
import com.magpie.mobile.data.RouteHistoryResponse
import com.magpie.mobile.data.RouteItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

private data class RawRoutingCore(
    val gatewayReady: Boolean,
    val hubAddress: String,
    val traceRoutes: Map<Long, RouteItem>,
    val traceMine: Boolean,
    val skewMs: Long,
    val history: RouteHistoryResponse?,
    val dayHistory: RouteHistoryResponse?,
)

private data class FilterSelection(
    val filter: ReqFilter = ReqFilter.Live,
    val day: String? = null,
    val bySession: Boolean = false,
)

/**
 * Lifecycle-aware Routing state holder & off-main-thread derivation coordinator:
 * - Long-polls `/api/gateway/trace?after=seq&wait=1&owners=gen` strictly while visible (immediately
 *   cancels the OkHttp socket on `onStop` via `executeCancellable`).
 * - Falls back to adaptive 700ms/2500ms polling if a remote server ignores `wait=1`.
 * - Runs all model derivation, masking, and sorting off the main thread (`Dispatchers.Default`).
 */
class RoutingViewModel(
    private val app: MagpieApplication,
) : ViewModel() {

    private val hueRegistry = GlobalAgentHueRegistry

    private val reducedMotionProvider: () -> Boolean = {
        runCatching {
            Settings.Global.getFloat(app.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }

    val director = RouteFlightDirector(viewModelScope, reducedMotionProvider)

    // ---- Raw state (warm-started from MagpieUiCache) ----
    private val _traceRoutes = MutableStateFlow<Map<Long, RouteItem>>(
        app.uiCache.routes.associateBy { it.id },
    )
    private val _traceMine = MutableStateFlow(true)
    private val _skewMs = MutableStateFlow(0L)
    val skewMs: StateFlow<Long> = _skewMs.asStateFlow()

    private val _history = MutableStateFlow<RouteHistoryResponse?>(app.uiCache.routeHistory)
    private val _dayHistoryCache = LinkedHashMap<String, RouteHistoryResponse>()
    private val _selectedDayHistory = MutableStateFlow<RouteHistoryResponse?>(null)

    private val _contextResp = MutableStateFlow<ContextResponse?>(app.uiCache.contextResp)
    private val _sessionDetail = MutableStateFlow<ContextSession?>(null)
    private val _selectedSessionKey = MutableStateFlow<String?>(null)
    private val _selectedPointIndex = MutableStateFlow<Int?>(null)

    private val promptLru = object : LinkedHashMap<Long, PromptInfo?>(36, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, PromptInfo?>?): Boolean = size > 32
    }
    private val _promptCache = MutableStateFlow<Map<Long, PromptInfo?>>(emptyMap())
    private val _gonePoints = MutableStateFlow<Set<Long>>(emptySet())

    private val _filterSel = MutableStateFlow(FilterSelection())
    private val _collapsedProviders = MutableStateFlow<Set<String>>(emptySet())
    val collapsedProviders: StateFlow<Set<String>> = _collapsedProviders.asStateFlow()

    private val _groups = MutableStateFlow(
        GroupsState(
            groups = app.uiCache.routingGroups,
            availableModels = app.uiCache.groupModelRefs,
            loaded = app.uiCache.routingLoaded,
        ),
    )
    val groups: StateFlow<GroupsState> = _groups.asStateFlow()

    private val _stageTick = MutableStateFlow(System.currentTimeMillis())

    private var visible = false
    private var contextVisible = true
    private var traceSeq = 0L
    private var traceOwners: Int? = null
    private var traceLoopJob: Job? = null
    private var historyLoopJob: Job? = null
    private var contextLoopJob: Job? = null
    private var doneHistoryDebounceJob: Job? = null
    private var doneContextDebounceJob: Job? = null
    private var lingerTimerJob: Job? = null
    private var prevInFlightIds: Set<Long> = emptySet()
    private var seenDoneIds: Set<Long> = emptySet()
    private var doneBaselinePrimed = false

    // ---- Preset names that should never be masked ----
    private val presetNamesLower: Set<String>
        get() = app.uiCache.presets.flatMap { listOf(it.id, it.name) }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()

    private val coreFlow = combine(
        app.daemon.status,
        _traceRoutes,
        _traceMine,
        _skewMs,
        _history,
    ) { status, routes, mine, skew, hist ->
        RawRoutingCore(
            gatewayReady = status.phase == DaemonPhase.RUNNING,
            hubAddress = status.gatewayUrl.removePrefix("http://").removePrefix("https://"),
            traceRoutes = routes,
            traceMine = mine,
            skewMs = skew,
            history = hist,
            dayHistory = null,
        )
    }

    val traceMine: StateFlow<Boolean> = _traceMine.asStateFlow()

    val masker: StateFlow<AccountMasker> = combine(
        app.prefs.maskAccounts,
        _traceRoutes,
        _history,
    ) { on, routes, hist ->
        AccountMasker(
            on = on,
            words = collectMaskWords(routes.values, hist),
            presetNamesLower = presetNamesLower,
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AccountMasker.Empty)

    val stage: StateFlow<StageModel> = combine(
        coreFlow,
        director.replayRoutes,
        masker,
        _stageTick,
    ) { core, replay, m, nowMs ->
        buildStage(
            gatewayReady = core.gatewayReady,
            hubAddress = core.hubAddress,
            routes = core.traceRoutes.values.toList(),
            replayRoutes = replay,
            serves = core.history?.serves,
            masker = m,
            hueRegistry = hueRegistry,
            nowMs = nowMs,
            skewMs = core.skewMs,
            failureTags = director.failureTags.toMap(),
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            StageModel(
                mode = if (app.daemon.status.value.phase == DaemonPhase.RUNNING) StageMode.Idle else StageMode.Down,
                agents = emptyList(),
                moreAgents = 0,
                providers = emptyList(),
                moreProviders = 0,
                banner = null,
                footnotes = emptyList(),
                hubAddress = app.daemon.status.value.gatewayUrl.removePrefix("http://").removePrefix("https://"),
                inFlight = 0,
            ),
        )

    val requests: StateFlow<RequestsModel> = combine(
        _filterSel,
        _traceRoutes,
        _history,
        _selectedDayHistory,
        app.prefs.requestMetrics,
        masker,
    ) { arr ->
        val sel = arr[0] as FilterSelection
        @Suppress("UNCHECKED_CAST")
        val traceMap = arr[1] as Map<Long, RouteItem>
        val hist = arr[2] as RouteHistoryResponse?
        val dayHist = arr[3] as RouteHistoryResponse?
        @Suppress("UNCHECKED_CAST")
        val metrics = arr[4] as Set<String>
        val m = arr[5] as AccountMasker
        buildRequestRows(
            filter = sel.filter,
            day = sel.day,
            bySession = sel.bySession,
            traceRoutes = traceMap.values.toList(),
            todayHistory = hist,
            dayHistory = dayHist,
            metrics = metrics,
            masker = m,
            hueRegistry = hueRegistry,
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            RequestsModel(ReqFilter.Live, null, false, emptyList(), 0, 0, emptyList(), false),
        )

    val accounts: StateFlow<List<AcctProviderCard>> = combine(
        _history,
        _traceRoutes,
        masker,
    ) { hist, routes, m ->
        buildAccounts(hist, routes.values.toList(), m)
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val context: StateFlow<ContextView> = combine(
        _contextResp,
        _traceRoutes,
        _selectedSessionKey,
        _sessionDetail,
        _selectedPointIndex,
        _promptCache,
        _gonePoints,
        masker,
    ) { arr ->
        val ctx = arr[0] as ContextResponse?
        @Suppress("UNCHECKED_CAST")
        val traceMap = arr[1] as Map<Long, RouteItem>
        val selKey = arr[2] as String?
        val detail = arr[3] as ContextSession?
        val ptIdx = arr[4] as Int?
        @Suppress("UNCHECKED_CAST")
        val cache = arr[5] as Map<Long, PromptInfo?>
        @Suppress("UNCHECKED_CAST")
        val gone = arr[6] as Set<Long>
        val m = arr[7] as AccountMasker
        buildContextView(
            ctxResp = ctx,
            traceRoutes = traceMap.values.toList(),
            selectedSessionKey = selKey,
            sessionDetail = detail,
            selectedPointIndex = ptIdx,
            promptCache = cache,
            gonePointIds = gone,
            masker = m,
            nowMs = System.currentTimeMillis(),
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ContextView(emptyList(), null, "", null, 0, false, emptyList(), 0, "", 0, false),
        )

    init {
        // React to daemon phase transitions & catalog updates
        viewModelScope.launch {
            app.daemon.status.map { it.phase == DaemonPhase.RUNNING }.distinctUntilChanged().collect { running ->
                if (running && visible) {
                    startLoops()
                    loadGroups()
                } else if (!running) {
                    stopLoops()
                }
            }
        }
        viewModelScope.launch {
            app.catalogSync.catalogVersion.collect {
                if (visible && app.daemon.status.value.phase == DaemonPhase.RUNNING) {
                    loadGroups()
                }
            }
        }
    }

    fun setVisible(v: Boolean) {
        if (visible == v) return
        visible = v
        if (v) {
            if (app.daemon.status.value.phase == DaemonPhase.RUNNING) {
                startLoops()
                loadGroups()
            }
        } else {
            stopLoops()
        }
    }

    fun setContextVisible(v: Boolean) {
        val was = contextVisible
        contextVisible = v
        if (v && !was && visible && app.daemon.status.value.phase == DaemonPhase.RUNNING) {
            viewModelScope.launch { loadContextOnce() }
        }
    }

    fun refreshAll() {
        traceSeq = 0L
        traceOwners = null
        _selectedSessionKey.value = null
        _selectedPointIndex.value = null
        _dayHistoryCache.clear()
        if (visible && app.daemon.status.value.phase == DaemonPhase.RUNNING) {
            stopLoops()
            startLoops()
            loadGroups()
        }
    }

    fun reloadHistory() {
        if (app.daemon.status.value.phase != DaemonPhase.RUNNING) return
        viewModelScope.launch { loadTodayHistoryOnce() }
    }

    fun setFilter(filter: ReqFilter, day: String?) {
        _filterSel.value = _filterSel.value.copy(filter = filter, day = day)
        if (filter == ReqFilter.Today) {
            reloadHistory()
        } else if (filter == ReqFilter.Day && !day.isNullOrBlank()) {
            val cached = _dayHistoryCache[day]
            if (cached != null) {
                _selectedDayHistory.value = cached
            } else {
                viewModelScope.launch {
                    safeSuspendCatching { app.api.getRouteHistory(day) }.onSuccess { resp ->
                        _dayHistoryCache[day] = resp
                        if (_filterSel.value.day == day) _selectedDayHistory.value = resp
                    }
                }
            }
        }
    }

    fun setBySession(bySession: Boolean) {
        _filterSel.value = _filterSel.value.copy(bySession = bySession)
    }

    fun selectSession(key: String) {
        if (_selectedSessionKey.value == key) return
        _selectedSessionKey.value = key
        _selectedPointIndex.value = null
        val bar = context.value.sessions.firstOrNull { it.key == key } ?: return
        val ctxSess = _contextResp.value?.sessions?.firstOrNull { "${it.agent}::${it.key}" == key }
        viewModelScope.launch {
            safeSuspendCatching {
                app.api.getContextSession(
                    agent = bar.agent,
                    id = bar.sessionId,
                    from = ctxSess?.first?.takeIf { it.isNotBlank() },
                    to = ctxSess?.last?.takeIf { it.isNotBlank() },
                )
            }.onSuccess { detail ->
                if (_selectedSessionKey.value == key && detail != null) {
                    _sessionDetail.value = detail
                }
            }
        }
    }

    fun selectPoint(index: Int) {
        val pts = context.value.points
        if (pts.isEmpty()) return
        val clamped = index.coerceIn(0, pts.lastIndex)
        _selectedPointIndex.value = clamped
        val pt = pts[clamped]
        if (clamped == pts.lastIndex || pt.id <= 0L) return
        if (pt.id in promptLru || pt.id in _gonePoints.value) return

        viewModelScope.launch {
            val day = localDayOf(pt.time)
            safeSuspendCatching { app.api.getRouteDetail(pt.id, day) }
                .onSuccess { route ->
                    synchronized(promptLru) {
                        promptLru[pt.id] = route.prompt
                        _promptCache.value = HashMap(promptLru)
                    }
                }
                .onFailure { err ->
                    if (err is MagpieApiException && err.code == 404) {
                        _gonePoints.value = _gonePoints.value + pt.id
                    }
                }
        }
    }

    fun replayListed() {
        val listed = requests.value.rows.map { it.route }
        director.replay(listed)
    }

    fun stopReplay() {
        director.stopReplay()
    }

    fun toggleProvider(id: String) {
        val cur = _collapsedProviders.value
        _collapsedProviders.value = if (id in cur) cur - id else cur + id
    }

    fun saveGroup(payload: JsonObject, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = safeSuspendCatching {
                app.catalogSync.runGroupsMutation { app.api.saveGroup(payload) }
            }
            res.onSuccess { resp ->
                app.uiCache.routingGroups = resp.groups
                _groups.value = _groups.value.copy(groups = resp.groups, loaded = true)
                onDone(Result.success(Unit))
            }.onFailure { onDone(Result.failure(it)) }
        }
    }

    fun switchGroup(id: String, on: Boolean, onError: (Throwable) -> Unit) {
        viewModelScope.launch {
            safeSuspendCatching {
                app.catalogSync.runGroupsMutation { app.api.switchGroup(id, on) }
            }.onSuccess { resp ->
                app.uiCache.routingGroups = resp.groups
                _groups.value = _groups.value.copy(groups = resp.groups, loaded = true)
            }.onFailure(onError)
        }
    }

    fun deleteGroup(id: String, onDone: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val res = safeSuspendCatching {
                app.catalogSync.runGroupsMutation { app.api.deleteGroup(id) }
            }
            res.onSuccess { resp ->
                app.uiCache.routingGroups = resp.groups
                _groups.value = _groups.value.copy(groups = resp.groups, loaded = true)
                onDone(Result.success(Unit))
            }.onFailure { onDone(Result.failure(it)) }
        }
    }

    private fun startLoops() {
        if (traceLoopJob == null || traceLoopJob?.isActive != true) {
            traceLoopJob = viewModelScope.launch { runTraceLoop() }
        }
        if (historyLoopJob == null || historyLoopJob?.isActive != true) {
            historyLoopJob = viewModelScope.launch {
                while (visible && app.daemon.status.value.phase == DaemonPhase.RUNNING) {
                    loadTodayHistoryOnce()
                    delay(15_000L)
                }
            }
        }
        if (contextLoopJob == null || contextLoopJob?.isActive != true) {
            contextLoopJob = viewModelScope.launch {
                while (visible && app.daemon.status.value.phase == DaemonPhase.RUNNING) {
                    if (contextVisible) {
                        loadContextOnce()
                    }
                    delay(20_000L)
                }
            }
        }
    }

    private fun stopLoops() {
        traceLoopJob?.cancel()
        traceLoopJob = null
        historyLoopJob?.cancel()
        historyLoopJob = null
        contextLoopJob?.cancel()
        contextLoopJob = null
        doneHistoryDebounceJob?.cancel()
        doneContextDebounceJob?.cancel()
        lingerTimerJob?.cancel()
    }

    private suspend fun runTraceLoop() {
        var backoffMs = 1000L
        var consecutiveErrors = 0
        var waitSupported = true
        var fastEmptyCount = 0

        while (visible && app.daemon.status.value.phase == DaemonPhase.RUNNING) {
            val t0 = System.currentTimeMillis()
            val res = safeSuspendCatching {
                app.api.getTrace(after = traceSeq, wait = waitSupported, owners = traceOwners)
            }
            val now = System.currentTimeMillis()
            res.onSuccess { resp ->
                backoffMs = 1000L
                consecutiveErrors = 0
                val merged = mergeTrace(_traceRoutes.value, traceSeq, resp)
                val changed = resp.routes.isNotEmpty()
                traceSeq = resp.seq
                traceOwners = resp.owners
                _traceMine.value = resp.mine
                parseGoTime(resp.now)?.toEpochMilli()?.let { serverMs ->
                    _skewMs.value = serverMs - now
                }
                _traceRoutes.value = merged
                _stageTick.value = now

                val sortedList = merged.values.sortedByDescending { it.id }
                app.uiCache.routes = sortedList
                app.uiCache.traceTotals = resp.totals
                director.onRoutesUpdated(sortedList, now)

                // Detect newly completed routes (including fast <300ms routes) to trigger debounced history/context refreshes
                val curInFlight = sortedList.filter { !it.done }.map { it.id }.toSet()
                val curDone = sortedList.filter { it.done }.map { it.id }.toSet()
                val newlyFinishedFromFlight = prevInFlightIds - curInFlight
                val newlySeenDone = if (doneBaselinePrimed) curDone - seenDoneIds else emptySet()
                doneBaselinePrimed = true
                prevInFlightIds = curInFlight
                seenDoneIds = curDone
                if (newlyFinishedFromFlight.isNotEmpty() || newlySeenDone.isNotEmpty()) {
                    scheduleDoneRefreshes()
                    scheduleLingerExit()
                } else if (curInFlight.isEmpty() && curDone.isNotEmpty()) {
                    scheduleLingerExit()
                }

                // Fallback detection if remote server ignores wait=1
                val dt = now - t0
                if (waitSupported && curInFlight.isEmpty() && !changed && dt < 150L) {
                    fastEmptyCount++
                    if (fastEmptyCount >= 2) waitSupported = false
                } else {
                    fastEmptyCount = 0
                }

                if (curInFlight.isNotEmpty()) {
                    val floor = (300L - dt).coerceAtLeast(0L)
                    if (floor > 0L) delay(floor)
                } else if (!waitSupported) {
                    delay(2500L)
                }
            }.onFailure {
                consecutiveErrors++
                if (consecutiveErrors >= 2) {
                    traceSeq = 0L
                    traceOwners = null
                }
                delay(backoffMs)
                backoffMs = (backoffMs * 2L).coerceAtMost(10_000L)
            }
        }
    }

    private fun scheduleDoneRefreshes() {
        doneHistoryDebounceJob?.cancel()
        doneHistoryDebounceJob = viewModelScope.launch {
            delay(1500L)
            if (visible) loadTodayHistoryOnce()
        }
        doneContextDebounceJob?.cancel()
        doneContextDebounceJob = viewModelScope.launch {
            delay(3000L)
            if (visible && contextVisible) loadContextOnce()
        }
    }

    private fun scheduleLingerExit() {
        lingerTimerJob?.cancel()
        lingerTimerJob = viewModelScope.launch {
            delay(STAGE_LINGER_MS + 350L)
            _stageTick.value = System.currentTimeMillis()
        }
    }

    private suspend fun loadTodayHistoryOnce() {
        safeSuspendCatching { app.api.getRouteHistory(null) }.onSuccess { resp ->
            _history.value = resp
            app.uiCache.routeHistory = resp
        }
    }

    private suspend fun loadContextOnce() {
        safeSuspendCatching { app.api.getContext(days = 1) }.onSuccess { resp ->
            _contextResp.value = resp
            app.uiCache.contextResp = resp
            // Refresh selected live session's full point series if one is selected
            val activeKey = _selectedSessionKey.value
            if (activeKey != null) {
                val s = resp.sessions.firstOrNull { "${it.agent}::${it.key}" == activeKey }
                if (s != null) {
                    safeSuspendCatching {
                        app.api.getContextSession(s.agent, s.key, s.first.ifBlank { null }, s.last.ifBlank { null })
                    }.onSuccess { detail ->
                        if (detail != null && _selectedSessionKey.value == activeKey) {
                            _sessionDetail.value = detail
                        }
                    }
                }
            }
        }
    }

    private fun loadGroups() {
        viewModelScope.launch {
            safeSuspendCatching { app.api.getGroups() }.onSuccess { resp ->
                app.uiCache.routingGroups = resp.groups
                app.uiCache.groupModelRefs = resp.models
                app.uiCache.routingLoaded = true
                _groups.value = GroupsState(resp.groups, resp.models, loaded = true)
            }
        }
    }

    override fun onCleared() {
        stopLoops()
        director.stopReplay()
        super.onCleared()
    }

    companion object {
        fun factory(app: MagpieApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T = RoutingViewModel(app) as T
            }
    }
}
