// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.window

import android.graphics.RectF
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toComposeRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.toOffset

internal fun View.topLeftOnScreen(): IntOffset = IntArray(2).also(::getLocationOnScreen).let { (x, y) -> IntOffset(x, y) }

internal fun View.windowTopLeftOnScreen(): IntOffset = topLeftOnScreen() - topLeftInWindow()

internal fun View.topLeftInWindow(): IntOffset = IntArray(2).also(::getLocationInWindow).let { (x, y) -> IntOffset(x, y) }

internal fun View.boundsOnScreen(): Rect = onScreen(Rect(0f, 0f, width.toFloat(), height.toFloat()))

internal fun View.visibleBoundsOnScreen(): Rect? {
    val visibleInRootView = android.graphics.Rect()
    if (!isShown || !getGlobalVisibleRect(visibleInRootView)) return null

    val leftByParents = visibleInRootView.toComposeRect().translate(rootView.topLeftOnScreen().toOffset())
    val ownClip = clipBounds ?: return leftByParents
    return leftByParents.intersect(onScreen(ownClip.toComposeRect()))
}

internal fun View.onScreen(area: Rect): Rect = inRootView(area).translate(rootView.topLeftOnScreen().toOffset())

private fun View.inRootView(area: Rect): Rect {
    val bounds = RectF(area.left, area.top, area.right, area.bottom)
    var view = this
    while (true) {
        val parent = view.parent as? View ?: break
        view.matrix.mapRect(bounds)
        bounds.offset((view.left - parent.scrollX).toFloat(), (view.top - parent.scrollY).toFloat())
        view = parent
    }
    return Rect(bounds.left, bounds.top, bounds.right, bounds.bottom)
}
