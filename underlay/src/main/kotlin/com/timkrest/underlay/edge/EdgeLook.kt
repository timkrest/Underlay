// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.edge

import androidx.compose.ui.unit.IntSize
import com.timkrest.underlay.backdrop.BlurRadius

internal data class EdgeLook(val widthPx: Float, val refractionPx: Float, val blurRadius: BlurRadius, val dispersion: Float)

internal class RoundedEdge(val size: IntSize, val corners: CornerRadii, val look: EdgeLook)

internal fun edgeLookOrNull(widthPx: Float, refractionPx: Float, blurRadiusPx: Float, dispersion: Float): EdgeLook? =
    if (widthPx > 0f) EdgeLook(widthPx, refractionPx, BlurRadius.ofPx(blurRadiusPx), dispersion) else null
