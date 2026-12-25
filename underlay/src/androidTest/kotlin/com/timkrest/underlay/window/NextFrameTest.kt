// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals

@RunWith(AndroidJUnit4::class)
class NextFrameTest {

    private var runs = 0

    @Test
    fun requestsWithinOneFrameRunOnce() = withNextFrame { nextFrame ->
        nextFrame.request()
        nextFrame.request()
        awaitTwoFrames()

        assertEquals(1, runs)
    }

    @Test
    fun aCancelledRequestNeverRuns() = withNextFrame { nextFrame ->
        nextFrame.request()
        nextFrame.cancel()
        awaitTwoFrames()

        assertEquals(0, runs)
    }

    private fun withNextFrame(test: suspend (NextFrame) -> Unit) = runBlocking(AndroidUiDispatcher.Main) {
        test(NextFrame { runs++ })
    }

    private suspend fun awaitTwoFrames() = repeat(2) { awaitVsync() }
}
