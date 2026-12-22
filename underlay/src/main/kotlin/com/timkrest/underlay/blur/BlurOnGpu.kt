// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.IntOffset
import com.timkrest.underlay.snapshot.BitmapImage
import com.timkrest.underlay.snapshot.HostImage

@RequiresApi(Build.VERSION_CODES.S)
internal class BlurOnGpu : SnapshotBlur {

    private val blurredCapture = BlurredNode()
    private val capturePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var recorded: Bitmap? = null

    override suspend fun blur(capture: ImageBitmap, sigma: Float): HostImage = BlurredWhenDrawn(capture.asAndroidBitmap(), sigma)

    override fun clearCache() {
        blurredCapture.discard()
        recorded = null
    }

    private fun recordIfNew(capture: Bitmap) {
        val region = Rect(0, 0, capture.width, capture.height)
        if (capture === recorded && blurredCapture.isRecordedOver(region)) return

        blurredCapture.record(region) { drawBitmap(capture, 0f, 0f, capturePaint) }
        recorded = capture
    }

    private inner class BlurredWhenDrawn(private val capture: Bitmap, private val sigma: Float) : HostImage {

        private val onSoftwareCanvas by lazy(LazyThreadSafetyMode.NONE) {
            BitmapImage(capture.boxBlurred(boxBlurRadiusForSigma(sigma)))
        }

        override fun draw(canvas: Canvas, area: Rect, clip: Path?, originInHost: IntOffset, colorFilter: ColorFilter?, alpha: Int) {
            if (!canvas.isHardwareAccelerated) return onSoftwareCanvas.draw(canvas, area, clip, originInHost, colorFilter, alpha)

            recordIfNew(capture)
            blurredCapture.setEffect(sigma, colorFilter)
            blurredCapture.draw(canvas, area, clip, originInHost, alpha)
        }
    }
}
