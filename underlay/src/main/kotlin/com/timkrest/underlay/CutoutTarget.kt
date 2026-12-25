// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.view.View
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.node.requireDensity
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.requireLayoutDirection
import androidx.compose.ui.node.requireView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import com.timkrest.underlay.window.mapped
import com.timkrest.underlay.window.matrixToScreen
import com.timkrest.underlay.window.visibleBoundsOnScreen

internal fun interface CutoutTarget {
    fun placementOnScreen(shape: Shape): CutoutPlacement?
}

internal class ViewCutoutTarget(private val view: View) : CutoutTarget {

    override fun placementOnScreen(shape: Shape): CutoutPlacement? {
        val visible = view.visibleBoundsOnScreen() ?: return null
        val density = Density(view.resources.displayMetrics.density)
        val isRtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val layoutDirection = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

        val size = Size(view.width.toFloat(), view.height.toFloat())

        return CutoutPlacement.orNull(shape, size, view.matrixToScreen(), visible, density, layoutDirection)
    }
}

internal class ComposeCutoutTarget(private var cutout: UnderlayCutout) :
    Modifier.Node(),
    LayoutAwareModifierNode,
    UnplacedAwareModifierNode,
    CutoutTarget {

    override val shouldAutoInvalidate: Boolean get() = false

    fun moveTo(cutout: UnderlayCutout) {
        val isPlaced = this.cutout.remove(this)
        this.cutout = cutout
        if (isPlaced) cutout.add(this)
    }

    override fun onPlaced(coordinates: LayoutCoordinates) = cutout.add(this)

    override fun onUnplaced() {
        cutout.remove(this)
    }

    override fun onDetach() {
        cutout.remove(this)
    }

    override fun placementOnScreen(shape: Shape): CutoutPlacement? {
        val view = requireView()
        val visibleView = view.visibleBoundsOnScreen() ?: return null
        val coordinates = requireLayoutCoordinates()
        val unclippedPart = coordinates.findRootCoordinates().localBoundingBoxOf(coordinates, clipBounds = true)
        val visible = view.matrixToScreen().mapped(unclippedPart).intersect(visibleView)

        return CutoutPlacement.orNull(
            shape,
            coordinates.size.toSize(),
            coordinates.matrixToScreen(view),
            visible,
            requireDensity(),
            requireLayoutDirection(),
        )
    }
}
