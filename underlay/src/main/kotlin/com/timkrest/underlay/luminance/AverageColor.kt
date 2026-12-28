// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.luminance

import android.graphics.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red
import com.timkrest.underlay.blur.OPAQUE
import com.timkrest.underlay.snapshot.CaptureScale

internal fun ImageBitmap.averageColorUnder(areaInHost: Rect): Color? {
    val region = Rect(
        CaptureScale.snapshotFloor(areaInHost.left),
        CaptureScale.snapshotFloor(areaInHost.top),
        CaptureScale.snapshotCeil(areaInHost.right),
        CaptureScale.snapshotCeil(areaInHost.bottom),
    )
    if (!region.intersect(0, 0, width, height)) return null

    val pixels = IntArray(region.width() * region.height())
    readPixels(pixels, region.left, region.top, region.width(), region.height())
    return averageColorOf(pixels)
}

internal fun averageColorOf(pixels: IntArray): Color {
    var red = 0L
    var green = 0L
    var blue = 0L
    for (pixel in pixels) {
        red += pixel.red
        green += pixel.green
        blue += pixel.blue
    }
    val full = pixels.size * OPAQUE.toFloat()
    return Color(red / full, green / full, blue / full)
}
