package com.magpie.mobile.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

class MagpiePreferences(context: Context) {
    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("magpie_mobile_prefs", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    // Desktop-parity accent color (#rrggbb; "" keeps Magpie's default palette).
    private val _accentHex = MutableStateFlow(sp.getString(KEY_ACCENT_HEX, "") ?: "")
    val accentHex: StateFlow<String> = _accentHex.asStateFlow()

    // Custom background image version stamp (0 = no wallpaper), visibility 10..100%, and quick-hide toggle.
    private val _wallpaperVersion = MutableStateFlow(sp.getLong(KEY_WALLPAPER_VERSION, 0L))
    val wallpaperVersion: StateFlow<Long> = _wallpaperVersion.asStateFlow()

    private val _wallpaperShow = MutableStateFlow(sp.getInt(KEY_WALLPAPER_SHOW, 24).coerceIn(10, 100))
    val wallpaperShow: StateFlow<Int> = _wallpaperShow.asStateFlow()

    private val _wallpaperOff = MutableStateFlow(sp.getBoolean(KEY_WALLPAPER_OFF, false))
    val wallpaperOff: StateFlow<Boolean> = _wallpaperOff.asStateFlow()

    // Automatic update preferences (App GitHub Releases + Magpie Plugins).
    private val _autoCheckAppUpdate = MutableStateFlow(sp.getBoolean(KEY_AUTO_CHECK_APP_UPDATE, true))
    val autoCheckAppUpdate: StateFlow<Boolean> = _autoCheckAppUpdate.asStateFlow()

    private val _autoUpdatePlugins = MutableStateFlow(sp.getBoolean(KEY_AUTO_UPDATE_PLUGINS, true))
    val autoUpdatePlugins: StateFlow<Boolean> = _autoUpdatePlugins.asStateFlow()

    private val _updateIntervalHours = MutableStateFlow(sp.getInt(KEY_UPDATE_INTERVAL_HOURS, 6).coerceIn(1, 168))
    val updateIntervalHours: StateFlow<Int> = _updateIntervalHours.asStateFlow()

    private val _language = MutableStateFlow(sp.getString(KEY_LANG, "zh") ?: "zh")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _runMode = MutableStateFlow(readRunMode())
    val runMode: StateFlow<RunMode> = _runMode.asStateFlow()

    // Customizable bottom navigation tabs (initial 4 tabs: Agent, Providers, Usage, Settings;
    // users can optionally toggle Routing / Plugins / Masking onto the bottom bar in Settings).
    private val _showRoutingTab = MutableStateFlow(sp.getBoolean(KEY_TAB_ROUTING, false))
    val showRoutingTab: StateFlow<Boolean> = _showRoutingTab.asStateFlow()

    private val _showPluginsTab = MutableStateFlow(sp.getBoolean(KEY_TAB_PLUGINS, false))
    val showPluginsTab: StateFlow<Boolean> = _showPluginsTab.asStateFlow()

    private val _showMaskingTab = MutableStateFlow(sp.getBoolean(KEY_TAB_MASKING, false))
    val showMaskingTab: StateFlow<Boolean> = _showMaskingTab.asStateFlow()

    // Selective plugin display: hide desktop-only / Agent-kind plugins by default;
    // reveal only when user explicitly opts in.
    private val _showDesktopAgentPlugins = MutableStateFlow(sp.getBoolean(KEY_SHOW_DESKTOP_PLUGINS, false))
    val showDesktopAgentPlugins: StateFlow<Boolean> = _showDesktopAgentPlugins.asStateFlow()

    // Home screen minimal Agent visibility (explicitly enabled / disabled agents).
    private val _pinnedAgentIds = MutableStateFlow(readCsvSet(KEY_PINNED_AGENTS))
    val pinnedAgentIds: StateFlow<Set<String>> = _pinnedAgentIds.asStateFlow()

    private val _disabledAgentIds = MutableStateFlow(readCsvSet(KEY_DISABLED_AGENTS))
    val disabledAgentIds: StateFlow<Set<String>> = _disabledAgentIds.asStateFlow()

    // Routing screen preferences (account masking, context treemap/grid look, request metric columns).
    private val _maskAccounts = MutableStateFlow(sp.getBoolean(KEY_ROUTING_MASK, false))
    val maskAccounts: StateFlow<Boolean> = _maskAccounts.asStateFlow()

    private val _ctxLook = MutableStateFlow(sp.getString(KEY_ROUTING_CTX_LOOK, "map") ?: "map")
    val ctxLook: StateFlow<String> = _ctxLook.asStateFlow()

    private val _requestMetrics = MutableStateFlow(
        sp.getString(KEY_ROUTING_METRICS, null)?.let { raw ->
            raw.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
        } ?: DEFAULT_REQUEST_METRICS,
    )
    val requestMetrics: StateFlow<Set<String>> = _requestMetrics.asStateFlow()

    var webKey: String
        get() {
            val existing = sp.getString(KEY_WEB_KEY, null)
            if (!existing.isNullOrBlank() && existing.length >= 16) return existing
            val bytes = ByteArray(16)
            SecureRandom().nextBytes(bytes)
            val generated = bytes.joinToString("") { "%02x".format(it) }
            sp.edit().putString(KEY_WEB_KEY, generated).apply()
            return generated
        }
        set(value) {
            sp.edit().putString(KEY_WEB_KEY, value).apply()
        }

    var gatewayPort: Int
        get() = sp.getInt(KEY_GATEWAY_PORT, 3425).coerceIn(1024, 65535)
        set(value) {
            sp.edit().putInt(KEY_GATEWAY_PORT, value.coerceIn(1024, 65535)).apply()
        }

    var webPort: Int
        get() = sp.getInt(KEY_WEB_PORT, 3430).coerceIn(1024, 65535)
        set(value) {
            sp.edit().putInt(KEY_WEB_PORT, value.coerceIn(1024, 65535)).apply()
        }

    var remoteUrl: String
        get() = sp.getString(KEY_REMOTE_URL, "") ?: ""
        set(value) {
            sp.edit().putString(KEY_REMOTE_URL, value.trim().trimEnd('/')).apply()
        }

    var remoteKey: String
        get() = sp.getString(KEY_REMOTE_KEY, "") ?: ""
        set(value) {
            sp.edit().putString(KEY_REMOTE_KEY, value.trim()).apply()
        }

    var keepWakeLock: Boolean
        get() = sp.getBoolean(KEY_WAKE_LOCK, true)
        set(value) {
            sp.edit().putBoolean(KEY_WAKE_LOCK, value).apply()
        }

    /** When true, local `magpie serve --web` binds `0.0.0.0:<webPort>` (guarded by MAGPIE_WEB_KEY) for PC/Phone remote control. */
    var lanWebAccess: Boolean
        get() = sp.getBoolean(KEY_LAN_WEB_ACCESS, false)
        set(value) {
            sp.edit().putBoolean(KEY_LAN_WEB_ACCESS, value).apply()
        }

    fun setThemeMode(mode: ThemeMode) {
        sp.edit().putString(KEY_THEME, mode.name).apply()
        _themeMode.value = mode
    }

    fun setAccentHex(hex: String) {
        val clean = hex.trim().lowercase()
        sp.edit().putString(KEY_ACCENT_HEX, clean).apply()
        _accentHex.value = clean
    }

    fun setWallpaperVersion(version: Long) {
        sp.edit().putLong(KEY_WALLPAPER_VERSION, version).apply()
        _wallpaperVersion.value = version
    }

    fun setWallpaperShow(show: Int) {
        val clamped = show.coerceIn(10, 100)
        sp.edit().putInt(KEY_WALLPAPER_SHOW, clamped).apply()
        _wallpaperShow.value = clamped
    }

    fun setWallpaperOff(off: Boolean) {
        sp.edit().putBoolean(KEY_WALLPAPER_OFF, off).apply()
        _wallpaperOff.value = off
    }

    fun setAutoCheckAppUpdate(on: Boolean) {
        sp.edit().putBoolean(KEY_AUTO_CHECK_APP_UPDATE, on).apply()
        _autoCheckAppUpdate.value = on
    }

    fun setAutoUpdatePlugins(on: Boolean) {
        sp.edit().putBoolean(KEY_AUTO_UPDATE_PLUGINS, on).apply()
        _autoUpdatePlugins.value = on
    }

    fun setUpdateIntervalHours(hours: Int) {
        val clamped = hours.coerceIn(1, 168)
        sp.edit().putInt(KEY_UPDATE_INTERVAL_HOURS, clamped).apply()
        _updateIntervalHours.value = clamped
    }

    var lastAppUpdateCheckAt: Long
        get() = sp.getLong(KEY_LAST_APP_UPDATE_CHECK, 0L)
        set(value) {
            sp.edit().putLong(KEY_LAST_APP_UPDATE_CHECK, value).apply()
        }

    var skippedAppVersion: String
        get() = sp.getString(KEY_SKIPPED_APP_VERSION, "") ?: ""
        set(value) {
            sp.edit().putString(KEY_SKIPPED_APP_VERSION, value.trim()).apply()
        }

    fun setLanguage(lang: String) {
        val norm = if (lang == "en") "en" else "zh"
        sp.edit().putString(KEY_LANG, norm).apply()
        _language.value = norm
    }

    fun setRunMode(mode: RunMode) {
        sp.edit().putString(KEY_RUN_MODE, mode.name).apply()
        _runMode.value = mode
    }

    fun setShowRoutingTab(show: Boolean) {
        sp.edit().putBoolean(KEY_TAB_ROUTING, show).apply()
        _showRoutingTab.value = show
    }

    fun setShowPluginsTab(show: Boolean) {
        sp.edit().putBoolean(KEY_TAB_PLUGINS, show).apply()
        _showPluginsTab.value = show
    }

    fun setShowMaskingTab(show: Boolean) {
        sp.edit().putBoolean(KEY_TAB_MASKING, show).apply()
        _showMaskingTab.value = show
    }

    fun setShowDesktopAgentPlugins(show: Boolean) {
        sp.edit().putBoolean(KEY_SHOW_DESKTOP_PLUGINS, show).apply()
        _showDesktopAgentPlugins.value = show
    }

    fun setMaskAccounts(mask: Boolean) {
        sp.edit().putBoolean(KEY_ROUTING_MASK, mask).apply()
        _maskAccounts.value = mask
    }

    fun setCtxLook(look: String) {
        val norm = if (look == "grid") "grid" else "map"
        sp.edit().putString(KEY_ROUTING_CTX_LOOK, norm).apply()
        _ctxLook.value = norm
    }

    fun setRequestMetrics(metrics: Set<String>) {
        writeCsvSet(KEY_ROUTING_METRICS, metrics)
        _requestMetrics.value = metrics
    }

    fun setAgentPinned(agentId: String, pinned: Boolean) {
        val nextPinned = if (pinned) _pinnedAgentIds.value + agentId else _pinnedAgentIds.value - agentId
        val nextDisabled = if (pinned) _disabledAgentIds.value - agentId else _disabledAgentIds.value
        writeCsvSet(KEY_PINNED_AGENTS, nextPinned)
        writeCsvSet(KEY_DISABLED_AGENTS, nextDisabled)
        _pinnedAgentIds.value = nextPinned
        _disabledAgentIds.value = nextDisabled
    }

    fun setAgentHomeActive(agentId: String, active: Boolean) {
        if (active) {
            val nextPinned = _pinnedAgentIds.value + agentId
            val nextDisabled = _disabledAgentIds.value - agentId
            writeCsvSet(KEY_PINNED_AGENTS, nextPinned)
            writeCsvSet(KEY_DISABLED_AGENTS, nextDisabled)
            _pinnedAgentIds.value = nextPinned
            _disabledAgentIds.value = nextDisabled
        } else {
            val nextPinned = _pinnedAgentIds.value - agentId
            val nextDisabled = _disabledAgentIds.value + agentId
            writeCsvSet(KEY_PINNED_AGENTS, nextPinned)
            writeCsvSet(KEY_DISABLED_AGENTS, nextDisabled)
            _pinnedAgentIds.value = nextPinned
            _disabledAgentIds.value = nextDisabled
        }
    }

    fun agentCallerKeyId(agentId: String): String =
        sp.getString("agent_key_id_$agentId", "") ?: ""

    fun agentCallerKeySecret(agentId: String): String =
        sp.getString("agent_key_secret_$agentId", "") ?: ""

    fun setAgentCallerKey(agentId: String, keyId: String, secret: String) {
        sp.edit()
            .putString("agent_key_id_$agentId", keyId)
            .putString("agent_key_secret_$agentId", secret)
            .apply()
    }

    fun agentSelectedModel(agentId: String): String =
        sp.getString("agent_model_$agentId", "") ?: ""

    fun setAgentSelectedModel(agentId: String, model: String) {
        sp.edit().putString("agent_model_$agentId", model).apply()
    }

    fun agentSafTreeUri(agentId: String): String =
        sp.getString("agent_saf_tree_$agentId", "") ?: ""

    fun setAgentSafTreeUri(agentId: String, uri: String) {
        sp.edit().putString("agent_saf_tree_$agentId", uri).apply()
    }

    fun agentLastSyncedAt(agentId: String): Long =
        sp.getLong("agent_synced_at_$agentId", 0L)

    fun setAgentLastSyncedAt(agentId: String, millis: Long = System.currentTimeMillis()) {
        sp.edit().putLong("agent_synced_at_$agentId", millis).apply()
    }

    var onboardingDone: Boolean
        get() = sp.getBoolean(KEY_ONBOARDING_DONE, false)
        set(value) {
            sp.edit().putBoolean(KEY_ONBOARDING_DONE, value).apply()
        }

    fun isAgentEnabled(agentId: String): Boolean =
        agentId in _pinnedAgentIds.value && agentId !in _disabledAgentIds.value

    fun setAgentEnabled(agentId: String, enabled: Boolean) {
        setAgentHomeActive(agentId, enabled)
    }

    private fun readCsvSet(key: String): Set<String> =
        (sp.getString(key, "") ?: "")
            .split(',')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()

    private fun writeCsvSet(key: String, values: Set<String>) {
        sp.edit().putString(key, values.sorted().joinToString(",")).apply()
    }

    private fun readThemeMode(): ThemeMode =
        runCatching { ThemeMode.valueOf(sp.getString(KEY_THEME, ThemeMode.SYSTEM.name) ?: ThemeMode.SYSTEM.name) }
            .getOrDefault(ThemeMode.SYSTEM)

    private fun readRunMode(): RunMode =
        runCatching { RunMode.valueOf(sp.getString(KEY_RUN_MODE, RunMode.LOCAL.name) ?: RunMode.LOCAL.name) }
            .getOrDefault(RunMode.LOCAL)

    companion object {
        private const val KEY_WEB_KEY = "web_key"
        private const val KEY_GATEWAY_PORT = "gateway_port"
        private const val KEY_WEB_PORT = "web_port"
        private const val KEY_RUN_MODE = "run_mode"
        private const val KEY_REMOTE_URL = "remote_url"
        private const val KEY_REMOTE_KEY = "remote_key"
        private const val KEY_THEME = "theme_mode"
        private const val KEY_ACCENT_HEX = "accent_hex"
        private const val KEY_WALLPAPER_VERSION = "wallpaper_version"
        private const val KEY_WALLPAPER_SHOW = "wallpaper_show"
        private const val KEY_WALLPAPER_OFF = "wallpaper_off"
        private const val KEY_AUTO_CHECK_APP_UPDATE = "auto_check_app_update"
        private const val KEY_AUTO_UPDATE_PLUGINS = "auto_update_plugins"
        private const val KEY_UPDATE_INTERVAL_HOURS = "update_interval_hours"
        private const val KEY_LAST_APP_UPDATE_CHECK = "last_app_update_check_at"
        private const val KEY_SKIPPED_APP_VERSION = "skipped_app_version"
        private const val KEY_LANG = "language"
        private const val KEY_WAKE_LOCK = "keep_wake_lock"
        private const val KEY_LAN_WEB_ACCESS = "lan_web_access"
        private const val KEY_TAB_ROUTING = "tab_show_routing"
        private const val KEY_TAB_PLUGINS = "tab_show_plugins"
        private const val KEY_TAB_MASKING = "tab_show_masking"
        private const val KEY_SHOW_DESKTOP_PLUGINS = "show_desktop_agent_plugins"
        private const val KEY_PINNED_AGENTS = "pinned_home_agents"
        private const val KEY_DISABLED_AGENTS = "disabled_home_agents"
        private const val KEY_ONBOARDING_DONE = "onboarding_done_v1"
        private const val KEY_ROUTING_MASK = "routing_mask_accounts"
        private const val KEY_ROUTING_CTX_LOOK = "routing_ctx_look"
        private const val KEY_ROUTING_METRICS = "routing_request_metrics"

        val DEFAULT_REQUEST_METRICS: Set<String> = setOf("dur", "ttft", "tok", "cache", "speed", "cost")
    }
}
