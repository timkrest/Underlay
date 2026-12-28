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

    private sealed interface Picture {

        data object Awaited : Picture

        class Blurred(val image: HostImage, val sigma: Float) : Picture

        data object Missing : Picture
    }

    private var picture: Picture = Picture.Awaited
    private var unblurred: ImageBitmap? = null
    private var sigma = 0f
    private var work: Job? = null
    private var isCaptureWanted = false

    val image: HostImage? get() = (picture as? Picture.Blurred)?.image

    val source: UnderlaySource
        get() = when (picture) {
            Picture.Awaited -> UnderlaySource.Pending
            is Picture.Blurred -> UnderlaySource.Snapshot
            Picture.Missing -> UnderlaySource.Fallback
        }

    private val isBusy: Boolean get() = work?.isActive == true

    fun capture(sigma: Float) {
        this.sigma = sigma
        isCaptureWanted = true
        when (host.access) {
            HostAccess.Open -> startCapturing()
            HostAccess.Hidden -> Unit
            HostAccess.Forbidden -> conceal()
        }
    }

    fun captureWhenIdle(sigma: Float) {
        this.sigma = sigma
        isCaptureWanted = true
        if (!isBusy && host.access == HostAccess.Open) startCapturing()
    }

    fun recheckHost() {
        when {
            host.access == HostAccess.Forbidden -> conceal()
            isCaptureWanted && !isBusy -> capture(sigma)
        }
    }

    fun reblur(sigma: Float) {
        this.sigma = sigma
        if (isBusy || isPictureUpToDate()) return

        val captured = unblurred ?: return
        replaceWork {
            blurUntilCaughtUp(captured)
            captureWhileWanted()
        }
    }

    fun discard() {
        work?.cancel()
        blur.clearCache()
        picture = Picture.Awaited
        unblurred = null
        isCaptureWanted = false
    }

    suspend fun pixels(): ImageBitmap? = unblurred ?: (captureHost() as? CaptureResult.Captured)?.image

    private fun conceal() {
        val wasMissing = picture == Picture.Missing
        discard()
        picture = Picture.Missing
        isCaptureWanted = true
        if (!wasMissing) onChange()
    }

    private fun startCapturing() = replaceWork { captureWhileWanted() }

    private fun isPictureUpToDate(): Boolean = (picture as? Picture.Blurred)?.sigma == sigma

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
        if (!isPictureUpToDate()) blurUntilCaughtUp(captured)
    }

    private suspend fun blurUntilCaughtUp(captured: ImageBitmap) {
        if (picture == Picture.Missing) {
            picture = Picture.Awaited
            notifyChange()
        }
        do {
            val sigma = sigma
            val blurred = blurOrNull(captured, sigma)
            concealIfForbidden()
            if (blurred == null) {
                fallBack()
            } else {
                picture = Picture.Blurred(blurred, sigma)
                notifyChange()
            }
        } while (sigma != this.sigma)
    }

    private suspend fun fallBack() {
        if (picture == Picture.Awaited) picture = Picture.Missing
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
