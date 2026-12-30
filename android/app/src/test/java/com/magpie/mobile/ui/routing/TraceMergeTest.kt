package com.magpie.mobile.ui.routing

import com.magpie.mobile.data.RouteItem
import com.magpie.mobile.data.TraceResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Test

class TraceMergeTest {

    @Test
    fun deltaMergePreservesIdentityAndPrunesByIds() {
        val r1 = RouteItem(id = 1, model = "m1", done = true)
        val r2 = RouteItem(id = 2, model = "m2", done = false, bytes = 10)
        val old = mapOf(1L to r1, 2L to r2)

        val resp = TraceResponse(
            seq = 5,
            routes = listOf(
                RouteItem(id = 1, model = "m1", done = true), // equal to r1 -> keep r1 ref
                RouteItem(id = 2, model = "m2", done = true, bytes = 500), // updated
                RouteItem(id = 3, model = "m3", done = false), // new
            ),
            ids = listOf(1L, 2L, 3L),
        )
        val merged = mergeTrace(old, lastSeq = 2, resp = resp)
        assertEquals(listOf(3L, 2L, 1L), merged.keys.toList())
        assertSame("Equal RouteItem must preserve identity", r1, merged[1L])
        assertEquals(500L, merged[2L]?.bytes)

        // Eviction via ids
        val pruned = mergeTrace(merged, lastSeq = 5, resp = TraceResponse(seq = 6, ids = listOf(2L, 3L)))
        assertFalse(1L in pruned)
        assertEquals(2, pruned.size)
    }

    @Test
    fun serverSeqResetClearsOldMapAndCapsAt60() {
        val old = (1L..70L).associateWith { id -> RouteItem(id = id, done = true) }
        val capped = mergeTrace(old, lastSeq = 70L, resp = TraceResponse(seq = 71L))
        assertEquals(60, capped.size)
        assertEquals(70L, capped.keys.first())

        val reset = mergeTrace(
            capped,
            lastSeq = 71L,
            resp = TraceResponse(seq = 1L, routes = listOf(RouteItem(id = 100L))),
        )
        assertEquals(listOf(100L), reset.keys.toList())
    }
}
