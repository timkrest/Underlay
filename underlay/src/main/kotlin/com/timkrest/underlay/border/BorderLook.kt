// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.border

internal data class BorderLook(val widthPx: Float, val brightening: Float)

internal fun borderLookOrNull(widthPx: Float, brightening: Float): BorderLook? =
    if (widthPx > 0f && brightening > 0f) BorderLook(widthPx, brightening) else null
