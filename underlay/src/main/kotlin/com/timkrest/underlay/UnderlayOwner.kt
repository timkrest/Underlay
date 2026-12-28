// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import android.graphics.Matrix

internal interface UnderlayOwner {

    val look: UnderlayLook

    val cutout: UnderlayCutout?

    fun shapeClip(): UnderlayClip

    fun matrixToScreen(): Matrix

    fun onSourceChange(source: UnderlaySource)

    fun onLuminanceChange(luminance: Float)

    fun redraw()
}
