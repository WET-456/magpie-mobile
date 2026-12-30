package com.magpie.mobile.plugins

import com.magpie.mobile.core.MagpiePreferences
import com.magpie.mobile.data.MagpieUiCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * App-scoped store owned by `MagpieApplication` that maintains raw plugin snapshots, mirrors them
 * to [MagpieUiCache], and publishes conflated off-main-thread [PluginCatalogIndex] rebuilds on
 * `Dispatchers.Default`.
 *
 * Eliminates the entry jank when jumping from Add Provider → 社区插件 by ensuring the 1,300+
 * plugin catalog is pre-indexed in the background before the screen even opens.
 */
class PluginCatalogStore(
    private val cache: MagpieUiCache,
    prefs: MagpiePreferences,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val versionCounter = AtomicLong(0L)
    private val inputs = MutableStateFlow(
        PluginCatalogInputs(
            installed = cache.installedPlugins,
            listings = cache.pluginListings,
            githubRepos = cache.githubRepos,
            builtins = cache.builtinPlugins,
            pages = cache.pluginPages,
            subs = cache.pluginSubs,
            npm = cache.pluginNpm,
            counts = cache.pluginCounts,
            liked = cache.likedPlugins,
            bunReady = cache.bunReady,
            bunVersion = cache.bunVersion,
            chinaMirror = cache.chinaMirror,
            loaded = cache.pluginsLoaded,
        ),
    )

    private val _index = MutableStateFlow<PluginCatalogIndex?>(null)
    val index: StateFlow<PluginCatalogIndex?> = _index.asStateFlow()

    init {
        scope.launch {
            combine(inputs, prefs.showDesktopAgentPlugins) { raw, showDesktop -> raw to showDesktop }
                .conflate()
                .collect { (raw, showDesktop) ->
                    val built = PluginCatalogIndex.build(
                        inputs = raw,
                        showDesktop = showDesktop,
                        version = versionCounter.incrementAndGet(),
                    )
                    _index.value = built
                }
        }
    }

    fun snapshotInputs(): PluginCatalogInputs = inputs.value

    fun submit(transform: (PluginCatalogInputs) -> PluginCatalogInputs) {
        var nextSnapshot: PluginCatalogInputs? = null
        inputs.update { cur ->
            val updated = transform(cur)
            nextSnapshot = updated
            updated
        }
        nextSnapshot?.let(::mirrorToCache)
    }

    private fun mirrorToCache(s: PluginCatalogInputs) {
        cache.installedPlugins = s.installed
        cache.pluginListings = s.listings
        cache.githubRepos = s.githubRepos
        cache.builtinPlugins = s.builtins
        cache.pluginPages = s.pages
        cache.pluginSubs = s.subs
        cache.pluginNpm = s.npm
        cache.pluginCounts = s.counts
        cache.likedPlugins = s.liked
        cache.bunReady = s.bunReady
        cache.bunVersion = s.bunVersion
        cache.chinaMirror = s.chinaMirror
        cache.pluginsLoaded = s.loaded
    }
}
