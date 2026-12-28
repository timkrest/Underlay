// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.edge.EdgeLook
import com.timkrest.underlay.edge.edgeLookOrNull

@Immutable
public class UnderlayEdge(
    public val width: Dp = 14.dp,
    public val refraction: Dp = 10.dp,
    public val blurRadius: Dp = 2.dp,
) {

    init {
        requireEdgeLength("width", width.value)
        requireEdgeLength("refraction", refraction.value)
        requireEdgeLength("blurRadius", blurRadius.value)
    }

    internal fun lookIn(density: Density): EdgeLook? = with(density) {
        edgeLookOrNull(width.toPx(), refraction.toPx(), blurRadius.toPx())
    }

    override fun equals(other: Any?): Boolean =
        other is UnderlayEdge && width == other.width && refraction == other.refraction && blurRadius == other.blurRadius

    override fun hashCode(): Int = 31 * (31 * width.hashCode() + refraction.hashCode()) + blurRadius.hashCode()

    override fun toString(): String = "UnderlayEdge(width=$width, refraction=$refraction, blurRadius=$blurRadius)"
}

internal fun requireEdgeLength(name: String, length: Float): Float {
    require(length.isFinite() && length >= 0f) { "$name must be finite and not negative, got $length" }
    return length
}
