// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Path
import android.graphics.Rect
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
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
import com.timkrest.underlay.edge.CornerRadii
import com.timkrest.underlay.edge.cornerRadiiOver
import androidx.compose.ui.graphics.Path as ComposePath

internal sealed interface UnderlayClip {

    val size: IntSize

    val bounds: Rect get() = Rect(0, 0, size.width, size.height)

    val corners: CornerRadii?

    data class Bounds(override val size: IntSize) : UnderlayClip {
        override val corners: CornerRadii get() = CornerRadii.Square
    }

    class Outlined(val path: Path, override val size: IntSize, private val outline: Outline) : UnderlayClip {

        override val corners: CornerRadii? = outline.cornerRadiiOver(size.toSize())

        val contour: Path by lazy(LazyThreadSafetyMode.NONE) { outline.toContour() }
    }
}

internal class UnderlayClipCache {

    private data class Inputs(val shape: Shape, val frame: ShapeFrame, val cutout: CutoutPlacement?)

    private var inputs: Inputs? = null
    private var clip: UnderlayClip = UnderlayClip.Bounds(IntSize.Zero)
    private var hasReadState = false

    fun clipFor(shape: Shape?, frame: ShapeFrame, cutout: CutoutPlacement?): UnderlayClip {
        if (shape == null && cutout == null) return UnderlayClip.Bounds(frame.size)

        val inputs = Inputs(shape ?: RectangleShape, frame, cutout)
        if (inputs == this.inputs && !hasReadState) return clip

        this.inputs = inputs
        hasReadState = false
        return Snapshot.observe(readObserver = { hasReadState = true }) { inputs.toClip() }.also { clip = it }
    }

    private fun Inputs.toClip(): UnderlayClip {
        val outline = frame.outlineOf(shape)
        val path = outline.toPath()
        if (cutout != null) path.op(cutout.toPath(), Path.Op.DIFFERENCE)

        return UnderlayClip.Outlined(path, frame.size, outline)
    }
}

internal data class RoundedRectangle(val cornerRadiusPx: Float) : Shape {

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(size.toRect(), CornerRadius(cornerRadiusPx)))
}

private fun CutoutPlacement.toPath(): Path {
    val path = frame.outlineOf(shape).toPath()
    path.transform(matrix)
    if (clipCorners != null) path.op(clipCorners.toPolygon(), Path.Op.INTERSECT)

    return path
}

private fun List<Offset>.toPolygon(): Path = Path().also { polygon ->
    first().let { (x, y) -> polygon.moveTo(x, y) }
    for ((x, y) in drop(1)) polygon.lineTo(x, y)
    polygon.close()
}

private fun Outline.toContour(): Path {
    val path = toPath()
    if (this !is Outline.Generic) return path

    val aroundTheFill = Path()
    return if (aroundTheFill.op(path, path, Path.Op.UNION)) aroundTheFill else path
}

private fun Outline.toPath(): Path = when (this) {
    is Outline.Generic -> Path(path.asAndroidPath())
    is Outline.Rectangle, is Outline.Rounded -> ComposePath().also { it.addOutline(this) }.asAndroidPath()
}
