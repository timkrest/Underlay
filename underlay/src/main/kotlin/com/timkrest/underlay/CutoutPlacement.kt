// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Matrix
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.timkrest.underlay.window.mapped

@ConsistentCopyVisibility
internal data class CutoutPlacement private constructor(
    val shape: Shape,
    val size: Size,
    val matrix: Matrix,
    val visible: Rect,
    val density: Density,
    val layoutDirection: LayoutDirection,
) {

    val bounds: Rect get() = matrix.mapped(size.toRect())

    fun mappedBy(next: Matrix): CutoutPlacement =
        copy(matrix = Matrix(matrix).apply { postConcat(next) }, visible = next.mapped(visible))

    companion object {

        fun orNull(
            shape: Shape,
            size: Size,
            matrix: Matrix,
            visibleArea: Rect,
            density: Density,
            layoutDirection: LayoutDirection,
        ): CutoutPlacement? {
            val visible = matrix.mapped(size.toRect()).intersect(visibleArea)
            if (visible.isEmpty) return null

            return CutoutPlacement(shape, size, matrix, visible, density, layoutDirection)
        }
    }
}
