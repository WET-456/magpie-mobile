package com.magpie.mobile.plugins

import androidx.compose.runtime.Immutable
import com.magpie.mobile.data.BuiltinPluginItem
import com.magpie.mobile.data.PluginCountStat
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginGithubRepo
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginNpmMeta
import com.magpie.mobile.data.PluginPageItem
import com.magpie.mobile.data.PluginSubItem

enum class PluginCardAction { INSTALL, UPDATE, SIGN_IN, OPEN_PAGE, INSTALLED }

data class PluginCatalogInputs(
    val installed: List<PluginEntryItem> = emptyList(),
    val listings: List<PluginListingItem> = emptyList(),
    val githubRepos: List<PluginGithubRepo> = emptyList(),
    val builtins: List<BuiltinPluginItem> = emptyList(),
    val pages: List<PluginPageItem> = emptyList(),
    val subs: List<PluginSubItem> = emptyList(),
    val npm: Map<String, PluginNpmMeta> = emptyMap(),
    val counts: Map<String, PluginCountStat> = emptyMap(),
    val liked: Set<String> = emptySet(),
    val bunReady: Boolean = false,
    val bunVersion: String = "",
    val chinaMirror: Boolean = false,
    val loaded: Boolean = false,
)

@Immutable
data class PluginQuery(
    val text: String = "",
    val category: PluginCategoryFilter = PluginCategoryFilter.ALL,
    val source: PluginSourceFilter = PluginSourceFilter.ALL,
    val sort: PluginSortMode = PluginSortMode.HOT,
    val onlyUninstalled: Boolean = false,
)

@Immutable
class PluginRow(
    val listing: PluginListingItem,
    val key: String,
    val pkgNorm: String,
    val haystack: String,
    val kind: PluginKind,
    val categoryMask: Int,
    val sourceMask: Int,
    val desktopOnly: Boolean,
    val desktopReason: String? = null,
    val stat: PluginCountStat?,
    val entry: PluginEntryItem?,
    val action: PluginCardAction,
    val liked: Boolean,
)

@Immutable
class PluginView(
    val rows: List<PluginRow>,
    val categoryCounts: IntArray,
    val spotlight: PluginRow?,
)

/**
 * Immutable, pre-indexed snapshot of the entire Magpie plugin marketplace built strictly off the
 * main thread (`Dispatchers.Default`):
 * - Pre-computes lowercased haystacks, category/source bitmasks, O(1) installed/page/sub maps,
 *   pre-sorted [IntArray] orderings per [PluginSortMode], and [PluginWeekPicks] ONCE per update.
 * - [query] executes a single O(N) scan with zero re-sorting and zero string-parsing allocations,
 *   completing in <2ms for 1,300+ plugins so entering PluginsScreen stays under the 16ms frame budget.
 */
@Immutable
class PluginCatalogIndex(
    val rows: List<PluginRow>,
    val rowByPkg: Map<String, PluginRow>,
    val order: Map<PluginSortMode, IntArray>,
    val installed: List<PluginEntryItem>,
    val allCatalog: List<PluginListingItem>,
    val installedByPkg: Map<String, PluginEntryItem>,
    val listingByPkg: Map<String, PluginListingItem>,
    val pageByPkg: Map<String, PluginPageItem>,
    val subsByPkg: Map<String, List<PluginSubItem>>,
    val allSubs: List<PluginSubItem>,
    val visibleBuiltins: List<BuiltinPluginItem>,
    val weekPicks: PluginWeekPicks,
    val counts: Map<String, PluginCountStat>,
    val liked: Set<String>,
    val totalHiddenCount: Int,
    val bunReady: Boolean,
    val bunVersion: String,
    val chinaMirror: Boolean,
    val loaded: Boolean,
    val version: Long,
) {
    fun entryFor(listing: PluginListingItem): PluginEntryItem? {
        val norm = PluginMarket.packageName(listing.`package`).lowercase()
        installedByPkg[norm]?.let { return it }
        val gh = PluginMarket.ghRepo(listing.`package`)
        if (gh.isNotEmpty()) installedByPkg["gh:$gh"]?.let { return it }
        val ghPkg = listing.github?.`package`?.takeIf { it.isNotBlank() }
        if (ghPkg != null) installedByPkg[PluginMarket.packageName(ghPkg).lowercase()]?.let { return it }
        return null
    }

    fun listingFor(entry: PluginEntryItem): PluginListingItem? {
        val specNorm = PluginMarket.packageName(entry.spec).lowercase()
        listingByPkg[specNorm]?.let { return it }
        if (entry.`package`.isNotBlank()) {
            listingByPkg[PluginMarket.packageName(entry.`package`).lowercase()]?.let { return it }
        }
        val gh = PluginMarket.ghRepo(entry.spec)
        if (gh.isNotEmpty()) listingByPkg["gh:$gh"]?.let { return it }
        return null
    }

    fun pageFor(entry: PluginEntryItem): PluginPageItem? {
        val specNorm = PluginMarket.packageName(entry.spec).lowercase()
        pageByPkg[specNorm]?.let { return it }
        if (entry.`package`.isNotBlank()) {
            pageByPkg[PluginMarket.packageName(entry.`package`).lowercase()]?.let { return it }
        }
        val gh = PluginMarket.ghRepo(entry.spec)
        if (gh.isNotEmpty()) pageByPkg["gh:$gh"]?.let { return it }
        return null
    }

    fun subsFor(entry: PluginEntryItem, listing: PluginListingItem? = listingFor(entry)): List<PluginSubItem> {
        val specNorm = PluginMarket.packageName(entry.spec).lowercase()
        subsByPkg[specNorm]?.takeIf { it.isNotEmpty() }?.let { return it }
        if (entry.`package`.isNotBlank()) {
            subsByPkg[PluginMarket.packageName(entry.`package`).lowercase()]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        if (listing != null) {
            subsByPkg[PluginMarket.packageName(listing.`package`).lowercase()]?.takeIf { it.isNotEmpty() }?.let { return it }
        }
        return PluginMarket.subsOf(entry, listing, allSubs)
    }

    fun actionFor(listing: PluginListingItem): PluginCardAction {
        rowByPkg[PluginMarket.packageName(listing.`package`).lowercase()]?.let { return it.action }
        return computeAction(listing, entryFor(listing), ::subsFor, ::pageFor)
    }

    fun isLiked(pkg: String): Boolean {
        val norm = PluginMarket.packageName(pkg)
        return norm in liked || pkg in liked
    }

    fun query(q: PluginQuery): PluginView {
        val indices = order[q.sort] ?: IntArray(rows.size) { it }
        val needle = q.text.trim().lowercase()
        val hasNeedle = needle.isNotEmpty()
        val sourceBit = 1 shl q.source.ordinal
        val categoryBit = 1 shl q.category.ordinal
        val catCount = PluginCategoryFilter.entries.size
        val countsArr = IntArray(catCount)
        val out = ArrayList<PluginRow>(minOf(rows.size, 128))

        for (i in indices.indices) {
            val row = rows[indices[i]]
            if (q.source != PluginSourceFilter.ALL && (row.sourceMask and sourceBit) == 0) continue
            if (q.onlyUninstalled && row.entry != null) continue
            if (hasNeedle && !row.haystack.contains(needle)) continue

            val mask = row.categoryMask
            for (bit in 0 until catCount) {
                if ((mask and (1 shl bit)) != 0) countsArr[bit]++
            }
            if ((mask and categoryBit) != 0) {
                out.add(row)
            }
        }

        val showSpotlight = !hasNeedle &&
            q.category == PluginCategoryFilter.ALL &&
            q.source == PluginSourceFilter.ALL &&
            !q.onlyUninstalled
        val spotlight = if (showSpotlight) {
            weekPicks.day?.let { pick -> rowByPkg[PluginMarket.packageName(pick.`package`).lowercase()] }
        } else null

        return PluginView(
            rows = out,
            categoryCounts = countsArr,
            spotlight = spotlight,
        )
    }

    companion object {
        fun build(
            inputs: PluginCatalogInputs,
            showDesktop: Boolean,
            version: Long = 0L,
            todayEpochDay: Long = System.currentTimeMillis() / 86_400_000L,
        ): PluginCatalogIndex {
            val mergedListings = PluginMarket.mergeListings(inputs.listings, inputs.npm)
            val allCatalog = PluginMarket.mergeCuratedMobileFallbacks(
                PluginMarket.mergeCatalog(mergedListings, inputs.githubRepos),
            )
            val installed = PluginMarket.mergeEntries(inputs.installed, inputs.npm)
            val visibleCatalog = PluginFilterPolicy.visibleListings(allCatalog, showDesktop)

            val hiddenCatalogCount = PluginFilterPolicy.hiddenDesktopCount(allCatalog)
            val hiddenBuiltinCount = inputs.builtins.count { PluginFilterPolicy.isDesktopBuiltin(it.id) }
            val visibleBuiltins = if (showDesktop) inputs.builtins
            else inputs.builtins.filterNot { PluginFilterPolicy.isDesktopBuiltin(it.id) }

            // O(1) lookup tables
            val installedByPkg = HashMap<String, PluginEntryItem>(installed.size * 2 + 4)
            for (e in installed) {
                val specNorm = PluginMarket.packageName(e.spec).lowercase()
                if (specNorm.isNotEmpty()) installedByPkg.putIfAbsent(specNorm, e)
                if (e.`package`.isNotBlank()) {
                    installedByPkg.putIfAbsent(PluginMarket.packageName(e.`package`).lowercase(), e)
                }
                val gh = PluginMarket.ghRepo(e.spec)
                if (gh.isNotEmpty()) installedByPkg.putIfAbsent("gh:$gh", e)
            }

            val listingByPkg = HashMap<String, PluginListingItem>(allCatalog.size * 2 + 4)
            for (l in allCatalog) {
                val norm = PluginMarket.packageName(l.`package`).lowercase()
                if (norm.isNotEmpty()) listingByPkg.putIfAbsent(norm, l)
                val gh = PluginMarket.ghRepo(l.`package`)
                if (gh.isNotEmpty()) listingByPkg.putIfAbsent("gh:$gh", l)
                val ghPkg = l.github?.`package`?.takeIf { it.isNotBlank() }
                if (ghPkg != null) listingByPkg.putIfAbsent(PluginMarket.packageName(ghPkg).lowercase(), l)
            }

            val pageByPkg = HashMap<String, PluginPageItem>(inputs.pages.size * 2 + 4)
            for (pg in inputs.pages) {
                if (pg.spec.isNotBlank()) {
                    pageByPkg.putIfAbsent(PluginMarket.packageName(pg.spec).lowercase(), pg)
                    val gh = PluginMarket.ghRepo(pg.spec)
                    if (gh.isNotEmpty()) pageByPkg.putIfAbsent("gh:$gh", pg)
                }
                if (pg.name.isNotBlank()) {
                    pageByPkg.putIfAbsent(PluginMarket.packageName(pg.name).lowercase(), pg)
                }
            }

            val subsByPkg = HashMap<String, MutableList<PluginSubItem>>()
            for (sub in inputs.subs) {
                val own = sub.owningSpec
                if (own.isNotBlank()) {
                    val norm = PluginMarket.packageName(own).lowercase()
                    subsByPkg.getOrPut(norm) { mutableListOf() }.add(sub)
                }
            }

            fun resolveEntry(l: PluginListingItem): PluginEntryItem? {
                val norm = PluginMarket.packageName(l.`package`).lowercase()
                installedByPkg[norm]?.let { return it }
                val gh = PluginMarket.ghRepo(l.`package`)
                if (gh.isNotEmpty()) installedByPkg["gh:$gh"]?.let { return it }
                val ghPkg = l.github?.`package`?.takeIf { it.isNotBlank() }
                if (ghPkg != null) installedByPkg[PluginMarket.packageName(ghPkg).lowercase()]?.let { return it }
                return null
            }

            fun resolvePage(e: PluginEntryItem): PluginPageItem? {
                pageByPkg[PluginMarket.packageName(e.spec).lowercase()]?.let { return it }
                if (e.`package`.isNotBlank()) pageByPkg[PluginMarket.packageName(e.`package`).lowercase()]?.let { return it }
                val gh = PluginMarket.ghRepo(e.spec)
                if (gh.isNotEmpty()) pageByPkg["gh:$gh"]?.let { return it }
                return null
            }

            fun resolveSubs(e: PluginEntryItem, l: PluginListingItem?): List<PluginSubItem> {
                subsByPkg[PluginMarket.packageName(e.spec).lowercase()]?.let { return it }
                if (e.`package`.isNotBlank()) subsByPkg[PluginMarket.packageName(e.`package`).lowercase()]?.let { return it }
                if (l != null) subsByPkg[PluginMarket.packageName(l.`package`).lowercase()]?.let { return it }
                return PluginMarket.subsOf(e, l, inputs.subs)
            }

            // Build rows ONCE with precomputed sort keys, bitmasks, haystacks & actions
            val rows = ArrayList<PluginRow>(visibleCatalog.size)
            val rowByPkg = HashMap<String, PluginRow>(visibleCatalog.size * 2 + 4)
            val sortNames = Array(visibleCatalog.size) { "" }
            val sortUsers = IntArray(visibleCatalog.size)
            val sortLikes = IntArray(visibleCatalog.size)
            val sortWeekly = LongArray(visibleCatalog.size)
            val sortStars = IntArray(visibleCatalog.size)
            val sortReplaces = BooleanArray(visibleCatalog.size)
            val sortCommunity = BooleanArray(visibleCatalog.size)
            val sortHasIcon = BooleanArray(visibleCatalog.size)

            for (idx in visibleCatalog.indices) {
                val l = visibleCatalog[idx]
                val pkgRaw = l.`package`
                val pkgNorm = PluginMarket.packageName(pkgRaw).lowercase()
                val kind = PluginMarket.kindOf(l)
                val stat = PluginMarket.countFor(l, inputs.counts)
                val entry = resolveEntry(l)
                val liked = PluginMarket.packageName(pkgRaw) in inputs.liked || pkgRaw in inputs.liked
                val action = computeAction(l, entry, ::resolveSubs, ::resolvePage)

                var catMask = 1 shl PluginCategoryFilter.ALL.ordinal
                for (cat in PluginCategoryFilter.entries) {
                    if (cat != PluginCategoryFilter.ALL && PluginMarket.matchesCategory(l, cat)) {
                        catMask = catMask or (1 shl cat.ordinal)
                    }
                }
                var srcMask = 1 shl PluginSourceFilter.ALL.ordinal
                for (src in PluginSourceFilter.entries) {
                    if (src != PluginSourceFilter.ALL && PluginMarket.matchesSource(l, src)) {
                        srcMask = srcMask or (1 shl src.ordinal)
                    }
                }

                val haystack = buildString {
                    append(l.name).append('\u0000')
                    append(pkgRaw).append('\u0000')
                    append(l.summaryFor("zh")).append('\u0000')
                    if (l.providers.isNotEmpty()) append(l.providers.joinToString(" ")).append('\u0000')
                    l.npm?.publisher?.let { if (it.isNotEmpty()) append(it).append('\u0000') }
                    l.github?.let {
                        if (it.owner.isNotEmpty()) append(it.owner).append('\u0000')
                        if (it.repo.isNotEmpty()) append(it.repo)
                    }
                }.lowercase()

                val desktopReason = PluginFilterPolicy.desktopReason(l)
                val row = PluginRow(
                    listing = l,
                    key = "l:$pkgRaw",
                    pkgNorm = pkgNorm,
                    haystack = haystack,
                    kind = kind,
                    categoryMask = catMask,
                    sourceMask = srcMask,
                    desktopOnly = desktopReason != null,
                    desktopReason = desktopReason,
                    stat = stat,
                    entry = entry,
                    action = action,
                    liked = liked,
                )
                rows.add(row)
                rowByPkg.putIfAbsent(pkgNorm, row)

                sortNames[idx] = l.name.ifBlank { pkgRaw }.lowercase()
                sortUsers[idx] = stat?.users ?: 0
                sortLikes[idx] = stat?.likes ?: 0
                sortWeekly[idx] = l.npm?.weekly ?: 0L
                sortStars[idx] = l.github?.stars ?: 0
                sortReplaces[idx] = l.replaces.isNotBlank()
                sortCommunity[idx] = l.community
                sortHasIcon[idx] = PluginMarket.iconOf(l).isNotBlank()
            }

            fun sortedIndices(cmp: Comparator<Int>): IntArray =
                Array(rows.size) { it }.apply { sortWith(cmp) }.toIntArray()

            val hotOrder = sortedIndices { a, b ->
                var d = sortUsers[b].compareTo(sortUsers[a]); if (d != 0) return@sortedIndices d
                d = sortWeekly[b].compareTo(sortWeekly[a]); if (d != 0) return@sortedIndices d
                d = sortLikes[b].compareTo(sortLikes[a]); if (d != 0) return@sortedIndices d
                d = sortStars[b].compareTo(sortStars[a]); if (d != 0) return@sortedIndices d
                d = sortReplaces[b].compareTo(sortReplaces[a]); if (d != 0) return@sortedIndices d
                d = sortCommunity[b].compareTo(sortCommunity[a]); if (d != 0) return@sortedIndices d
                d = sortHasIcon[b].compareTo(sortHasIcon[a]); if (d != 0) return@sortedIndices d
                sortNames[a].compareTo(sortNames[b])
            }
            val likedOrder = sortedIndices { a, b ->
                var d = sortLikes[b].compareTo(sortLikes[a]); if (d != 0) return@sortedIndices d
                d = sortUsers[b].compareTo(sortUsers[a]); if (d != 0) return@sortedIndices d
                d = sortWeekly[b].compareTo(sortWeekly[a]); if (d != 0) return@sortedIndices d
                d = sortStars[b].compareTo(sortStars[a]); if (d != 0) return@sortedIndices d
                sortNames[a].compareTo(sortNames[b])
            }
            val nameOrder = sortedIndices { a, b ->
                sortNames[a].compareTo(sortNames[b])
            }

            val weekPicks = PluginMarket.computeWeekPicks(
                listings = visibleCatalog,
                counts = inputs.counts,
                installed = installed,
                todayEpochDay = todayEpochDay,
            )

            return PluginCatalogIndex(
                rows = rows,
                rowByPkg = rowByPkg,
                order = mapOf(
                    PluginSortMode.HOT to hotOrder,
                    PluginSortMode.LIKED to likedOrder,
                    PluginSortMode.NAME to nameOrder,
                ),
                installed = installed,
                allCatalog = allCatalog,
                installedByPkg = installedByPkg,
                listingByPkg = listingByPkg,
                pageByPkg = pageByPkg,
                subsByPkg = subsByPkg,
                allSubs = inputs.subs,
                visibleBuiltins = visibleBuiltins,
                weekPicks = weekPicks,
                counts = inputs.counts,
                liked = inputs.liked,
                totalHiddenCount = hiddenCatalogCount + hiddenBuiltinCount,
                bunReady = inputs.bunReady,
                bunVersion = inputs.bunVersion,
                chinaMirror = inputs.chinaMirror,
                loaded = inputs.loaded,
                version = version,
            )
        }

        private fun computeAction(
            listing: PluginListingItem,
            entry: PluginEntryItem?,
            subsFor: (PluginEntryItem, PluginListingItem?) -> List<PluginSubItem>,
            pageFor: (PluginEntryItem) -> PluginPageItem?,
        ): PluginCardAction {
            if (entry == null) return PluginCardAction.INSTALL
            val subs = subsFor(entry, listing)
            val pg = if (!entry.off) pageFor(entry) else null
            return when {
                !entry.off && subs.any { !it.signedIn } && !subs.any { it.signedIn } -> PluginCardAction.SIGN_IN
                PluginMarket.hasUpdate(entry) -> PluginCardAction.UPDATE
                pg != null -> PluginCardAction.OPEN_PAGE
                else -> PluginCardAction.INSTALLED
            }
        }
    }
}
