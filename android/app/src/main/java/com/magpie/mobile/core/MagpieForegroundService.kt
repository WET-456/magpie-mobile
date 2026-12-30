package com.magpie.mobile.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.magpie.mobile.MagpieApplication
import com.magpie.mobile.MainActivity
import com.magpie.mobile.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MagpieForegroundService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusJob: Job? = null
    private var heartbeatJob: Job? = null
    private var proxyDebounceJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        registerNetworkMonitor()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as MagpieApplication
        when (intent?.action) {
            ACTION_STOP -> {
                heartbeatJob?.cancel()
                heartbeatJob = null
                releaseLocks()
                stopForeground(STOP_FOREGROUND_REMOVE)
                serviceScope.launch(Dispatchers.IO) {
                    app.daemon.stop()
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_RESTART -> {
                serviceScope.launch(Dispatchers.IO) {
                    app.daemon.restart()
                }
            }
            else -> {
                app.daemon.startIfNeeded()
            }
        }

        val notif = buildNotification(app.daemon.status.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, notif)
        }

        if (app.prefs.keepWakeLock) acquireLocks() else releaseLocks()

        if (statusJob == null) {
            statusJob = serviceScope.launch {
                app.daemon.status.collect { st ->
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    nm.notify(NOTIF_ID, buildNotification(st))
                }
            }
        }
        if (heartbeatJob == null) {
            heartbeatJob = serviceScope.launch(Dispatchers.IO) {
                while (isActive) {
                    delay(HEARTBEAT_INTERVAL_MS)
                    if (app.prefs.runMode.value != RunMode.LOCAL) continue
                    if (app.prefs.keepWakeLock) acquireLocks() else releaseLocks()
                    app.daemon.startIfNeeded()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterNetworkMonitor()
        proxyDebounceJob?.cancel()
        heartbeatJob?.cancel()
        statusJob?.cancel()
        serviceScope.cancel()
        releaseLocks()
        super.onDestroy()
    }

    private fun registerNetworkMonitor() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = scheduleProxyCheck()
            override fun onLost(network: Network) = scheduleProxyCheck()
            override fun onLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) = scheduleProxyCheck()
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }.onFailure {
            Log.w(TAG, "Failed to register NetworkCallback: ${it.message}")
        }
    }

    private fun unregisterNetworkMonitor() {
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun scheduleProxyCheck() {
        val app = application as? MagpieApplication ?: return
        if (app.prefs.runMode.value != RunMode.LOCAL) return
        proxyDebounceJob?.cancel()
        proxyDebounceJob = serviceScope.launch(Dispatchers.IO) {
            delay(1_500L)
            val st = app.daemon.status.value
            if (st.phase != DaemonPhase.RUNNING || st.isRemote) return@launch
            val currentProxy = app.daemon.currentSystemProxy()
            val bootedProxy = app.daemon.activeSystemProxy
            if (currentProxy != bootedProxy) {
                app.daemon.appendLog(
                    "[android] system proxy changed (${bootedProxy.ifBlank { "direct" }} -> ${currentProxy.ifBlank { "direct" }}); restarting gateway",
                )
                app.daemon.restart()
            }
        }
    }

    private fun acquireLocks() {
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (pm != null) {
                val existing = wakeLock
                if (existing == null || !existing.isHeld) {
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "magpie:gateway").apply {
                        setReferenceCounted(false)
                        acquire(WAKE_LOCK_TIMEOUT_MS)
                    }
                } else {
                    existing.acquire(WAKE_LOCK_TIMEOUT_MS)
                }
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            if (wm != null && wifiLock?.isHeld != true) {
                @Suppress("DEPRECATION")
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "magpie:wifi").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            // Remove legacy IMPORTANCE_LOW channel that OEM ROMs hid from the status bar & froze aggressively.
            runCatching { nm.deleteNotificationChannel(LEGACY_CHANNEL_ID) }
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notif_channel_gateway),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ).apply {
                    description = getString(R.string.notif_channel_gateway_desc)
                    setShowBadge(false)
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(st: DaemonStatus): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply { flags = Intent.FLAG_ACTIVITY_SINGLE_TOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val restartIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, MagpieForegroundService::class.java).apply { action = ACTION_RESTART },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, MagpieForegroundService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = when {
            st.isRemote -> "远程模式 · ${st.webUrl}"
            st.phase == DaemonPhase.RUNNING -> "运行中 · ${st.gatewayUrl.removePrefix("http://")}"
            st.phase == DaemonPhase.STARTING -> "正在启动本机网关…"
            st.phase == DaemonPhase.ERROR -> st.error ?: "网关异常，正在自动恢复"
            else -> "已停止"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_magpie)
            .setContentTitle("Magpie 本地网关")
            .setContentText(text)
            .setContentIntent(openIntent)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(st.phase == DaemonPhase.RUNNING || st.phase == DaemonPhase.STARTING)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .addAction(0, "重启", restartIntent)
            .addAction(0, "停止", stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "MagpieFGS"
        private const val LEGACY_CHANNEL_ID = "magpie_gateway"
        const val CHANNEL_ID = "magpie_gateway_v2"
        const val NOTIF_ID = 3425
        private const val WAKE_LOCK_TIMEOUT_MS = 12 * 60 * 60 * 1000L
        private const val HEARTBEAT_INTERVAL_MS = 10 * 60 * 1000L

        const val ACTION_START = "com.magpie.mobile.action.START"
        const val ACTION_STOP = "com.magpie.mobile.action.STOP"
        const val ACTION_RESTART = "com.magpie.mobile.action.RESTART"

        fun start(context: Context): Boolean = runCatching {
            val intent = Intent(context, MagpieForegroundService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
            true
        }.getOrElse { err ->
            Log.w(TAG, "Unable to start foreground service: ${err.javaClass.simpleName}: ${err.message}")
            false
        }

        fun stop(context: Context) {
            runCatching {
                val intent = Intent(context, MagpieForegroundService::class.java).apply { action = ACTION_STOP }
                context.startService(intent)
            }
        }

        fun restart(context: Context) {
            runCatching {
                val intent = Intent(context, MagpieForegroundService::class.java).apply { action = ACTION_RESTART }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}
