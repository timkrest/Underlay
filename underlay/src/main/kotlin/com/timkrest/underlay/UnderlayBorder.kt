// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import com.timkrest.underlay.border.BorderLook
import com.timkrest.underlay.border.borderLookOrNull

@Immutable
public class UnderlayBorder(
    public val width: Dp,
    public val brightening: Float,
) {

    init {
        requireNotNegative("width", width.value)
        requireFraction("brightening", brightening)
    }

    internal fun lookIn(density: Density): BorderLook? = borderLookOrNull(with(density) { width.toPx() }, brightening)

    override fun equals(other: Any?): Boolean =
        other is UnderlayBorder && width == other.width && brightening == other.brightening

    override fun hashCode(): Int = 31 * width.hashCode() + brightening.hashCode()

    override fun toString(): String = "UnderlayBorder(width=$width, brightening=$brightening)"
}
