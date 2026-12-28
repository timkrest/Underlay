// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.Matrix
import android.graphics.RectF
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toAndroidRectF
import androidx.compose.ui.graphics.toComposeRect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntOffset
import android.graphics.Rect as AndroidRect

private const val SPAN = 1024f

internal fun View.topLeftOnScreen(): IntOffset = IntArray(2).also(::getLocationOnScreen).let { (x, y) -> IntOffset(x, y) }

private fun View.windowTopLeftOnScreen(): IntOffset = topLeftOnScreen() - topLeftInWindow()

private fun View.topLeftInWindow(): IntOffset = IntArray(2).also(::getLocationInWindow).let { (x, y) -> IntOffset(x, y) }

internal fun Matrix.fromScreenTo(windowRoot: View): Matrix = apply {
    val (left, top) = windowRoot.windowTopLeftOnScreen()
    postTranslate(-left.toFloat(), -top.toFloat())
}

internal fun View.matrixToScreen(): Matrix {
    val matrix = Matrix()
    generateSequence(this) { it.parent as? View }.forEach { matrix.postConcat(it.matrix) }

    val mappedTopLeft = FloatArray(2).also(matrix::mapPoints)
    val (left, top) = topLeftOnScreen()
    matrix.postTranslate(left - mappedTopLeft[0], top - mappedTopLeft[1])
    return matrix
}

internal fun LayoutCoordinates.matrixToScreen(owner: View): Matrix {
    val corners = listOf(Offset.Zero, Offset(SPAN, 0f), Offset(0f, SPAN))
    val matrix = Matrix()
    matrix.setPolyToPoly(corners.toPoints(), 0, corners.map(::localToRoot).toPoints(), 0, corners.size)
    matrix.postConcat(owner.matrixToScreen())
    return matrix
}

internal fun View.visibleBoundsOnScreen(): Rect? {
    val visibleInRootView = AndroidRect()
    if (!isShown || !getGlobalVisibleRect(visibleInRootView)) return null

    val leftByParents = rootView.matrixToScreen().mapped(visibleInRootView.toComposeRect())
    val ownClip = clipBounds ?: return leftByParents
    return leftByParents.intersect(matrixToScreen().mapped(ownClip.toComposeRect()))
}

internal fun Matrix.mapped(rect: Rect): Rect {
    val mapped = RectF(rect.left, rect.top, rect.right, rect.bottom).also(::mapRect)
    return Rect(mapped.left, mapped.top, mapped.right, mapped.bottom)
}

internal fun Matrix.mapped(points: List<Offset>): List<Offset> =
    points.toPoints().also(::mapPoints).asList().chunked(2) { (x, y) -> Offset(x, y) }

internal fun Matrix.mappedOut(area: AndroidRect): AndroidRect =
    AndroidRect().also { mapped(area.toComposeRect()).toAndroidRectF().roundOut(it) }

internal fun Matrix.inverseOrNull(): Matrix? = Matrix().takeIf(::invert)

private fun List<Offset>.toPoints(): FloatArray = flatMap { listOf(it.x, it.y) }.toFloatArray()
