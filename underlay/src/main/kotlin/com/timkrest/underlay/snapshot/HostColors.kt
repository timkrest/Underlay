// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.snapshot

import android.graphics.ColorFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter

internal const val UNCHANGED_SATURATION = 1f

internal data class HostColors(val saturation: Float = UNCHANGED_SATURATION, val colorFilter: ColorFilter? = null) {

    fun filtersInOrder(): List<ColorFilter> = listOfNotNull(saturationFilterOrNull(), colorFilter)

    private fun saturationFilterOrNull(): ColorFilter? {
        if (saturation == UNCHANGED_SATURATION) return null

        return ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(saturation) })
    }
}

internal fun requireSaturation(saturation: Float): Float {
    require(saturation.isFinite() && saturation >= 0f) { "saturation must be finite and not negative, got $saturation" }
    return saturation
}
