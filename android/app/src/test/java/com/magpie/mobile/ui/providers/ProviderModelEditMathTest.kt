package com.magpie.mobile.ui.providers

import com.magpie.mobile.data.ProviderItem
import com.magpie.mobile.data.ProviderModelItem
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderModelEditMathTest {

    @Test
    fun toggleSingleModelTurnsOffOneAndSetsNoModelsOnLast() {
        val provider = ProviderItem(
            id = "relay",
            models = listOf(
                ProviderModelItem(id = "gpt-5", on = true),
                ProviderModelItem(id = "claude-sonnet-4-6", on = true),
            ),
        )
        val afterOneOff = ProviderModelEditMath.toggleSingleModel(provider, "gpt-5", false)
        assertEquals(listOf("claude-sonnet-4-6"), afterOneOff.models)
        assertFalse(afterOneOff.noModels)
        assertFalse(afterOneOff.bestInFamily)
        assertFalse(afterOneOff.freeOnly)

        val singleLeft = provider.copy(
            models = listOf(
                ProviderModelItem(id = "gpt-5", on = false),
                ProviderModelItem(id = "claude-sonnet-4-6", on = true),
            ),
        )
        val afterLastOff = ProviderModelEditMath.toggleSingleModel(singleLeft, "claude-sonnet-4-6", false)
        assertTrue(afterLastOff.models.isEmpty())
        assertTrue(afterLastOff.noModels)

        val turnedBackOn = ProviderModelEditMath.toggleSingleModel(
            singleLeft.copy(models = singleLeft.models.map { it.copy(on = false) }),
            "gpt-5",
            true,
        )
        assertEquals(listOf("gpt-5"), turnedBackOn.models)
        assertFalse(turnedBackOn.noModels)
    }

    @Test
    fun addCustomModelsSplitsDedupesAndPreservesExisting() {
        val provider = ProviderItem(
            id = "relay",
            chosen = listOf("deepseek-chat"),
            models = listOf(ProviderModelItem(id = "deepseek-chat", on = true)),
        )
        val (merged, added) = ProviderModelEditMath.addCustomModels(
            provider,
            " claude-sonnet-4-6, gpt-5.3-codex\nclaude-sonnet-4-6 ; ep-20260101 ",
        )
        assertEquals(listOf("claude-sonnet-4-6", "gpt-5.3-codex", "ep-20260101"), added)
        assertEquals(listOf("deepseek-chat", "claude-sonnet-4-6", "gpt-5.3-codex", "ep-20260101"), merged)
    }

    @Test
    fun parseHeadersTextHandlesColonsAndIgnoresMalformedLines() {
        val parsed = ProviderModelEditMath.parseHeadersText(
            """
            HTTP-Referer: https://magpie.local:3425
            X-Custom-Header: alpha:beta
            malformed-line
            :missing-key
            EmptyVal:
            """.trimIndent(),
        )
        assertEquals(
            mapOf(
                "HTTP-Referer" to "https://magpie.local:3425",
                "X-Custom-Header" to "alpha:beta",
            ),
            parsed,
        )
    }

    @Test
    fun buildModelPrefJsonEncodesOverridesAndResets() {
        val pref = ProviderModelEditMath.buildModelPrefJson(
            displayName = "My Claude",
            remapId = "claude-alias",
            api = "anthropic",
            imagesChoice = true,
            efforts = listOf("low", "high"),
            overrideEfforts = true,
            reasonless = false,
            inputPrice = 3.0,
            outputPrice = 15.0,
            cacheReadPrice = 0.3,
            systemPrompt = "Be concise.",
            proxy = "direct",
            upstream = "anthropic",
            headers = mapOf("X-Test" to "1"),
        )
        assertEquals("My Claude", pref["name"]?.jsonPrimitive?.content)
        assertEquals("claude-alias", pref["id"]?.jsonPrimitive?.content)
        assertEquals("anthropic", pref["api"]?.jsonPrimitive?.content)
        assertEquals(true, pref["images"]?.jsonPrimitive?.booleanOrNull)
        assertEquals(listOf("low", "high"), pref["override"]?.jsonArray?.map { it.jsonPrimitive.content })
        assertEquals(false, pref["reasonless"]?.jsonPrimitive?.booleanOrNull)
        val price = pref["price"]!!.jsonObject
        assertEquals(3.0, price["input"]?.jsonPrimitive?.doubleOrNull)
        assertEquals(15.0, price["output"]?.jsonPrimitive?.doubleOrNull)
        assertEquals(0.3, price["cacheRead"]?.jsonPrimitive?.doubleOrNull)
        assertEquals("Be concise.", pref["system"]?.jsonPrimitive?.content)
        assertEquals("direct", pref["proxy"]?.jsonPrimitive?.content)
        assertEquals("anthropic", pref["upstream"]?.jsonPrimitive?.content)
        assertEquals("1", pref["headers"]?.jsonObject?.get("X-Test")?.jsonPrimitive?.content)

        val reset = ProviderModelEditMath.buildModelPrefJson(
            resetImagesToVendor = true,
            resetPriceToVendor = true,
        )
        assertEquals(true, reset["ownImages"]?.jsonPrimitive?.booleanOrNull)
        assertEquals(true, reset["ownPrice"]?.jsonPrimitive?.booleanOrNull)
    }

    @Test
    fun formatTokenCountFormatsKAndM() {
        assertEquals("", ProviderModelEditMath.formatTokenCount(0))
        assertEquals("512", ProviderModelEditMath.formatTokenCount(512))
        assertEquals("32K", ProviderModelEditMath.formatTokenCount(32_000))
        assertEquals("128K", ProviderModelEditMath.formatTokenCount(128_000))
        assertEquals("1M", ProviderModelEditMath.formatTokenCount(1_000_000))
        assertEquals("1.5M", ProviderModelEditMath.formatTokenCount(1_500_000))
    }
}
