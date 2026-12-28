// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.withTranslation
import com.timkrest.underlay.blur.OPAQUE
import kotlin.properties.Delegates

internal class UnderlayDrawable(
    private val previousBackground: Drawable?,
    look: UnderlayLook,
) : Drawable() {

    private val painter = UnderlayPainter()
    private val clips = UnderlayClipCache()
    private var drawableAlpha by redrawing(OPAQUE)

    var controller: UnderlayController? by redrawing(null)
    var look: UnderlayLook by redrawing(look)
    var shape: RoundedRectangle? by redrawing(null)
    var cutout: UnderlayCutout? by redrawing(null)

    fun clipFor(size: IntSize, cutout: CutoutPlacement?): UnderlayClip =
        clips.clipFor(shape, ShapeFrame(size, PIXELS, LayoutDirection.Ltr), cutout)

    override fun draw(canvas: Canvas) {
        val clip = clipFor(IntSize(bounds.width(), bounds.height()), controller?.cutoutToDraw())
        canvas.withTranslation(bounds.left.toFloat(), bounds.top.toFloat()) {
            painter.draw(this, controller, look, clip, drawableAlpha)
        }
    }

    override fun setAlpha(alpha: Int) {
        drawableAlpha = alpha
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

    private fun <T> redrawing(initial: T) = Delegates.observable(initial) { _, _, _ -> invalidateSelf() }

    private companion object {
        val PIXELS = Density(1f)
    }
}
