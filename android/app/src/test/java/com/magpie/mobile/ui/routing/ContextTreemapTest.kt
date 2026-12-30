package com.magpie.mobile.ui.routing

import com.magpie.mobile.data.PromptInfo
import com.magpie.mobile.data.PromptItem
import com.magpie.mobile.data.PromptPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.min

class ContextTreemapTest {

    private fun desktopFixturePrompt(): PromptInfo = PromptInfo(
        window = 1_050_000,
        tokens = 738_200,
        turns = 64,
        parts = listOf(
            PromptPart("system", 19_600, listOf(PromptItem("prompt", "", 1, 19_600))),
            PromptPart("tools", 1_400, listOf(PromptItem("bash", "", 1, 1_400))),
            PromptPart("skills", 5_400, listOf(PromptItem("skills", "", 1, 5_400))),
            PromptPart("memory", 3_200, listOf(PromptItem("MEMORY.md", "", 1, 3_200))),
            PromptPart("files", 16_600, listOf(PromptItem("image", "", 1, 16_600))),
            PromptPart("results", 420_000, listOf(PromptItem("run_code", "", 653, 420_000))),
            PromptPart(
                "chat",
                272_000,
                listOf(
                    PromptItem("", "turns", 41, 200_000),
                    PromptItem("63", "turn", 1, 24_000),
                    PromptItem("61", "turn", 1, 20_000),
                    PromptItem("64", "turn", 1, 15_000),
                    PromptItem("62", "turn", 1, 6_000),
                    PromptItem("60", "turn", 1, 3_000),
                    PromptItem("59", "turn", 1, 2_000),
                    PromptItem("58", "turn", 1, 1_200),
                    PromptItem("57", "turn", 1, 800),
                ),
            ),
        ),
    )

    @Test
    fun squarifyAreasSumWithinHalfPercent() {
        val vals = listOf(420f to "a", 272f to "b", 19.6f to "c", 16.6f to "d", 5.4f to "e")
        val w = 340f
        val h = 170f
        val laid = ContextTreemap.squarify(vals, 0f, 0f, w, h)
        assertEquals(vals.size, laid.size)
        val totalArea = laid.sumOf { (_, r) -> (r.w * r.h).toDouble() }
        val expected = (w * h).toDouble()
        assertTrue("Area mismatch: got $totalArea vs $expected", abs(totalArea - expected) / expected < 0.005)
    }

    @Test
    fun desktopFixtureIsDeterministicAndIncludesExpectedLabels() {
        val p = desktopFixturePrompt()
        val run1 = ContextTreemap.tiles(p, p.window, 340f, 170f)
        val run2 = ContextTreemap.tiles(p, p.window, 340f, 170f)
        assertEquals(run1, run2)
        assertTrue(run1.any { it.kind == "results" && it.label == "run_code ×653" })
        assertTrue(run1.any { it.free && it.key == "\u0000free" })
    }

    @Test
    fun smallItemsCollapseIntoRestTileAndRespectMinStripSide() {
        val items = listOf(
            PromptItem("big", "", 1, 240_000),
            PromptItem("mid", "", 1, 120_000),
        ) + (1..15).map { i -> PromptItem("tiny_$i", "", 1, 4_000) }
        val p = PromptInfo(
            window = 500_000,
            tokens = 420_000,
            parts = listOf(PromptPart("chat", 420_000, items)),
        )
        val tiles = ContextTreemap.tiles(p, p.window, 340f, 170f)
        val restTile = tiles.firstOrNull { it.key == "chat\u0001rest" }
        assertTrue("Expected collapsed chat rest tile", restTile != null)
        assertTrue("Rest tile label should start with 另外", restTile!!.label.startsWith("另外 "))
        for (t in tiles) {
            if (t.item != null) {
                assertTrue(
                    "Sub-item tile ${t.key} too thin: ${t.rect}",
                    min(t.rect.w, t.rect.h) >= ContextTreemap.STRIP_MIN - 0.01f,
                )
            }
        }
    }

    @Test
    fun freeTileExistsIffTokensLessThanWindow() {
        val partial = desktopFixturePrompt()
        assertTrue(ContextTreemap.tiles(partial, partial.window, 340f, 170f).any { it.free })

        val full = partial.copy(window = partial.tokens)
        assertFalse(ContextTreemap.tiles(full, full.window, 340f, 170f).any { it.free })
    }

    @Test
    fun gridCellsSumTo200AndEveryPresentPartHasAtLeastOneCell() {
        val p = desktopFixturePrompt()
        val cells = ContextTreemap.cells(p, p.window, cols = 20, rows = 10)
        assertEquals(200, cells.size)
        for (part in p.parts) {
            assertTrue("Missing cell for ${part.kind}", cells.any { it.kind == part.kind })
        }
        assertTrue("Expected free cells when tokens < window", cells.any { it.free })
    }
}
