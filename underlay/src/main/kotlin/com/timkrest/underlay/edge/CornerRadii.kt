// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.edge

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline

internal data class CornerRadii(val topLeft: Float, val topRight: Float, val bottomRight: Float, val bottomLeft: Float) {

    val uniformPx: Float? get() = topLeft.takeIf { it == topRight && it == bottomRight && it == bottomLeft }

    operator fun times(scale: Float) = CornerRadii(topLeft * scale, topRight * scale, bottomRight * scale, bottomLeft * scale)

    fun fittedInto(size: Size): CornerRadii = this * minOf(
        fitOf(topLeft + topRight, size.width),
        fitOf(bottomLeft + bottomRight, size.width),
        fitOf(topLeft + bottomLeft, size.height),
        fitOf(topRight + bottomRight, size.height),
    )

    companion object {
        val Square = CornerRadii(0f, 0f, 0f, 0f)
    }
}

private fun fitOf(radii: Float, side: Float): Float = if (radii > side) side / radii else 1f

internal fun Outline.cornerRadiiOver(size: Size): CornerRadii? = when (this) {
    is Outline.Rectangle -> CornerRadii.Square.takeIf { rect == size.toRect() }
    is Outline.Rounded -> roundRect.cornerRadiiOver(size)
    is Outline.Generic -> null
}

internal fun RoundRect.cornerRadiiOver(size: Size): CornerRadii? {
    val fillsSize = left == 0f && top == 0f && width == size.width && height == size.height
    val corners = listOf(topLeftCornerRadius, topRightCornerRadius, bottomRightCornerRadius, bottomLeftCornerRadius)
    if (!fillsSize || !corners.all { it.isCircular }) return null

    return CornerRadii(corners[0].x, corners[1].x, corners[2].x, corners[3].x)
}

private val CornerRadius.isCircular: Boolean get() = x == y
