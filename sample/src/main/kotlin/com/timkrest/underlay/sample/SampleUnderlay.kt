// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.sample

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.UnderlayBorder
import com.timkrest.underlay.UnderlayCutout
import com.timkrest.underlay.UnderlayEdge
import com.timkrest.underlay.UnderlayState
import com.timkrest.underlay.blurredUnderlay

private const val GRAIN_NOISE = 0.06f
private const val VIVID_SATURATION = 1.8f
private val DISPERSING_EDGE = UnderlayEdge(dispersion = 0.4f)
private val BRIGHT_BORDER = UnderlayBorder(width = 1.5.dp, brightening = 0.4f)

internal val UnderlaySettings.noise: Float get() = if (LookToggle.Grain in this) GRAIN_NOISE else 0f

internal val UnderlaySettings.saturation: Float get() = if (LookToggle.Vivid in this) VIVID_SATURATION else 1f

internal val UnderlaySettings.edge: UnderlayEdge? get() = if (LookToggle.Edge in this) DISPERSING_EDGE else null

internal val UnderlaySettings.border: UnderlayBorder? get() = if (LookToggle.Border in this) BRIGHT_BORDER else null

internal fun Modifier.sampleUnderlay(
    settings: UnderlaySettings,
    glass: Glass,
    state: UnderlayState,
    onLuminanceChange: (Float) -> Unit,
    tint: Color = glass.tint,
    shape: Shape? = null,
    progress: (() -> Float)? = null,
    cutout: UnderlayCutout? = null,
): Modifier = blurredUnderlay(
    blurRadius = settings.blurRadius,
    tint = tint,
    fallback = glass.fallback,
    liveSnapshot = LookToggle.Live in settings,
    state = state,
    shape = shape,
    noise = settings.noise,
    saturation = settings.saturation,
    edge = settings.edge.takeIf { shape != null },
    border = settings.border.takeIf { shape != null },
    progress = progress,
    cutout = cutout,
    onLuminanceChange = onLuminanceChange,
)
