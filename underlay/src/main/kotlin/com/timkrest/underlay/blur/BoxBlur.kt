// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import androidx.core.graphics.alpha
import androidx.core.graphics.blue
import androidx.core.graphics.green
import androidx.core.graphics.red
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sqrt

private const val BLUR_PASSES = 3
private const val BOX_VARIANCE_DIVISOR = 12f

internal fun boxBlurRadiusForSigma(sigma: Float): Int {
    if (sigma <= 0f) return 0

    val window = sqrt(BOX_VARIANCE_DIVISOR * sigma * sigma / BLUR_PASSES + 1f)
    val narrower = floor((window - 1f) / 2f).toInt().coerceAtLeast(0)
    val wider = narrower + 1

    return if (abs(sigmaOfRadius(narrower) - sigma) <= abs(sigmaOfRadius(wider) - sigma)) narrower else wider
}

private fun sigmaOfRadius(radius: Int): Float {
    val window = 2f * radius + 1f
    return sqrt((window * window - 1f) * BLUR_PASSES / BOX_VARIANCE_DIVISOR)
}

internal fun blurPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    scratch: IntArray = IntArray(pixels.size),
    beforeEachPass: () -> Unit = {},
) {
    require(pixels.size == width * height) { "pixels.size=${pixels.size} does not match ${width}x$height" }
    require(scratch.size >= pixels.size) { "scratch.size=${scratch.size} cannot hold ${pixels.size} pixels" }

    val blurRadius = radius.coerceIn(0, maxOf(minOf(width, height) / 2, 0))
    if (blurRadius == 0) return

    val averageOfSum = averagesOfSums(boxSize = blurRadius * 2 + 1)
    premultiply(pixels)
    repeat(BLUR_PASSES) {
        beforeEachPass()
        blurRowsIntoColumns(pixels, scratch, width, height, blurRadius, averageOfSum)
        blurRowsIntoColumns(scratch, pixels, height, width, blurRadius, averageOfSum)
    }
    unpremultiply(pixels)
}

private fun averagesOfSums(boxSize: Int): IntArray = IntArray(OPAQUE * boxSize + 1) { sum -> (sum + boxSize / 2) / boxSize }

private fun blurRowsIntoColumns(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int, averageOfSum: IntArray) {
    for (row in 0 until height) {
        val start = row * width
        val first = source[start]
        val last = source[start + width - 1]

        var alpha = first.alpha * (radius + 1)
        var red = first.red * (radius + 1)
        var green = first.green * (radius + 1)
        var blue = first.blue * (radius + 1)
        for (column in 1..radius) {
            val pixel = source[start + column]
            alpha += pixel.alpha
            red += pixel.red
            green += pixel.green
            blue += pixel.blue
        }

        for (column in 0 until width) {
            target[column * height + row] = argb(averageOfSum[alpha], averageOfSum[red], averageOfSum[green], averageOfSum[blue])
            val entering = if (column + radius + 1 < width) source[start + column + radius + 1] else last
            val leaving = if (column >= radius) source[start + column - radius] else first
            alpha += entering.alpha - leaving.alpha
            red += entering.red - leaving.red
            green += entering.green - leaving.green
            blue += entering.blue - leaving.blue
        }
    }
}
