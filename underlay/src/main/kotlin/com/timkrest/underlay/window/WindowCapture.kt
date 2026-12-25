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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withScale
import com.timkrest.underlay.snapshot.CaptureResult
import com.timkrest.underlay.snapshot.CaptureScale
import com.timkrest.underlay.snapshot.HostAccess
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

    override val access: HostAccess
        get() = when {
            !isAllowed() -> HostAccess.Forbidden
            !window.decorView.isDrawable() -> HostAccess.Hidden
            else -> HostAccess.Open
        }

    override suspend fun capture(): CaptureResult {
        repeat(CAPTURE_ATTEMPTS) {
            awaitDrawnFrame()
            if (access != HostAccess.Open) return CaptureResult.HostClosed

            val captured = window.captureDownscaled()
            if (captured != null && access != HostAccess.Forbidden) return CaptureResult.Captured(captured.asImageBitmap())
            if (access != HostAccess.Open) return CaptureResult.HostClosed
        }

        return CaptureResult.Failed
    }
}

internal suspend fun Window.captureDownscaled(): Bitmap? {
    val width = CaptureScale.snapshotCeil(decorView.width)
    val height = CaptureScale.snapshotCeil(decorView.height)
    val halfway = copyHalfwayDownscaled() ?: return decorView.drawDownscaled(width, height)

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
        val (left, top) = topLeftInWindow()
        Canvas(drawn).withScale(1f / CaptureScale.DOWNSCALE, 1f / CaptureScale.DOWNSCALE) {
            translate(left.toFloat(), top.toFloat())
            draw(this)
        }
    }
} catch (softwareRenderingRefused: RuntimeException) {
    null
}

internal fun View.isDrawable(): Boolean = isShown && width > 0 && height > 0
