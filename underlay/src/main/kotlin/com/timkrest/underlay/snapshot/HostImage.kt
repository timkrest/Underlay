// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Canvas
import android.graphics.Rect

internal interface HostImage {

    fun draw(canvas: Canvas, area: Rect, colors: HostColors, alpha: Int)
}

internal interface GpuHostImage : HostImage {

    fun drawForTheEdge(canvas: Canvas, area: Rect, colors: HostColors, edgeSigma: Float)
}
