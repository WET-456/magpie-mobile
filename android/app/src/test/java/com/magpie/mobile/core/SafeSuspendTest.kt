package com.magpie.mobile.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class SafeSuspendTest {

    @Test
    fun rethrowsCancellationExceptionInsteadOfReturningFailure() = runBlocking {
        try {
            safeSuspendCatching {
                throw CancellationException("The coroutine scope left the composition")
            }
            fail("Expected CancellationException to be rethrown")
        } catch (ce: CancellationException) {
            assertEquals("The coroutine scope left the composition", ce.message)
        }
    }

    @Test
    fun wrapsNormalExceptionsAndReturnsSuccessValues() = runBlocking {
        val ok = safeSuspendCatching { 42 }
        assertTrue(ok.isSuccess)
        assertEquals(42, ok.getOrNull())

        val err = safeSuspendCatching { throw IOException("timeout") }
        assertTrue(err.isFailure)
        assertEquals("timeout", err.exceptionOrNull()?.message)
    }
}
