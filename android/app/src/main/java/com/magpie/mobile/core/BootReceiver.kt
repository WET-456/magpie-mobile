package com.magpie.mobile.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != "android.intent.action.QUICKBOOT_POWERON" &&
            action != "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            return
        }
        val prefs = MagpiePreferences(context)
        if (!prefs.autoStartOnBoot || prefs.runMode.value != RunMode.LOCAL) return

        val stamp = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date())
        val ok = MagpieForegroundService.start(context)
        if (ok) {
            prefs.lastBootStartStatus = "已于 $stamp 自动拉起"
            Log.i(TAG, "Auto-started MagpieForegroundService on $action")
        } else {
            prefs.lastBootStartStatus = "$stamp 被系统拦截（需放行电池优化与自启动）"
            Log.w(TAG, "Boot auto-start blocked by Android background FGS restriction on $action")
        }
    }

    companion object {
        private const val TAG = "MagpieBootReceiver"
    }
}
