// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.core.graphics.withSave
import androidx.core.graphics.withScale

internal class BitmapImage(private val bitmap: Bitmap, private val hostPixelsPerPixel: Int = CaptureScale.DOWNSCALE) : HostImage {

    private val bounds = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
    private val paint = bitmap.paintUntouchedByForceDark()

    override fun draw(canvas: Canvas, area: Rect, colors: HostColors, alpha: Int) {
        val filters = colors.filtersInOrder()
        paint.colorFilter = filters.firstOrNull()
        paint.alpha = alpha
        canvas.withScale(hostPixelsPerPixel.toFloat(), hostPixelsPerPixel.toFloat()) {
            withLayersOver(bounds, filters.drop(1)) { drawRect(bounds, paint) }
        }
    }
}

private inline fun Canvas.withLayersOver(bounds: RectF, filters: List<ColorFilter>, drawContent: Canvas.() -> Unit) = withSave {
    for (filter in filters.asReversed()) {
        clipRect(bounds)
        saveLayer(bounds, Paint().also { it.colorFilter = filter })
    }
    drawContent()
}
