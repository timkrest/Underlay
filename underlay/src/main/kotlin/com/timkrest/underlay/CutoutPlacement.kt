// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Matrix
import androidx.compose.ui.geometry.Offset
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
    val clipCorners: List<Offset>?,
) {

    fun mappedBy(next: Matrix): CutoutPlacement =
        copy(matrix = Matrix(matrix).apply { postConcat(next) }, clipCorners = clipCorners?.let(next::mapped))

    companion object {

        fun orNull(shape: Shape, frame: ShapeFrame, matrix: Matrix, visibleArea: Rect): CutoutPlacement? {
            val bounds = matrix.mapped(frame.size.toSize().toRect())
            val visible = bounds.intersect(visibleArea)
            if (visible.isEmpty) return null

            return CutoutPlacement(shape, frame, matrix, clipCorners = if (visible == bounds) null else visible.corners())
        }

        private fun Rect.corners(): List<Offset> = listOf(topLeft, topRight, bottomRight, bottomLeft)
    }
}
