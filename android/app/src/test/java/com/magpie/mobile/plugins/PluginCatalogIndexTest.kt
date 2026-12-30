package com.magpie.mobile.plugins

import com.magpie.mobile.data.PluginCountStat
import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginGithubRepo
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginNpmMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginCatalogIndexTest {

    @Test
    fun queryMatchesLegacyFilterSortAndCategoryCountsAcross1300Rows() {
        val kinds = listOf("", "middleware", "hooks", "privacy", "tools", "page", "agent")
        val listings = List(1300) { i ->
            val k = kinds[i % kinds.size]
            val isCommunity = i % 3 == 0
            val isGh = i % 7 == 0 && !isCommunity
            PluginListingItem(
                `package` = if (isGh) "github:org$i/plugin-$i" else if (isCommunity) "@magpie-community/plug-$i" else "third-plug-$i",
                name = "Plugin ${1300 - i}",
                kind = k,
                community = isCommunity,
                summary = mapOf("zh" to "简介 $i ${if (i % 11 == 0) "配额看板" else "模型接入"}"),
                npm = if (isGh) null else PluginNpmMeta(weekly = (i * 17L) % 5000L, publisher = "pub$i"),
                github = if (isGh) PluginGithubRepo(repo = "org$i/plugin-$i", owner = "org$i", stars = i % 300) else null,
            )
        }
        val counts = listings.associate { l ->
            val idx = l.name.substringAfter(' ').toInt()
            PluginMarket.packageName(l.`package`) to PluginCountStat(
                users = (idx * 31) % 4000,
                likes = (idx * 13) % 500,
                fresh = idx % 20,
            )
        }
        val installed = listOf(
            PluginEntryItem(spec = "${listings[0].`package`}@1.0.0", version = "1.0.0"),
            PluginEntryItem(spec = "https://github.com/org7/plugin-7.git", version = "0.1.0"),
        )
        val inputs = PluginCatalogInputs(
            installed = installed,
            listings = listings,
            counts = counts,
            bunReady = true,
            loaded = true,
        )

        val index = PluginCatalogIndex.build(inputs, showDesktop = false, version = 1L, todayEpochDay = 20_000L)

        // Installed entry lookup matches samePluginSpec for both npm and GitHub URLs
        assertNotNull(index.entryFor(listings[0]))
        assertNotNull(index.entryFor(listings[7]))

        // Verify parity across representative queries & sorts
        val queries = listOf(
            PluginQuery(),
            PluginQuery(text = "配额看板", sort = PluginSortMode.LIKED),
            PluginQuery(category = PluginCategoryFilter.MIDDLEWARE, source = PluginSourceFilter.COMMUNITY, sort = PluginSortMode.NAME),
            PluginQuery(onlyUninstalled = true, source = PluginSourceFilter.GITHUB, sort = PluginSortMode.HOT),
        )
        val visibleLegacy = PluginFilterPolicy.visibleListings(
            PluginMarket.mergeCuratedMobileFallbacks(listings),
            includeDesktopOrAgent = false,
        )
        for (q in queries) {
            val view = index.query(q)
            val needle = q.text.trim()
            val legacyBase = visibleLegacy
                .filter { l ->
                    needle.isBlank() || listOf(
                        l.name, l.`package`, l.summaryFor("zh"), l.providers.joinToString(" "),
                        l.npm?.publisher.orEmpty(), l.github?.owner.orEmpty(), l.github?.repo.orEmpty(),
                    ).any { it.contains(needle, ignoreCase = true) }
                }
                .filter { PluginMarket.matchesSource(it, q.source) }
                .filter { !q.onlyUninstalled || index.entryFor(it) == null }

            for (cat in PluginCategoryFilter.entries) {
                val expectedCount = legacyBase.count { PluginMarket.matchesCategory(it, cat) }
                assertEquals("Category $cat mismatch for $q", expectedCount, view.categoryCounts[cat.ordinal])
            }
            val legacySorted = PluginMarket.sortListings(
                legacyBase.filter { PluginMarket.matchesCategory(it, q.category) },
                counts,
                q.sort,
            )
            assertEquals(
                "Row order mismatch for $q",
                legacySorted.map { it.`package` },
                view.rows.map { it.listing.`package` },
            )
        }

        // Performance check: query over 1,300+ rows should stay way below 50ms even on JVM
        val t0 = System.nanoTime()
        val fastView = index.query(PluginQuery(text = "plug", sort = PluginSortMode.HOT))
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
        assertTrue("Expected rows from search", fastView.rows.isNotEmpty())
        assertTrue("Query took ${elapsedMs}ms, expected < 50ms", elapsedMs < 50L)
    }
}
