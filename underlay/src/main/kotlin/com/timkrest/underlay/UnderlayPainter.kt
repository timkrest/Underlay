// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.RectF
import androidx.annotation.ColorInt
import androidx.core.graphics.alpha
import androidx.core.graphics.withSave
import com.timkrest.underlay.blur.OPAQUE
import com.timkrest.underlay.border.borderPainterOrNull
import com.timkrest.underlay.snapshot.HostColors
import kotlin.math.roundToInt

internal class UnderlayPainter {

    private class Layers(
        val controller: UnderlayController?,
        val source: UnderlaySource,
        val look: UnderlayLook,
        val clip: UnderlayClip,
        val fillAlpha: Int,
    )

    private val fill = Paint()
    private var colorFilter: ColorFilter? = null
    private var grain: Paint? = null
    private val borderPainter = borderPainterOrNull()

    fun setColorFilter(colorFilter: ColorFilter?) {
        this.colorFilter = colorFilter
        fill.colorFilter = colorFilter
        grain?.colorFilter = colorFilter
        borderPainter?.colorFilter = colorFilter
    }

    fun draw(canvas: Canvas, controller: UnderlayController?, look: UnderlayLook, clip: UnderlayClip, alpha: Int = OPAQUE) {
        val source = controller?.source ?: UnderlaySource.Fallback
        val fillAlpha = look.progress.alphaOf(alpha)
        val pictureAlpha = when (source) {
            UnderlaySource.Snapshot -> controller?.prepareSnapshot(canvas, alpha) ?: 0
            UnderlaySource.Fallback -> look.fallback.alpha * fillAlpha / OPAQUE
            UnderlaySource.SystemBlur, UnderlaySource.Pending -> 0
        }
        val layers = Layers(controller, source, look, clip, fillAlpha)
        val fadesUnderBorder = look.border != null && borderPainter != null && pictureAlpha in 1..<OPAQUE
        if (!fadesUnderBorder) return canvas.draw(layers, pictureAlpha)

        canvas.draw(layers, pictureAlpha = 0)
        canvas.withSave {
            saveLayerAlpha(RectF(clip.bounds), pictureAlpha)
            draw(layers, pictureAlpha = OPAQUE)
        }
    }

    private fun Canvas.draw(layers: Layers, pictureAlpha: Int) = with(layers) {
        if (source == UnderlaySource.Snapshot) controller?.drawSnapshot(this@draw, clip, hostColorsOf(look), pictureAlpha)
        if (source == UnderlaySource.Fallback) drawColor(clip, look.fallback, pictureAlpha)
        if (look.noise > 0f) drawGrain(clip, look.noise, fillAlpha)
        if (source != UnderlaySource.Fallback) drawColor(clip, look.tint, look.tint.alpha * fillAlpha / OPAQUE)
        if (look.border != null) {
            borderPainter?.brighten(this@draw, clip, look.border, fillAlpha, isOverOpaquePicture = pictureAlpha == OPAQUE)
        }
    }

    private fun hostColorsOf(look: UnderlayLook) = HostColors(look.progress.saturationOf(look.saturation), colorFilter)

    private fun Canvas.drawColor(clip: UnderlayClip, @ColorInt color: Int, alpha: Int) {
        fill.color = color
        fill.alpha = alpha
        fill.isAntiAlias = clip is UnderlayClip.Outlined
        drawArea(clip, fill)
    }

    private fun Canvas.drawGrain(clip: UnderlayClip, noise: Float, alpha: Int) {
        val grain = grain ?: Grain.paint().also {
            it.colorFilter = colorFilter
            grain = it
        }
        grain.alpha = (noise * alpha).roundToInt()
        drawArea(clip, grain)
    }

    private fun Canvas.drawArea(clip: UnderlayClip, paint: Paint) {
        when (clip) {
            is UnderlayClip.Bounds -> drawRect(clip.bounds, paint)
            is UnderlayClip.Outlined -> drawPath(clip.path, paint)
        }
    }
}
