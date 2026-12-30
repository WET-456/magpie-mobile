package com.magpie.mobile

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.magpie.mobile.core.MagpieForegroundService
import com.magpie.mobile.core.RunMode
import com.magpie.mobile.ui.MagpieApp

class MainActivity : ComponentActivity() {
    private var deepLinkView by mutableStateOf<String?>(null)

    private val notifLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* quiet even if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Dismiss Android 12+ static full-screen splash immediately so our custom drop-in animation runs
            splashScreen.setOnExitAnimationListener { view -> view.remove() }
        }
        enableEdgeToEdge()

        val app = application as MagpieApplication
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (app.prefs.runMode.value == RunMode.LOCAL) {
            MagpieForegroundService.start(this)
        } else {
            app.daemon.startIfNeeded()
        }

        handleIntent(intent)

        setContent {
            MagpieApp(
                app = app,
                deepLinkView = deepLinkView,
                onDeepLinkConsumed = { deepLinkView = null },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as MagpieApplication
        if (app.prefs.runMode.value == RunMode.LOCAL) {
            MagpieForegroundService.start(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme.equals("magpie", ignoreCase = true)) {
            deepLinkView = when (data.host?.lowercase()) {
                "plugin", "plugins" -> "plugins"
                "provider", "providers", "import" -> "providers"
                "routing" -> "routing"
                "masking" -> "masking"
                "settings" -> "settings"
                else -> null
            }
        }
    }
}
