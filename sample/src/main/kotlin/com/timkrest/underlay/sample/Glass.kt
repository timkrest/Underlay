// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
internal data class Glass(val tint: Color, val border: Color, val text: Color, val secondaryText: Color)

internal val DarkGlass = Glass(
    tint = Color.Black.copy(alpha = 0.32f),
    border = Color.White.copy(alpha = 0.18f),
    text = Color.White,
    secondaryText = Color.White.copy(alpha = 0.76f),
)

internal val LightGlass = Glass(
    tint = Color.White.copy(alpha = 0.55f),
    border = Color.White.copy(alpha = 0.4f),
    text = Color(0xFF101318),
    secondaryText = Color(0xFF101318).copy(alpha = 0.7f),
)

private const val DARK_TEXT_READS_BETTER_ABOVE = 0.18f

internal fun Glass.readableOver(luminance: Float?): Glass {
    if (luminance == null) return this

    val readable = if (luminance > DARK_TEXT_READS_BETTER_ABOVE) LightGlass else DarkGlass
    return copy(text = readable.text, secondaryText = readable.secondaryText)
}

internal val LocalGlass = staticCompositionLocalOf { DarkGlass }
