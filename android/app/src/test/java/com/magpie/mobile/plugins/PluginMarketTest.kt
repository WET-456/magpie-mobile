package com.magpie.mobile.plugins

import com.magpie.mobile.data.PluginEntryItem
import com.magpie.mobile.data.PluginGithubRepo
import com.magpie.mobile.data.PluginListingItem
import com.magpie.mobile.data.PluginNpmMeta
import com.magpie.mobile.data.PluginSubItem
import com.magpie.mobile.data.PluginSubMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginMarketTest {

    @Test
    fun npmNamesTakeListingsAndNpmInstalledOnly() {
        val listings = listOf(
            PluginListingItem(`package` = "@magpie-community/opencode-kiro-auth"),
            PluginListingItem(`package` = "@magpie-community/opencode-qoder-auth"),
        )
        val installed = listOf(
            PluginEntryItem(spec = "@magpie-community/opencode-kiro-auth@0.3.1"),
            PluginEntryItem(spec = "opencode-foo@^1.2.0"),
            PluginEntryItem(spec = "github:someone/plugin"),
            PluginEntryItem(spec = "./local/plugin"),
        )
        assertEquals(
            listOf("@magpie-community/opencode-kiro-auth", "@magpie-community/opencode-qoder-auth", "opencode-foo"),
            PluginMarket.npmNames(listings, installed),
        )
    }

    @Test
    fun packageNameStripsVersionButKeepsScope() {
        assertEquals("@scope/pkg", PluginMarket.packageName("@scope/pkg@1.2.3"))
        assertEquals("@scope/pkg", PluginMarket.packageName("@scope/pkg"))
        assertEquals("pkg", PluginMarket.packageName("pkg@latest"))
    }

    @Test
    fun mergePutsNpmAnswersOnListingsAndLatestOnEntries() {
        val npm = mapOf(
            "@magpie-community/opencode-kiro-auth" to PluginNpmMeta(
                version = "0.4.2", publisher = "magpie-community", weekly = 1234, icon = "file:kiro.png",
            ),
        )
        val listings = PluginMarket.mergeListings(
            listOf(
                PluginListingItem(`package` = "@magpie-community/opencode-kiro-auth", name = "Kiro"),
                PluginListingItem(`package` = "other", name = "Other"),
            ),
            npm,
        )
        assertEquals("0.4.2", listings[0].npm?.version)
        assertEquals("file:kiro.png", PluginMarket.iconOf(listings[0]))
        assertEquals(null, listings[1].npm)

        val withOwnIcon = PluginListingItem(`package` = "x", icon = "kiro-color", npm = PluginNpmMeta(icon = "file:y"))
        assertEquals("kiro-color", PluginMarket.iconOf(withOwnIcon))

        val entries = PluginMarket.mergeEntries(
            listOf(PluginEntryItem(spec = "@magpie-community/opencode-kiro-auth", version = "0.4.1")),
            npm,
        )
        assertEquals("0.4.2", entries[0].latest)
        assertTrue(PluginMarket.hasUpdate(entries[0]))
    }

    @Test
    fun kindOfMirrorsDesktopKinds() {
        assertEquals(PluginKind.PROVIDER, PluginMarket.kindOf(PluginListingItem(kind = "")))
        assertEquals(PluginKind.MIDDLEWARE, PluginMarket.kindOf(PluginListingItem(kind = "middleware")))
        assertEquals(PluginKind.HOOK, PluginMarket.kindOf(PluginListingItem(kind = "hooks")))
        assertEquals(PluginKind.PRIVACY, PluginMarket.kindOf(PluginListingItem(kind = "privacy")))
        assertEquals(PluginKind.AGENT, PluginMarket.kindOf(PluginListingItem(kind = "agent")))
        assertEquals(PluginKind.TOOLS, PluginMarket.kindOf(PluginListingItem(kind = "tools")))
        assertEquals(PluginKind.PAGE, PluginMarket.kindOf(PluginListingItem(kind = "page")))
    }

    @Test
    fun formatCountMatchesDesktopCount() {
        assertEquals("0", PluginMarket.formatCount(0))
        assertEquals("999", PluginMarket.formatCount(999))
        assertEquals("1.2k", PluginMarket.formatCount(1234))
        assertEquals("12k", PluginMarket.formatCount(12345))
        assertEquals("1.5M", PluginMarket.formatCount(1_500_000))
        assertEquals("12M", PluginMarket.formatCount(12_345_678))
    }

    @Test
    fun semverComparisonHandlesPreReleases() {
        assertTrue(PluginMarket.isNewer("0.4.2", "0.4.1"))
        assertTrue(PluginMarket.isNewer("1.0.0", "1.0.0-beta.2"))
        assertTrue(PluginMarket.isNewer("1.0.0-beta.10", "1.0.0-beta.2"))
        assertFalse(PluginMarket.isNewer("0.4.1", "0.4.1"))
        assertFalse(PluginMarket.isNewer("0.4.0", "0.4.1"))
        assertFalse(PluginMarket.isNewer("garbage", "0.4.1"))
    }

    @Test
    fun hooksPrivacyAndToolsJoinTheMiddlewareTab() {
        listOf("hooks", "privacy", "tools").forEach { kind ->
            assertEquals(
                MobilePluginTier.MIDDLEWARE,
                PluginFilterPolicy.classifyListing(PluginListingItem(`package` = "p-$kind", kind = kind)),
            )
        }
    }

    @Test
    fun subsOfResolvesRealOpenCodePidNotDisplayNameForOpenCodeZenFreeAndMultiSubPlugins() {
        // Exact reproduction of the OpenCode Zen Free bug:
        // Go's /api/plugins sends human display names in entry.providers ("OpenCode Zen Free"),
        // whereas /api/providers sends real OpenCode pid ("opencode-zen-free") and owning spec.
        val zenEntry = PluginEntryItem(
            spec = "@magpie-community/opencode-zen-free-auth@latest",
            providers = listOf("OpenCode Zen Free"),
        )
        val zenListing = PluginListingItem(
            `package` = "@magpie-community/opencode-zen-free-auth",
            name = "OpenCode Zen Free",
            providers = listOf("opencode-zen-free"),
        )
        val allSubs = listOf(
            PluginSubItem(
                id = "opencode-zen-free",
                pid = "opencode-zen-free",
                name = "OpenCode Zen Free",
                spec = "@magpie-community/opencode-zen-free-auth@latest",
                methods = listOf(PluginSubMethod(type = "api", keyless = true)),
            ),
            PluginSubItem(
                id = "qoder",
                pid = "qoder",
                name = "Qoder",
                spec = "@magpie-community/opencode-qoder-auth@0.2.114",
            ),
            PluginSubItem(
                id = "qoder-cn",
                pid = "qoder-cn",
                name = "Qoder CN",
                spec = "@magpie-community/opencode-qoder-auth@0.2.114",
            ),
        )

        val resolvedZen = PluginMarket.subsOf(zenEntry, zenListing, allSubs)
        assertEquals(1, resolvedZen.size)
        assertEquals("opencode-zen-free", resolvedZen[0].pid)
        assertTrue(resolvedZen[0].methods.first().keyless)

        // Humanized fallback when listing is absent never leaks raw @scope/pkg@latest
        assertEquals("Zen Free", PluginMarket.shownName(zenEntry, null))
        assertEquals("OpenCode Zen Free", PluginMarket.shownName(zenEntry, zenListing))

        // Multi-provider plugin returns all of its subscriptions
        val qoderEntry = PluginEntryItem(spec = "@magpie-community/opencode-qoder-auth@latest")
        val resolvedQoder = PluginMarket.subsOf(qoderEntry, null, allSubs)
        assertEquals(listOf("qoder", "qoder-cn"), resolvedQoder.map { it.pid })
    }

    @Test
    fun mergeCatalogDeduplicatesGithubReposAndNormalizesGitSpecs() {
        assertEquals("owner/my-plugin", PluginMarket.ghRepo("github:Owner/My-Plugin"))
        assertEquals("owner/my-plugin", PluginMarket.ghRepo("https://github.com/Owner/My-Plugin.git#main"))
        assertTrue(PluginMarket.samePluginSpec("github:Owner/My-Plugin", "https://github.com/owner/my-plugin"))

        val registry = listOf(
            PluginListingItem(`package` = "@magpie-community/opencode-kiro-auth", name = "Kiro"),
        )
        val gh = listOf(
            PluginGithubRepo(
                spec = "@magpie-community/opencode-kiro-auth",
                repo = "magpie-community/plugins",
                `package` = "@magpie-community/opencode-kiro-auth",
                stars = 500,
            ),
            PluginGithubRepo(
                spec = "github:alice/magpie-extra-tools",
                repo = "alice/magpie-extra-tools",
                owner = "alice",
                name = "Extra Tools",
                toolKind = true,
                stars = 42,
            ),
        )
        val merged = PluginMarket.mergeCatalog(registry, gh)
        assertEquals(2, merged.size)
        assertEquals("Extra Tools", merged[1].name)
        assertEquals("tools", merged[1].kind)
        assertEquals(42, merged[1].github?.stars)
    }
}
