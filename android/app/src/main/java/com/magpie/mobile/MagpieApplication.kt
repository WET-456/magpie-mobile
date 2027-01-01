package com.magpie.mobile

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.magpie.mobile.core.AndroidBrowserBridge
import com.magpie.mobile.core.AppPreloader
import com.magpie.mobile.core.CatalogSyncCoordinator
import com.magpie.mobile.core.MagpieDaemonManager
import com.magpie.mobile.core.MagpiePreferences
import com.magpie.mobile.core.UpdateCoordinator
import com.magpie.mobile.data.MagpieApiClient
import com.magpie.mobile.data.MagpieUiCache
import com.magpie.mobile.plugins.PluginCatalogStore

class MagpieApplication : Application(), ImageLoaderFactory {
    lateinit var prefs: MagpiePreferences
        private set
    lateinit var browserBridge: AndroidBrowserBridge
        private set
    lateinit var daemon: MagpieDaemonManager
        private set
    lateinit var api: MagpieApiClient
        private set
    lateinit var catalogSync: CatalogSyncCoordinator
        private set
    lateinit var pluginCatalog: PluginCatalogStore
        private set
    lateinit var preloader: AppPreloader
        private set
    lateinit var updates: UpdateCoordinator
        private set
    val uiCache: MagpieUiCache = MagpieUiCache()
    var hasPlayedEntranceAnim: Boolean = false

    override fun onCreate() {
        super.onCreate()
        prefs = MagpiePreferences(this)
        browserBridge = AndroidBrowserBridge(this, prefs).apply { start() }
        daemon = MagpieDaemonManager(this, prefs, browserBridge)
        api = MagpieApiClient(prefs, daemon)
        catalogSync = CatalogSyncCoordinator(this)
        pluginCatalog = PluginCatalogStore(uiCache, prefs)
        preloader = AppPreloader(this).apply { start() }
        updates = UpdateCoordinator(this).apply { start() }
    }

    /**
     * Coil's singleton loader: decodes Magpie's bundled SVG icons and loads through the API
     * client's authenticated OkHttp client, so `/api/icons/<file>` (plugin / custom provider
     * pictures) carries the same `magpie_web_<port>` cookie as every API call.
     */
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient { api.imageHttpClient }
            .components { add(SvgDecoder.Factory()) }
            .crossfade(160)
            // Magpie serves icons with revalidation headers; a brand mark never changes for
            // a given name, so keep using the disk copy instead of asking again each launch.
            .respectCacheHeaders(false)
            .build()
}
