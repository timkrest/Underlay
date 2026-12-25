// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.annotation.ColorInt

internal data class UnderlayLook(
    @get:ColorInt val tint: Int,
    @get:ColorInt val fallback: Int,
    val noise: Float = 0f,
    val progress: UnderlayProgress = UnderlayProgress.Complete,
)
