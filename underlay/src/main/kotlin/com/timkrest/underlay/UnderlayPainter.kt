// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.withClip
import com.timkrest.underlay.blur.OPAQUE
import com.timkrest.underlay.snapshot.SnapshotPlacement
import kotlin.math.roundToInt

internal class UnderlayPainter {

    private val fill = Paint()
    private val snapshotPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val snapshotSource = Rect()
    private val snapshotDestination = Rect()
    private var colorFilter: ColorFilter? = null
    private var grain: Paint? = null

    fun setColorFilter(colorFilter: ColorFilter?) {
        this.colorFilter = colorFilter
        fill.colorFilter = colorFilter
        snapshotPaint.colorFilter = colorFilter
        grain?.colorFilter = colorFilter
    }

    fun draw(
        canvas: Canvas,
        bounds: Rect,
        controller: UnderlayController?,
        @ColorInt tint: Int,
        @ColorInt fallback: Int,
        clip: Path?,
        noise: Float,
        alpha: Int = OPAQUE,
    ) {
        val source = controller?.source ?: UnderlaySource.Fallback
        if (source == UnderlaySource.Snapshot) controller?.let { drawSnapshotOf(it, canvas, bounds, clip, alpha) }
        if (source == UnderlaySource.Fallback) drawColor(canvas, bounds, clip, fallback, alpha)
        if (noise > 0f) drawGrain(canvas, bounds, clip, noise, alpha)
        if (source != UnderlaySource.Fallback) drawColor(canvas, bounds, clip, tint, alpha)
    }

    fun drawSnapshot(
        canvas: Canvas,
        bounds: Rect,
        hostSnapshot: ImageBitmap,
        originInHost: IntOffset,
        alpha: Int,
        clip: Path? = null,
    ) {
        val snapshot = hostSnapshot.drawableOn(canvas) ?: return
        val placement = SnapshotPlacement.of(
            originInHost = originInHost + IntOffset(bounds.left, bounds.top),
            size = IntSize(bounds.width(), bounds.height()),
            snapshot = IntSize(snapshot.width, snapshot.height),
        ) ?: return

        placement.source.copyInto(snapshotSource)
        placement.destination.translate(bounds.left, bounds.top).copyInto(snapshotDestination)
        snapshotPaint.alpha = alpha
        canvas.withClip(bounds) {
            if (clip != null) clipPath(clip)
            drawBitmap(snapshot, snapshotSource, snapshotDestination, snapshotPaint)
        }
    }

    private fun drawSnapshotOf(controller: UnderlayController, canvas: Canvas, bounds: Rect, clip: Path?, alpha: Int) {
        val snapshotAlpha = (controller.snapshotAlpha * alpha).roundToInt()
        if (controller.drawLiveHost(canvas, bounds, clip, colorFilter, snapshotAlpha)) return

        val snapshot = controller.snapshot ?: return
        val origin = controller.recordDrawnOrigin() ?: return

        drawSnapshot(canvas, bounds, snapshot, origin, snapshotAlpha, clip)
    }

    private fun drawColor(canvas: Canvas, bounds: Rect, clip: Path?, @ColorInt color: Int, alpha: Int) {
        fill.color = color
        fill.alpha = fill.alpha * alpha / OPAQUE
        fill.isAntiAlias = clip != null
        canvas.drawArea(bounds, clip, fill)
    }

    private fun drawGrain(canvas: Canvas, bounds: Rect, clip: Path?, noise: Float, alpha: Int) {
        val grain = grain ?: Grain.paint().also {
            it.colorFilter = colorFilter
            grain = it
        }
        grain.alpha = (noise * alpha).roundToInt()
        canvas.drawArea(bounds, clip, grain)
    }

    private fun Canvas.drawArea(bounds: Rect, clip: Path?, paint: Paint) {
        if (clip == null) drawRect(bounds, paint) else drawPath(clip, paint)
    }

    private fun IntRect.copyInto(rect: Rect) = rect.set(left, top, right, bottom)
}

private fun ImageBitmap.drawableOn(canvas: Canvas): Bitmap? {
    val bitmap = asAndroidBitmap()
    if (canvas.isHardwareAccelerated || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return bitmap
    if (bitmap.config != Bitmap.Config.HARDWARE) return bitmap

    return bitmap.copy(Bitmap.Config.ARGB_8888, false)
}
