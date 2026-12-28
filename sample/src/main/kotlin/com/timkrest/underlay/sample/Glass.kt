// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
internal data class Glass(
    val isLight: Boolean,
    val tint: Color,
    val windowTint: Color,
    val cardInWindow: Color,
    val fallback: Color,
    val ink: Color,
    val onInk: Color,
) {
    val secondaryInk: Color get() = ink.copy(alpha = 0.8f)
    val disabledInk: Color get() = ink.copy(alpha = 0.4f)
    val control: Color get() = ink.copy(alpha = 0.12f)
    val disabledControl: Color get() = ink.copy(alpha = 0.05f)
    val border: Color get() = ink.copy(alpha = 0.16f)
}

private val NIGHT = Color(0xFF101318)

internal val DarkGlass = Glass(
    isLight = false,
    tint = Color.Black.copy(alpha = 0.45f),
    windowTint = Color.Black.copy(alpha = 0.45f),
    cardInWindow = Color.White.copy(alpha = 0.08f),
    fallback = Color(0xFF12161C),
    ink = Color.White,
    onInk = NIGHT,
)

internal val LightGlass = Glass(
    isLight = true,
    tint = Color(0xFFE4E9F2).copy(alpha = 0.72f),
    windowTint = NIGHT.copy(alpha = 0.22f),
    cardInWindow = Color.White.copy(alpha = 0.72f),
    fallback = Color(0xFFEFF2F7),
    ink = NIGHT,
    onInk = Color.White,
)

internal val LocalGlass = staticCompositionLocalOf { DarkGlass }

private const val DARK_INK_READS_BETTER_ABOVE = 0.18f

@Composable
internal fun ReadableGlass(luminance: Float?, content: @Composable () -> Unit) {
    val glass = LocalGlass.current
    val readable = when {
        luminance == null -> glass
        luminance > DARK_INK_READS_BETTER_ABOVE -> LightGlass
        else -> DarkGlass
    }
    val ink by animateColorAsState(readable.ink, label = "ink")
    val onInk by animateColorAsState(readable.onInk, label = "onInk")

    CompositionLocalProvider(LocalGlass provides glass.copy(ink = ink, onInk = onInk), content = content)
}
