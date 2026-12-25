// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import androidx.compose.ui.graphics.ImageBitmap
import com.timkrest.underlay.UnderlaySource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal typealias HostSnapshotFactory = (onChange: () -> Unit) -> HostSnapshot

internal class HostSnapshot(
    private val host: HostCapture,
    private val blur: SnapshotBlur,
    private val scope: CoroutineScope,
    private val onChange: () -> Unit,
) {

    var image: HostImage? = null
        private set

    private var imageSigma = 0f
    private var hasFallenBack = false
    private var unblurred: ImageBitmap? = null
    private var sigma = 0f
    private var work: Job? = null
    private var isCaptureWanted = false

    val source: UnderlaySource
        get() = when {
            image != null -> UnderlaySource.Snapshot
            hasFallenBack -> UnderlaySource.Fallback
            else -> UnderlaySource.Pending
        }

    private val isBusy: Boolean get() = work?.isActive == true

    fun capture(sigma: Float) {
        this.sigma = sigma
        when (host.access) {
            HostAccess.Open -> {
                isCaptureWanted = true
                replaceWork { captureWhileWanted() }
            }
            HostAccess.Hidden -> isCaptureWanted = true
            HostAccess.Forbidden -> conceal()
        }
    }

    fun captureWhenIdle(sigma: Float) {
        if (isBusy) {
            this.sigma = sigma
            isCaptureWanted = true
        } else {
            capture(sigma)
        }
    }

    fun recheckHost() {
        when {
            host.access == HostAccess.Forbidden -> conceal()
            isCaptureWanted && !isBusy -> capture(sigma)
        }
    }

    fun reblur(sigma: Float) {
        this.sigma = sigma
        if (isBusy || isImageUpToDate()) return

        val captured = unblurred ?: return
        replaceWork {
            blurUntilCaughtUp(captured)
            captureWhileWanted()
        }
    }

    fun discard() {
        work?.cancel()
        blur.clearCache()
        image = null
        unblurred = null
        hasFallenBack = false
        isCaptureWanted = false
    }

    private fun conceal() {
        val hadFallenBack = source == UnderlaySource.Fallback
        discard()
        hasFallenBack = true
        isCaptureWanted = true
        if (!hadFallenBack) onChange()
    }

    private fun isImageUpToDate(): Boolean = image != null && imageSigma == sigma

    private fun replaceWork(block: suspend () -> Unit) {
        work?.cancel()
        val replacement = scope.launch(start = CoroutineStart.LAZY) { block() }
        work = replacement
        replacement.start()
    }

    private suspend fun captureWhileWanted() {
        while (isCaptureWanted && host.access == HostAccess.Open) captureOnce()
    }

    private suspend fun captureOnce() {
        isCaptureWanted = false
        when (val result = captureHost()) {
            is CaptureResult.Captured -> {
                unblurred = result.image
                blurUntilCaughtUp(result.image)
            }
            CaptureResult.Failed -> {
                fallBack()
                reblurIfOutdated()
            }
            CaptureResult.HostClosed -> {
                isCaptureWanted = true
                concealIfForbidden()
                reblurIfOutdated()
            }
        }
    }

    private suspend fun reblurIfOutdated() {
        val captured = unblurred ?: return
        if (!isImageUpToDate()) blurUntilCaughtUp(captured)
    }

    private suspend fun blurUntilCaughtUp(captured: ImageBitmap) {
        if (hasFallenBack) {
            hasFallenBack = false
            notifyChange()
        }
        do {
            val sigma = sigma
            val blurred = blurOrNull(captured, sigma)
            concealIfForbidden()
            if (blurred == null) {
                fallBack()
            } else {
                image = blurred
                imageSigma = sigma
                notifyChange()
            }
        } while (sigma != this.sigma)
    }

    private suspend fun fallBack() {
        hasFallenBack = true
        notifyChange()
    }

    private suspend fun concealIfForbidden() {
        if (host.access == HostAccess.Forbidden) conceal()
        currentCoroutineContext().ensureActive()
    }

    private suspend fun notifyChange() {
        onChange()
        currentCoroutineContext().ensureActive()
    }

    private suspend fun captureHost(): CaptureResult = nullIfOutOfMemory { host.capture() } ?: CaptureResult.Failed

    private suspend fun blurOrNull(captured: ImageBitmap, sigma: Float): HostImage? = nullIfOutOfMemory { blur.blur(captured, sigma) }

    private suspend inline fun <T : Any> nullIfOutOfMemory(work: () -> T): T? {
        val result = try {
            work()
        } catch (noMemory: OutOfMemoryError) {
            null
        }
        currentCoroutineContext().ensureActive()

        return result
    }
}
