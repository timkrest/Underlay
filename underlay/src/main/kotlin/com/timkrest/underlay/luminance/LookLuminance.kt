// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.luminance

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.timkrest.underlay.UnderlayLook
import com.timkrest.underlay.UnderlaySource

private const val RED_IN_GRAY = 0.213f
private const val GREEN_IN_GRAY = 0.715f
private const val BLUE_IN_GRAY = 0.072f
private const val AVERAGE_GRAIN = 0.5f

internal fun UnderlayLook.luminanceOver(source: UnderlaySource, host: Color?): Float? {
    val backdrop = when (source) {
        UnderlaySource.SystemBlur -> host
        UnderlaySource.Snapshot -> host?.saturated(saturation)
        UnderlaySource.Pending -> null
        UnderlaySource.Fallback -> return Color(fallback).grained(noise).luminance()
    }
    return backdrop?.let { Color(tint).compositeOver(it.grained(noise)).luminance() }
}

private fun Color.grained(noise: Float): Color =
    Color(AVERAGE_GRAIN, AVERAGE_GRAIN, AVERAGE_GRAIN, noise).compositeOver(this)

private fun Color.saturated(saturation: Float): Color {
    val gray = red * RED_IN_GRAY + green * GREEN_IN_GRAY + blue * BLUE_IN_GRAY
    fun away(channel: Float) = (gray + (channel - gray) * saturation).coerceIn(0f, 1f)

    return Color(away(red), away(green), away(blue))
}
