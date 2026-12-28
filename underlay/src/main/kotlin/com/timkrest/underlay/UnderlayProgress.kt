// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.edge.EdgeLook
import com.timkrest.underlay.snapshot.UNCHANGED_SATURATION
import kotlin.math.roundToInt

@JvmInline
internal value class UnderlayProgress private constructor(val fraction: Float) {

    fun radiusOf(full: BlurRadius): BlurRadius = full * fraction

    fun alphaOf(alpha: Int): Int = (alpha * fraction).roundToInt()

    fun saturationOf(full: Float): Float = UNCHANGED_SATURATION + (full - UNCHANGED_SATURATION) * fraction

    fun edgeOf(full: EdgeLook): EdgeLook =
        full.copy(refractionPx = full.refractionPx * fraction, blurRadius = full.blurRadius * fraction)

    fun snapshotOpacity(full: BlurRadius): Float = (fraction * full.timesHidingTheDownscale.coerceAtLeast(1f)).coerceAtMost(1f)

    companion object {

        val Complete = UnderlayProgress(1f)

        fun of(value: Float): UnderlayProgress = UnderlayProgress(if (value.isNaN()) 0f else value.coerceIn(0f, 1f))
    }
}
