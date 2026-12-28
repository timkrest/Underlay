// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize

internal data class ShapeFrame(val size: IntSize, val density: Density, val layoutDirection: LayoutDirection) {

    fun outlineOf(shape: Shape): Outline = shape.createOutline(size.toSize(), layoutDirection, density)
}
