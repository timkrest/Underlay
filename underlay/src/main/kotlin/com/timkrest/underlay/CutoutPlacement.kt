// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

@ConsistentCopyVisibility
internal data class CutoutPlacement private constructor(
    val shape: Shape,
    val bounds: Rect,
    val visible: Rect,
    val density: Density,
    val layoutDirection: LayoutDirection,
) {

    fun relativeTo(origin: Offset): CutoutPlacement =
        copy(bounds = bounds.translate(-origin), visible = visible.translate(-origin))

    companion object {

        fun orNull(
            shape: Shape,
            bounds: Rect,
            visibleArea: Rect,
            density: Density,
            layoutDirection: LayoutDirection,
        ): CutoutPlacement? {
            val visible = bounds.intersect(visibleArea)
            if (visible.isEmpty) return null

            return CutoutPlacement(shape, bounds, visible, density, layoutDirection)
        }
    }
}
