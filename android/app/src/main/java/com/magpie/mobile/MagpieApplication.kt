package com.magpie.mobile

import android.app.Application
import com.magpie.mobile.core.MagpieDaemonManager
import com.magpie.mobile.core.MagpiePreferences
import com.magpie.mobile.data.MagpieApiClient

class MagpieApplication : Application() {
    lateinit var prefs: MagpiePreferences
        private set
    lateinit var daemon: MagpieDaemonManager
        private set
    lateinit var api: MagpieApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = MagpiePreferences(this)
        daemon = MagpieDaemonManager(this, prefs)
        api = MagpieApiClient(prefs, daemon)
    }
}
