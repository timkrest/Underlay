// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.border

import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.os.Build
import androidx.annotation.ColorInt
import androidx.annotation.RequiresApi
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import com.timkrest.underlay.UnderlayClip
import com.timkrest.underlay.blur.OPAQUE
import com.timkrest.underlay.blur.argb
import com.timkrest.underlay.snapshot.paintUntouchedByForceDark
import kotlin.math.roundToInt

internal interface BorderPainter {

    var colorFilter: ColorFilter?

    fun brighten(canvas: Canvas, clip: UnderlayClip, look: BorderLook, alpha: Int, isOverOpaquePicture: Boolean)
}

internal fun borderPainterOrNull(): BorderPainter? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) DodgingBorderPainter() else null

@RequiresApi(Build.VERSION_CODES.Q)
private class DodgingBorderPainter : BorderPainter {

    private class Dodge(val brightening: Float, val paint: Paint)

    private val white by lazy(LazyThreadSafetyMode.NONE) { strokeOf(Color.WHITE) }
    private var dodge: Dodge? = null

    override var colorFilter: ColorFilter? = null

    override fun brighten(canvas: Canvas, clip: UnderlayClip, look: BorderLook, alpha: Int, isOverOpaquePicture: Boolean) {
        val stroke = if (isOverOpaquePicture) dodgeBy(look.brightening) else white
        val strokeWithClippedOuterHalf = look.widthPx * 2
        stroke.strokeWidth = strokeWithClippedOuterHalf
        stroke.alpha = if (isOverOpaquePicture) alpha else (look.brightening * alpha).roundToInt()
        stroke.colorFilter = colorFilter
        canvas.withClip(clip.bounds) {
            when (clip) {
                is UnderlayClip.Bounds -> drawRect(clip.bounds, stroke)
                is UnderlayClip.Outlined -> {
                    clipPath(clip.path)
                    drawPath(clip.contour, stroke)
                }
            }
        }
    }

    private fun dodgeBy(brightening: Float): Paint {
        dodge?.takeIf { it.brightening == brightening }?.let { return it.paint }

        val gray = (brightening * OPAQUE).roundToInt()
        val paint = strokeOf(argb(OPAQUE, gray, gray, gray)).apply { blendMode = BlendMode.COLOR_DODGE }
        dodge = Dodge(brightening, paint)
        return paint
    }
}

private fun strokeOf(@ColorInt color: Int): Paint =
    createBitmap(1, 1).apply { eraseColor(color) }.paintUntouchedByForceDark().apply {
        style = Paint.Style.STROKE
        isAntiAlias = true
    }
