// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.annotation.ColorInt
import com.timkrest.underlay.border.BorderLook
import com.timkrest.underlay.edge.EdgeLook
import com.timkrest.underlay.snapshot.UNCHANGED_SATURATION

internal data class UnderlayLook(
    @get:ColorInt val tint: Int,
    @get:ColorInt val fallback: Int,
    val noise: Float = 0f,
    val saturation: Float = UNCHANGED_SATURATION,
    val edge: EdgeLook? = null,
    val border: BorderLook? = null,
    val progress: UnderlayProgress = UnderlayProgress.Complete,
)
