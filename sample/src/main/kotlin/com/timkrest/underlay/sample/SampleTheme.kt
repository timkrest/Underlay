// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import android.view.Window
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9FD0FF),
    onPrimary = Color(0xFF00325A),
    surface = DarkGlass.fallback,
    onSurface = Color(0xFFE2E6EC),
    onSurfaceVariant = Color(0xFFAFB7C2),
    background = Color(0xFF0B0E12),
    onBackground = Color(0xFFE2E6EC),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF1B5E9E),
    onPrimary = Color.White,
    surface = LightGlass.fallback,
    onSurface = Color(0xFF101318),
    onSurfaceVariant = Color(0xFF4A5361),
    background = Color.White,
    onBackground = Color(0xFF101318),
)

@Composable
internal fun SampleTheme(isLight: Boolean = false, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isLight) LightColors else DarkColors) {
        CompositionLocalProvider(LocalGlass provides if (isLight) LightGlass else DarkGlass, content = content)
    }
}

internal fun Window.showSystemBarIconsOver(isLight: Boolean) {
    WindowCompat.getInsetsController(this, decorView).apply {
        isAppearanceLightStatusBars = isLight
        isAppearanceLightNavigationBars = isLight
    }
}
