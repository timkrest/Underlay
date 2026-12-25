// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.core.graphics.withTranslation

internal class BitmapImage(private val bitmap: Bitmap, private val hostPixelsPerPixel: Int = CaptureScale.DOWNSCALE) : HostImage {

    private val paint = bitmap.paintUntouchedByForceDark()

    override fun draw(canvas: Canvas, area: Rect, originInHost: IntOffset, colorFilter: ColorFilter?, alpha: Int) {
        paint.colorFilter = colorFilter
        paint.alpha = alpha
        canvas.withTranslation(-originInHost.x.toFloat(), -originInHost.y.toFloat()) {
            scale(hostPixelsPerPixel.toFloat(), hostPixelsPerPixel.toFloat())
            drawRect(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), paint)
        }
    }
}
