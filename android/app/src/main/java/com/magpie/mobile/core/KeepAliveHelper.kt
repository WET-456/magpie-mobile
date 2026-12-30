package com.magpie.mobile.core

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class KeepAliveHealth(
    val batteryOptimizedOut: Boolean,
    val notificationsEnabled: Boolean,
) {
    val fullyProtected: Boolean get() = batteryOptimizedOut && notificationsEnabled
}

/**
 * Inspects Android background keep-alive status so users on Android 14/15/16 & Chinese OEM ROMs
 * (HyperOS, ColorOS, OriginOS, HarmonyOS) can exempt Magpie from aggressive background freezing /
 * eBPF loopback throttling that causes `UND_ERR_CONNECT_TIMEOUT (127.0.0.1:3425)` in dsh-go and
 * other mobile Agents.
 */
object KeepAliveHelper {
    fun check(context: Context): KeepAliveHealth {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoring = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { pm?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(true)
        } else {
            true
        }
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val notifEnabled = notifGranted &&
            runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
        return KeepAliveHealth(
            batteryOptimizedOut = ignoring,
            notificationsEnabled = notifEnabled,
        )
    }

    @SuppressLint("BatteryLife")
    fun openBatteryExemption(context: Context) {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching { context.startActivity(direct); true }.getOrDefault(false)
        if (!started) {
            openAppBatterySettings(context)
        }
    }

    fun openAppBatterySettings(context: Context) {
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching { context.startActivity(fallback); true }.getOrDefault(false)
        if (!ok) openAppDetailsSettings(context)
    }

    fun openNotificationSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(intent) }
    }

    /**
     * Jumps directly into the OEM ROM's Auto-Start / Background Keep-Alive manager when available
     * (HyperOS / MIUI, ColorOS / OnePlus / Realme, OriginOS / vivo, HarmonyOS / EMUI, Samsung),
     * falling back cleanly to the app's system details page.
     */
    fun openOemAutoStartSettings(context: Context): Boolean {
        val candidates = listOf(
            // Xiaomi / HyperOS / MIUI
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            // OPPO / OnePlus / Realme (ColorOS / OxygenOS)
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oplus.battery", "com.oplus.powermanager.fuelgaue.PowerUsageModelActivity"),
            ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            // vivo / iQOO (OriginOS / FuntouchOS)
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            // Huawei / Honor (HarmonyOS / EMUI / MagicOS)
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            ComponentName("com.hihonor.systemmanager", "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            // Samsung One UI
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
        )
        val pm = context.packageManager
        for (cn in candidates) {
            val intent = Intent().apply {
                component = cn
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val resolvable = runCatching {
                pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
            }.getOrDefault(false)
            if (resolvable) {
                val ok = runCatching { context.startActivity(intent); true }.getOrDefault(false)
                if (ok) return true
            }
        }
        openAppDetailsSettings(context)
        return false
    }

    fun openAppDetailsSettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }
    }
}
