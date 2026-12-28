// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.edge

import com.timkrest.underlay.backdrop.BlurRadius

internal data class EdgeLook(val widthPx: Float, val refractionPx: Float, val blurRadius: BlurRadius)

internal fun edgeLookOrNull(widthPx: Float, refractionPx: Float, blurRadiusPx: Float): EdgeLook? =
    if (widthPx > 0f) EdgeLook(widthPx, refractionPx, BlurRadius.ofPx(blurRadiusPx)) else null
