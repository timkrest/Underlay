// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.Window
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.HostCapture
import com.timkrest.underlay.snapshot.averagedInPairs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

private const val CAPTURE_ATTEMPTS = 3
private const val COPY_DOWNSCALE = CaptureScale.DOWNSCALE / 2

private val mainHandler = Handler(Looper.getMainLooper())

internal class WindowCapture(private val window: Window, private val isAllowed: () -> Boolean) : HostCapture {

    override suspend fun capture(): ImageBitmap? {
        repeat(CAPTURE_ATTEMPTS) {
            awaitDrawnFrame()
            if (!isAllowed()) return null
            val captured = window.captureDownscaled()
            if (captured != null) return captured.takeIf { isAllowed() }?.asImageBitmap()
        }

        return null
    }
}

internal suspend fun Window.captureDownscaled(): Bitmap? {
    val view = decorView
    if (!view.isDrawable()) return null

    val width = CaptureScale.snapshotCeil(view.width)
    val height = CaptureScale.snapshotCeil(view.height)
    val halfway = copyHalfwayDownscaled() ?: return view.drawDownscaled(width, height)

    return withContext(Dispatchers.Default) { halfway.averagedInPairs(width, height) }
}

private suspend fun Window.copyHalfwayDownscaled(): Bitmap? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null

    val halfway = createBitmap(
        width = (decorView.width / COPY_DOWNSCALE).coerceAtLeast(1),
        height = (decorView.height / COPY_DOWNSCALE).coerceAtLeast(1),
    )
    return try {
        halfway.takeIf { requestPixelCopy(it) }
    } catch (noBackingSurface: IllegalArgumentException) {
        null
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private suspend fun Window.requestPixelCopy(destination: Bitmap): Boolean =
    suspendCancellableCoroutine { continuation ->
        PixelCopy.request(
            this,
            Rect(0, 0, destination.width * COPY_DOWNSCALE, destination.height * COPY_DOWNSCALE),
            destination,
            { result -> continuation.resume(result == PixelCopy.SUCCESS) },
            mainHandler,
        )
    }

private fun View.drawDownscaled(width: Int, height: Int): Bitmap? = try {
    createBitmap(width, height).also { drawn ->
        Canvas(drawn).withScale(1f / CaptureScale.DOWNSCALE, 1f / CaptureScale.DOWNSCALE) { draw(this) }
    }
} catch (softwareRenderingRefused: RuntimeException) {
    null
}

internal fun View.isDrawable(): Boolean = isShown && width > 0 && height > 0
