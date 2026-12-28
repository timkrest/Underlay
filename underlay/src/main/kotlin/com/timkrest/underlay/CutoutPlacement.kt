// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Matrix
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.toSize
import com.timkrest.underlay.window.mapped

@ConsistentCopyVisibility
internal data class CutoutPlacement private constructor(
    val shape: Shape,
    val frame: ShapeFrame,
    val matrix: Matrix,
    val visible: Rect,
) {

    val bounds: Rect get() = matrix.mapped(frame.size.toSize().toRect())

    fun mappedBy(next: Matrix): CutoutPlacement =
        copy(matrix = Matrix(matrix).apply { postConcat(next) }, visible = next.mapped(visible))

    companion object {

        fun orNull(shape: Shape, frame: ShapeFrame, matrix: Matrix, visibleArea: Rect): CutoutPlacement? {
            val visible = matrix.mapped(frame.size.toSize().toRect()).intersect(visibleArea)
            if (visible.isEmpty) return null

            return CutoutPlacement(shape, frame, matrix, visible)
        }
    }
}
