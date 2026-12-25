// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Path
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.Path as ComposePath

internal class UnderlayClip(val path: Path, val size: IntSize, val uniformCornerRadiusPx: Float?)

internal class UnderlayClipCache {

    private data class Inputs(
        val shape: Shape,
        val size: IntSize,
        val density: Density,
        val layoutDirection: LayoutDirection,
        val cutout: CutoutPlacement?,
    )

    private var inputs: Inputs? = null
    private var clip: UnderlayClip? = null
    private var hasReadState = false

    fun clipFor(
        shape: Shape?,
        size: IntSize,
        density: Density,
        layoutDirection: LayoutDirection,
        cutout: CutoutPlacement?,
    ): UnderlayClip? {
        if (shape == null && cutout == null) return null

        val inputs = Inputs(shape ?: RectangleShape, size, density, layoutDirection, cutout)
        if (inputs == this.inputs && !hasReadState) return clip

        this.inputs = inputs
        hasReadState = false
        return Snapshot.observe(readObserver = { hasReadState = true }) { inputs.toClip() }.also { clip = it }
    }

    private fun Inputs.toClip(): UnderlayClip {
        val outline = shape.createOutline(size.toSize(), layoutDirection, density)
        val path = outline.toPath()
        if (cutout != null) path.op(cutout.toPath(), Path.Op.DIFFERENCE)

        return UnderlayClip(path, size, outline.uniformCornerRadiusOver(size.toSize()))
    }
}

internal data class RoundedRectangle(val cornerRadiusPx: Float) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(size.toRect(), CornerRadius(cornerRadiusPx)))
}

private fun CutoutPlacement.toPath(): Path {
    val path = shape.createOutline(bounds.size, layoutDirection, density).toPath()
    path.offset(bounds.left, bounds.top)
    if (visible != bounds) path.op(Outline.Rectangle(visible).toPath(), Path.Op.INTERSECT)

    return path
}

private fun Outline.toPath(): Path = when (this) {
    is Outline.Generic -> Path(path.asAndroidPath())
    is Outline.Rectangle, is Outline.Rounded -> ComposePath().also { it.addOutline(this) }.asAndroidPath()
}

internal fun Outline.uniformCornerRadiusOver(size: Size): Float? = when (this) {
    is Outline.Rectangle -> 0f.takeIf { rect == size.toRect() }
    is Outline.Rounded -> roundRect.uniformCornerRadiusOver(size)
    is Outline.Generic -> null
}

internal fun RoundRect.uniformCornerRadiusOver(size: Size): Float? {
    val fillsSize = left == 0f && top == 0f && width == size.width && height == size.height
    if (!fillsSize || !isSimple) return null

    return topLeftCornerRadius.x
}
