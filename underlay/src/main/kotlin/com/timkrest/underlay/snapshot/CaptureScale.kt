// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Rect

internal object CaptureScale {

    const val DOWNSCALE = 4

    fun snapshotFloor(hostPixels: Int): Int = hostPixels.floorDiv(DOWNSCALE)

    fun snapshotCeil(hostPixels: Int): Int = -(-hostPixels).floorDiv(DOWNSCALE)

    fun snapshotRegion(hostArea: Rect): Rect = Rect(
        snapshotFloor(hostArea.left),
        snapshotFloor(hostArea.top),
        snapshotCeil(hostArea.right),
        snapshotCeil(hostArea.bottom),
    )

    fun snapshotSigma(hostSigma: Float): Float = hostSigma / DOWNSCALE
}
