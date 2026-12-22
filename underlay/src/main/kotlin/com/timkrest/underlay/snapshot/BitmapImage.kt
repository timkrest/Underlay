// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.withClip

internal class BitmapImage(private val bitmap: Bitmap) : HostImage {

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val source = Rect()
    private val destination = Rect()

    override fun draw(canvas: Canvas, area: Rect, clip: Path?, originInHost: IntOffset, colorFilter: ColorFilter?, alpha: Int) {
        val placement = SnapshotPlacement.of(
            originInHost = originInHost + IntOffset(area.left, area.top),
            size = IntSize(area.width(), area.height()),
            snapshot = IntSize(bitmap.width, bitmap.height),
        ) ?: return

        placement.source.copyInto(source)
        placement.destination.translate(area.left, area.top).copyInto(destination)
        paint.colorFilter = colorFilter
        paint.alpha = alpha
        canvas.withClip(area) {
            if (clip != null) clipPath(clip)
            drawBitmap(bitmap, source, destination, paint)
        }
    }

    private fun IntRect.copyInto(rect: Rect) = rect.set(left, top, right, bottom)
}
