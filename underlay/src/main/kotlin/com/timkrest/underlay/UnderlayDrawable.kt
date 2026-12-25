// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt
import androidx.compose.ui.unit.IntSize
import com.timkrest.underlay.blur.OPAQUE

internal class UnderlayDrawable(
    private val previousBackground: Drawable?,
    @ColorInt tint: Int,
    @ColorInt fallback: Int,
) : Drawable() {

    private val painter = UnderlayPainter()
    private var drawableAlpha = OPAQUE

    var controller: UnderlayController? = null
        set(value) {
            field = value
            invalidateSelf()
        }

    @ColorInt
    var tintColor: Int = tint
        set(value) {
            field = value
            invalidateSelf()
        }

    @ColorInt
    var fallbackColor: Int = fallback
        set(value) {
            field = value
            invalidateSelf()
        }

    var cornerRadius: Float? = null
        set(value) {
            field = value
            clip = null
            invalidateSelf()
        }

    var noise: Float = 0f
        set(value) {
            field = value
            invalidateSelf()
        }

    private var clip: UnderlayClip? = null

    fun clipFor(size: IntSize): UnderlayClip? {
        val cornerRadius = cornerRadius ?: return null

        return clip?.takeIf { it.size == size } ?: UnderlayClip.roundRect(size, cornerRadius).also { clip = it }
    }

    override fun draw(canvas: Canvas) {
        val clip = clipFor(IntSize(bounds.width(), bounds.height()))
        painter.draw(canvas, bounds, controller, tintColor, fallbackColor, clip?.path, noise, drawableAlpha)
    }

    override fun setAlpha(alpha: Int) {
        drawableAlpha = alpha
        invalidateSelf()
    }

    override fun getAlpha(): Int = drawableAlpha

    override fun setColorFilter(colorFilter: ColorFilter?) {
        painter.setColorFilter(colorFilter)
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        previousBackground?.bounds = bounds
    }

    override fun onLayoutDirectionChanged(layoutDirection: Int): Boolean =
        previousBackground?.setLayoutDirection(layoutDirection) == true

    override fun getOutline(outline: Outline) {
        if (previousBackground != null) previousBackground.getOutline(outline) else super.getOutline(outline)
    }

    override fun getPadding(padding: Rect): Boolean {
        val overwritesViewPadding = false
        if (previousBackground == null) padding.setEmpty() else previousBackground.getPadding(padding)

        return overwritesViewPadding
    }

    override fun getIntrinsicWidth(): Int = previousBackground?.intrinsicWidth ?: super.getIntrinsicWidth()

    override fun getIntrinsicHeight(): Int = previousBackground?.intrinsicHeight ?: super.getIntrinsicHeight()

    override fun getMinimumWidth(): Int = previousBackground?.minimumWidth ?: super.getMinimumWidth()

    override fun getMinimumHeight(): Int = previousBackground?.minimumHeight ?: super.getMinimumHeight()

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
