// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.graphics.createBitmap
import com.timkrest.underlay.snapshot.BitmapImage
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.SnapshotBlur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class BoxBlurOnCpu : SnapshotBlur {

    private val buffersInUse = Mutex()
    private var buffers = PixelBuffers(size = 0)
    private var lastResult: Blurred? = null

    override suspend fun blur(capture: ImageBitmap, sigma: Float): HostImage {
        val radius = boxBlurRadiusForSigma(sigma)
        lastResult?.takeIf { it.capture === capture && it.radius == radius }?.let { return it.image }

        val sharp = capture.asAndroidBitmap()
        val image = BitmapImage(if (radius == 0) sharp else blurred(sharp, radius))
        lastResult = Blurred(capture, radius, image)

        return image
    }

    override fun clearCache() {
        lastResult = null
    }

    private suspend fun blurred(capture: Bitmap, radius: Int): Bitmap = buffersInUse.withLock {
        withContext(Dispatchers.Default) {
            capture.boxBlurred(radius, buffersFor(capture), throwIfCancelled = { ensureActive() })
        }
    }

    private fun buffersFor(capture: Bitmap): PixelBuffers {
        val size = capture.width * capture.height
        if (buffers.pixels.size != size) buffers = PixelBuffers(size)
        return buffers
    }

    private class Blurred(val capture: ImageBitmap, val radius: Int, val image: HostImage)
}

internal class PixelBuffers(size: Int) {
    val pixels = IntArray(size)
    val scratch = IntArray(size)
}

internal fun Bitmap.boxBlurred(
    radius: Int,
    buffers: PixelBuffers = PixelBuffers(width * height),
    throwIfCancelled: () -> Unit = {},
): Bitmap {
    getPixels(buffers.pixels, 0, width, 0, 0, width, height)
    blurPixels(buffers.pixels, width, height, radius, buffers.scratch, beforeEachPass = throwIfCancelled)
    throwIfCancelled()

    return createBitmap(width, height).also { it.setPixels(buffers.pixels, 0, width, 0, 0, width, height) }
}
