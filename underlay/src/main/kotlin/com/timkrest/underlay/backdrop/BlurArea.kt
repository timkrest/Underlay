// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.backdrop

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

internal sealed interface BlurArea {

    data object BehindWindow : BlurArea

    data class UnderWindow(val cornerRadiusPx: Float) : BlurArea

    data object SnapshotOnly : BlurArea

    companion object {

        fun underShape(uniformCornerRadiusPx: Float?, boundsInWindow: IntRect, windowSize: IntSize): BlurArea {
            val isLaidOut = windowSize.width > 0 && windowSize.height > 0
            val coversWindow = boundsInWindow.topLeft == IntOffset.Zero && boundsInWindow.size == windowSize
            if (!isLaidOut || !coversWindow || uniformCornerRadiusPx == null) return SnapshotOnly

            return UnderWindow(uniformCornerRadiusPx)
        }
    }
}
