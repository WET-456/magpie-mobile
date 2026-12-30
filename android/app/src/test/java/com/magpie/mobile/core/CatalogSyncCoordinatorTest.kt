package com.magpie.mobile.core

import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.data.ProviderModelItem
import com.magpie.mobile.data.RoutingGroupItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogSyncCoordinatorTest {

    @Test
    fun buildCatalogExcludesClosedUnlistedNoModelsAndDisabledEntries() {
        val providers = listOf(
            ProviderItem(
                id = "opencode-zen-free",
                name = "OpenCode Zen Free",
                off = false,
                models = listOf(
                    ProviderModelItem(id = "big-pickle", name = "Big Pickle", on = true, free = true),
                    ProviderModelItem(id = "unticked", name = "Unticked", on = false),
                    ProviderModelItem(id = "blocked", name = "Blocked", on = true, disabledPattern = "*blocked*"),
                ),
            ),
            ProviderItem(
                id = "workbuddy-ai",
                name = "WorkBuddy AI",
                off = true,
                models = listOf(
                    ProviderModelItem(id = "gpt-5.4", name = "GPT-5.4", on = true),
                ),
            ),
            ProviderItem(
                id = "no-models-p",
                name = "No Models",
                noModels = true,
                models = listOf(ProviderModelItem(id = "hidden-1", on = true)),
            ),
            ProviderItem(
                id = "unlisted-p",
                name = "Unlisted",
                unlisted = true,
                models = listOf(ProviderModelItem(id = "hidden-2", on = true)),
            ),
        )
        val groups = listOf(
            RoutingGroupItem(id = "fast", name = "Fast Group", ref = "group/fast", disabled = false),
            RoutingGroupItem(id = "paused", name = "Paused Group", ref = "group/paused", disabled = true),
        )

        val snap = CatalogReconcileMath.buildCatalog(providers = providers, groups = groups)
        assertEquals(listOf("opencode-zen-free/big-pickle"), snap.exposedModelIds)
        assertEquals(listOf("group/fast", "opencode-zen-free/big-pickle"), snap.options.map { it.id })
        assertEquals(1, snap.servedCount)

        // When all providers and groups are off, servedCount immediately drops to 0.
        val allClosed = CatalogReconcileMath.buildCatalog(
            providers = providers.map { it.copy(off = true) },
            groups = groups.map { it.copy(disabled = true) },
            gatewayModelCount = 25,
        )
        assertEquals(emptyList<String>(), allClosed.exposedModelIds)
        assertEquals(emptyList<String>(), allClosed.options.map { it.id })
        assertEquals(0, allClosed.servedCount)
    }

    @Test
    fun reconcileAgentModelRebindsStaleModelsAndRespectsColdStartGuards() {
        val valid = setOf("opencode-zen-free/big-pickle", "group/fast")

        // Blank stays blank (no-op).
        assertNull(CatalogReconcileMath.reconcileAgentModel("", valid, "opencode-zen-free/big-pickle"))

        // Still-valid model stays untouched.
        assertNull(
            CatalogReconcileMath.reconcileAgentModel(
                currentModel = "opencode-zen-free/big-pickle",
                validIds = valid,
                fallbackModel = "opencode-zen-free/big-pickle",
            ),
        )

        // Closed provider model falls back to next exposed model.
        assertEquals(
            "opencode-zen-free/big-pickle",
            CatalogReconcileMath.reconcileAgentModel(
                currentModel = "workbuddy-ai/gpt-5.4",
                validIds = valid,
                fallbackModel = "opencode-zen-free/big-pickle",
            ),
        )

        // When every provider is closed, stale model clears to empty string.
        assertEquals(
            "",
            CatalogReconcileMath.reconcileAgentModel(
                currentModel = "workbuddy-ai/gpt-5.4",
                validIds = emptySet(),
                fallbackModel = "",
            ),
        )

        // Cold-start guards: never overwrite group binding before groups load, nor provider model before providers load.
        assertNull(
            CatalogReconcileMath.reconcileAgentModel(
                currentModel = "group/custom",
                validIds = setOf("opencode-zen-free/big-pickle"),
                fallbackModel = "opencode-zen-free/big-pickle",
                providersLoaded = true,
                groupsLoaded = false,
            ),
        )
        assertNull(
            CatalogReconcileMath.reconcileAgentModel(
                currentModel = "workbuddy-ai/gpt-5.4",
                validIds = setOf("group/fast"),
                fallbackModel = "group/fast",
                providersLoaded = false,
                groupsLoaded = true,
            ),
        )
    }

    @Test
    fun exposedSignatureDetectsCatalogAndUrlChanges() {
        val s1 = CatalogReconcileMath.exposedSignature(
            listOf("opencode-zen-free/big-pickle", "workbuddy-ai/gpt-5.4"),
            "http://127.0.0.1:3425/",
        )
        val s2 = CatalogReconcileMath.exposedSignature(
            listOf("opencode-zen-free/big-pickle", "workbuddy-ai/gpt-5.4"),
            "http://127.0.0.1:3425",
        )
        val s3 = CatalogReconcileMath.exposedSignature(
            listOf("opencode-zen-free/big-pickle"),
            "http://127.0.0.1:3425",
        )
        val s4 = CatalogReconcileMath.exposedSignature(
            listOf("opencode-zen-free/big-pickle"),
            "http://192.168.1.9:3425",
        )
        assertEquals(s1, s2)
        assertNotEquals(s2, s3)
        assertNotEquals(s3, s4)
    }
}
