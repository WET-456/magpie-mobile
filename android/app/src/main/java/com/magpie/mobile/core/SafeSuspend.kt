package com.magpie.mobile.core

import kotlinx.coroutines.CancellationException

/**
 * Coroutine-safe replacement for Kotlin stdlib [runCatching] inside suspend / Compose scopes:
 * NEVER swallows [CancellationException] (such as Compose's `LeftCompositionCancellationException`:
 * "The coroutine scope left the composition"), preventing false red error banners on tab switch
 * or navigation transitions.
 */
suspend inline fun <T> safeSuspendCatching(crossinline block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (t: Throwable) {
        Result.failure(t)
    }
