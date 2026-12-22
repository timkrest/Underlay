// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import androidx.annotation.ColorInt
import com.timkrest.underlay.blur.OPAQUE
import kotlin.math.roundToInt

internal class UnderlayPainter {

    private val fill = Paint()
    private var colorFilter: ColorFilter? = null
    private var grain: Paint? = null

    fun setColorFilter(colorFilter: ColorFilter?) {
        this.colorFilter = colorFilter
        fill.colorFilter = colorFilter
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
        if (source == UnderlaySource.Snapshot) controller?.drawSnapshot(canvas, bounds, clip, colorFilter, alpha)
        if (source == UnderlaySource.Fallback) drawColor(canvas, bounds, clip, fallback, alpha)
        if (noise > 0f) drawGrain(canvas, bounds, clip, noise, alpha)
        if (source != UnderlaySource.Fallback) drawColor(canvas, bounds, clip, tint, alpha)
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
}
