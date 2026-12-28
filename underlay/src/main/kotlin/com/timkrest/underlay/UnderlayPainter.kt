// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import androidx.annotation.ColorInt
import com.timkrest.underlay.blur.OPAQUE
import com.timkrest.underlay.snapshot.HostColors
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

    fun draw(canvas: Canvas, controller: UnderlayController?, look: UnderlayLook, clip: UnderlayClip, alpha: Int = OPAQUE) {
        val source = controller?.source ?: UnderlaySource.Fallback
        val fillAlpha = look.progress.alphaOf(alpha)
        if (source == UnderlaySource.Snapshot) controller?.drawSnapshot(canvas, clip, hostColorsOf(look), alpha)
        if (source == UnderlaySource.Fallback) drawColor(canvas, clip, look.fallback, fillAlpha)
        if (look.noise > 0f) drawGrain(canvas, clip, look.noise, fillAlpha)
        if (source != UnderlaySource.Fallback) drawColor(canvas, clip, look.tint, fillAlpha)
    }

    private fun hostColorsOf(look: UnderlayLook) = HostColors(look.progress.saturationOf(look.saturation), colorFilter)

    private fun drawColor(canvas: Canvas, clip: UnderlayClip, @ColorInt color: Int, alpha: Int) {
        fill.color = color
        fill.alpha = fill.alpha * alpha / OPAQUE
        fill.isAntiAlias = clip is UnderlayClip.Outlined
        canvas.drawArea(clip, fill)
    }

    private fun drawGrain(canvas: Canvas, clip: UnderlayClip, noise: Float, alpha: Int) {
        val grain = grain ?: Grain.paint().also {
            it.colorFilter = colorFilter
            grain = it
        }
        grain.alpha = (noise * alpha).roundToInt()
        canvas.drawArea(clip, grain)
    }

    private fun Canvas.drawArea(clip: UnderlayClip, paint: Paint) {
        when (clip) {
            is UnderlayClip.Bounds -> drawRect(clip.bounds, paint)
            is UnderlayClip.Outlined -> drawPath(clip.path, paint)
        }
    }
}
