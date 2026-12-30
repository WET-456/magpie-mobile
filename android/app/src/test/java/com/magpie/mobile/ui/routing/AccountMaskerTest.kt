package com.magpie.mobile.ui.routing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountMaskerTest {

    @Test
    fun masksProviderEmailKeyAndBoundarySafeInText() {
        val on = AccountMasker(on = true, words = setOf("weason", "Armor"))
        assertEquals("w•••••", on.name("weason").shown)
        assertEquals("a•••@•••", on.email("alice@example.com").shown)
        assertEquals("••••", on.key("...Sh5J").shown)
        assertEquals("API key ••••", on.key("API key ...Sh5J").shown)

        // Whole-word provider prefix masked; hyphen-joined token untouched
        assertEquals("w•••••/deepseek-v4.1-flash", on.inText("weason/deepseek-v4.1-flash").shown)
        assertEquals("deepseek-weason-x", on.inText("deepseek-weason-x").shown)

        // Built-in / agent names never masked
        val dsh = on.name("dsh-go")
        assertFalse(dsh.maskable)
        assertEquals("dsh-go", dsh.shown)
    }

    @Test
    fun offStatePreservesRawTextWhileFlaggingMaskable() {
        val off = AccountMasker(on = false, words = setOf("weason"))
        val m = off.name("weason")
        assertTrue(m.maskable)
        assertEquals("weason", m.shown)
        assertEquals("weason", m.raw)

        val ref = off.inText("weason/deepseek-v4.1")
        assertTrue(ref.maskable)
        assertEquals("weason/deepseek-v4.1", ref.shown)
    }
}
