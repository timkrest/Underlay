// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.createBitmap
import com.timkrest.underlay.snapshot.BitmapImage
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.SnapshotBlur
import com.timkrest.underlay.snapshot.averagedInPairs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.nio.IntBuffer

internal class BoxBlurOnCpu : SnapshotBlur {

    private val buffersInUse = Mutex()
    private val buffers = PixelBuffers()
    private var lastResult: Blurred? = null

    override suspend fun blur(capture: ImageBitmap, sigma: Float): HostImage {
        lastResult?.takeIf { it.capture === capture && it.sigma == sigma }?.let { return it.image }

        val image = buffersInUse.withLock {
            withContext(Dispatchers.Default) {
                capture.asAndroidBitmap().blurredImage(sigma, buffers, throwIfCancelled = { ensureActive() })
            }
        }
        lastResult = Blurred(capture, sigma, image)

        return image
    }

    override fun clearCache() {
        lastResult = null
    }

    private class Blurred(val capture: ImageBitmap, val sigma: Float, val image: HostImage)
}

internal class PixelBuffers {

    var pixels = IntArray(0)
        private set
    var scratch = IntArray(0)
        private set

    fun resize(size: Int) {
        if (pixels.size == size) return

        val resizedPixels = IntArray(size)
        val resizedScratch = IntArray(size)
        pixels = resizedPixels
        scratch = resizedScratch
    }
}

internal fun Bitmap.blurredImage(sigma: Float, buffers: PixelBuffers = PixelBuffers(), throwIfCancelled: () -> Unit = {}): HostImage {
    if (sigma <= 0f) return BitmapImage(this)
    if (sigma < HALVING_FROM_SIGMA) return BitmapImage(boxBlurred(sigma, buffers, throwIfCancelled))

    val halved = averagedInPairs(width = (width + 1) / 2, height = (height + 1) / 2)
    throwIfCancelled()

    return BitmapImage(
        halved.boxBlurred(sigmaOnHalvedPixels(sigma), buffers, throwIfCancelled),
        hostPixelsPerPixel = 2 * CaptureScale.DOWNSCALE,
    )
}

private fun Bitmap.boxBlurred(sigma: Float, buffers: PixelBuffers, throwIfCancelled: () -> Unit): Bitmap {
    buffers.resize(width * height)
    copyPixelsToBuffer(IntBuffer.wrap(buffers.pixels))
    blurPixels(buffers.pixels, width, height, sigma, buffers.scratch, betweenAxes = throwIfCancelled)
    throwIfCancelled()

    return createBitmap(width, height).also { it.copyPixelsFromBuffer(IntBuffer.wrap(buffers.pixels)) }
}
