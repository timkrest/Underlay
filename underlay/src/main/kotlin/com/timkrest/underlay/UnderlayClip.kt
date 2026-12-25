// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.Path as ComposePath

internal class UnderlayClip(val path: Path, val size: IntSize, val uniformCornerRadiusPx: Float?) {

    companion object {

        fun of(shape: Shape, size: IntSize, layoutDirection: LayoutDirection, density: Density): UnderlayClip {
            val outline = shape.createOutline(size.toSize(), layoutDirection, density)
            val path = ComposePath().apply { addOutline(outline) }.asAndroidPath()

            return UnderlayClip(path, size, outline.uniformCornerRadiusOver(size.toSize()))
        }

        fun roundRect(left: Int, top: Int, size: IntSize, cornerRadiusPx: Float): UnderlayClip {
            val rect = RectF(left.toFloat(), top.toFloat(), (left + size.width).toFloat(), (top + size.height).toFloat())
            val path = Path().apply { addRoundRect(rect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW) }

            return UnderlayClip(path, size, cornerRadiusPx)
        }
    }
}

internal fun Outline.uniformCornerRadiusOver(size: Size): Float? = when (this) {
    is Outline.Rectangle -> 0f.takeIf { rect == size.toRect() }
    is Outline.Rounded -> roundRect.uniformCornerRadiusOver(size)
    is Outline.Generic -> null
}

internal fun RoundRect.uniformCornerRadiusOver(size: Size): Float? {
    val fillsSize = left == 0f && top == 0f && width == size.width && height == size.height
    if (!fillsSize || !isSimple) return null

    return topLeftCornerRadius.x
}
