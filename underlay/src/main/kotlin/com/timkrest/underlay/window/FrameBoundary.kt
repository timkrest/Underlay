// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.view.Choreographer
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

internal suspend fun awaitDrawnFrame() {
    withFrameNanos { }
    awaitVsync()
}

internal class NextFrame(private val action: () -> Unit) {

    private val choreographer = Choreographer.getInstance()
    private var isRequested = false
    private val callback = Choreographer.FrameCallback {
        isRequested = false
        action()
    }

    fun request() {
        if (isRequested) return

        isRequested = true
        choreographer.postFrameCallback(callback)
    }

    fun cancel() {
        isRequested = false
        choreographer.removeFrameCallback(callback)
    }
}

internal suspend fun awaitVsync(): Unit = suspendCancellableCoroutine { continuation ->
    val choreographer = Choreographer.getInstance()
    val callback = Choreographer.FrameCallback { continuation.resume(Unit) }

    choreographer.postFrameCallback(callback)
    continuation.invokeOnCancellation { choreographer.removeFrameCallback(callback) }
}
