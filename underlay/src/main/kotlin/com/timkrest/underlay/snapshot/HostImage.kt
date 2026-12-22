// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Path
import android.graphics.Rect
import androidx.compose.ui.unit.IntOffset

internal interface HostImage {

    fun draw(canvas: Canvas, area: Rect, clip: Path?, originInHost: IntOffset, colorFilter: ColorFilter?, alpha: Int)
}
