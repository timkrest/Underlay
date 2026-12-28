// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.timkrest.underlay.snapshot.GpuHostImage
import com.timkrest.underlay.snapshot.HostColors
import com.timkrest.underlay.snapshot.HostEffect
import com.timkrest.underlay.snapshot.HostImage
import com.timkrest.underlay.snapshot.SnapshotBlur
import com.timkrest.underlay.snapshot.paintUntouchedByForceDark

@RequiresApi(Build.VERSION_CODES.S)
internal class BlurOnGpu : SnapshotBlur {

    private val blurredCapture = BlurredNode("UnderlayBlurredHost")
    private val edgeOfCapture = BlurredNode("UnderlayEdgeOfHost")

    override suspend fun blur(capture: ImageBitmap, sigma: Float): HostImage = BlurredWhenDrawn(capture.asAndroidBitmap(), sigma)

    override fun clearCache() {
        blurredCapture.discard()
        edgeOfCapture.discard()
    }

    private inner class BlurredWhenDrawn(private val capture: Bitmap, private val sigma: Float) : GpuHostImage {

        private val region = Rect(0, 0, capture.width, capture.height)
        private val onSoftwareCanvas by lazy(LazyThreadSafetyMode.NONE) { capture.blurredImage(sigma) }

        override fun draw(canvas: Canvas, area: Rect, colors: HostColors, alpha: Int) {
            if (!canvas.isHardwareAccelerated) return onSoftwareCanvas.draw(canvas, area, colors, alpha)

            drawBlurred(canvas, blurredCapture, HostEffect(sigma, colors), alpha)
        }

        override fun drawForTheEdge(canvas: Canvas, area: Rect, effect: HostEffect) =
            drawBlurred(canvas, edgeOfCapture, effect, OPAQUE)

        private fun drawBlurred(canvas: Canvas, node: BlurredNode, effect: HostEffect, alpha: Int) {
            node.recordIfNew(capture, region) { drawRect(region, capture.paintUntouchedByForceDark()) }
            node.setEffect(effect)
            node.draw(canvas, alpha)
        }
    }
}
