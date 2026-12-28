// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.luminance

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ThrottledTest {

    private val startedAt = mutableListOf<Long>()

    @Test
    fun `the first request runs at once`() = runTest {
        throttled().request()
        runCurrent()

        assertEquals(listOf(0L), startedAt)
    }

    @Test
    fun `requests in one interval end in one run after it`() = runTest {
        val throttled = throttled()
        repeat(5) {
            throttled.request()
            advanceTimeBy(INTERVAL_MILLIS / 10)
        }
        advanceTimeBy(INTERVAL_MILLIS * 5)

        assertEquals(listOf(0L, INTERVAL_MILLIS), startedAt)
    }

    @Test
    fun `a request during a run is not lost`() = runTest {
        val isDone = CompletableDeferred<Unit>()
        val throttled = throttled { isDone.await() }
        throttled.request()
        runCurrent()

        throttled.request()
        isDone.complete(Unit)
        advanceTimeBy(INTERVAL_MILLIS * 5)

        assertEquals(listOf(0L, INTERVAL_MILLIS), startedAt)
    }

    @Test
    fun `a request after a quiet interval runs at once`() = runTest {
        val throttled = throttled()
        throttled.request()
        advanceTimeBy(INTERVAL_MILLIS * 3)

        throttled.request()
        runCurrent()

        assertEquals(listOf(0L, INTERVAL_MILLIS * 3), startedAt)
    }

    @Test
    fun `a cancelled request never runs`() = runTest {
        val throttled = throttled()
        throttled.request()
        runCurrent()
        throttled.request()

        throttled.cancel()
        advanceTimeBy(INTERVAL_MILLIS * 5)

        assertEquals(listOf(0L), startedAt)
    }

    private fun TestScope.throttled(work: suspend () -> Unit = {}) = Throttled(backgroundScope, INTERVAL_MILLIS) {
        startedAt += currentTime
        work()
    }

    private companion object {
        const val INTERVAL_MILLIS = 500L
    }
}
