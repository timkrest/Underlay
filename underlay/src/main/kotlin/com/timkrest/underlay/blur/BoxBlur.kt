// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

internal const val STRONGEST_SIGMA = 64f

internal const val HALVING_FROM_SIGMA = 4f

private const val BOXES_IN_A_ROW = 3
private const val VARIANCE_ADDED_BY_HALVING = 0.75f

internal fun sigmaOnHalvedPixels(sigma: Float): Float = sqrt(sigma * sigma - VARIANCE_ADDED_BY_HALVING) / 2

internal data class HalvedSigma(val halvings: Int, val sigma: Float) {

    companion object {

        tailrec fun of(sigma: Float, halvings: Int = 0): HalvedSigma =
            if (sigma < HALVING_FROM_SIGMA) HalvedSigma(halvings, sigma) else of(sigmaOnHalvedPixels(sigma), halvings + 1)
    }
}

internal fun blurPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    sigma: Float,
    scratch: IntArray = IntArray(pixels.size),
    betweenAxes: () -> Unit = {},
) {
    require(pixels.size == width * height) { "pixels.size=${pixels.size} does not match ${width}x$height" }
    require(scratch.size >= pixels.size) { "scratch.size=${scratch.size} cannot hold ${pixels.size} pixels" }

    val lineBlur = LineBlur(FractionalBox(sigma.coerceIn(0f, STRONGEST_SIGMA)), longestLine = maxOf(width, height))
    lineBlur.blurRowsIntoColumns(pixels, scratch, width, height)
    betweenAxes()
    lineBlur.blurRowsIntoColumns(scratch, pixels, height, width)
}

internal class FractionalBox(sigma: Float) {

    val radius: Int
    val innerWeight: Long
    val edgeWeight: Long

    val reach: Int get() = radius + 1

    init {
        val variance = sigma.toDouble().pow(2) / BOXES_IN_A_ROW
        radius = floor((sqrt(12 * variance + 1) - 1) / 2).toInt()

        val varianceWithoutEdges = radius * (radius + 1) / 3.0
        val edgesShare = (variance - varianceWithoutEdges) / (reach * reach - varianceWithoutEdges)
        val innerPixels = 2 * radius + 1

        innerWeight = nearestEven((1 - edgesShare) * WHOLE_WEIGHT / innerPixels).coerceAtMost(evenAtMost(WHOLE_WEIGHT / innerPixels))
        edgeWeight = (WHOLE_WEIGHT - innerPixels * innerWeight) / 2
    }

    private fun nearestEven(value: Double): Long = (value / 2).roundToLong() * 2

    private fun evenAtMost(value: Long): Long = value / 2 * 2
}

private class LineBlur(private val box: FractionalBox, longestLine: Int) {

    private val padding = BOXES_IN_A_ROW * box.reach
    private val firstAndThird = PaddedLine(longestLine + 2 * padding)
    private val secondAndFourth = PaddedLine(longestLine + 2 * padding)

    fun blurRowsIntoColumns(source: IntArray, target: IntArray, width: Int, height: Int) {
        for (row in 0 until height) {
            load(source, start = row * width, width)
            firstAndThird.blur(width)
            secondAndFourth.blur(width)
            store(target, start = row, step = height, width)
        }
    }

    private fun load(source: IntArray, start: Int, width: Int) {
        val firstAndThirdPairs = firstAndThird.pairs
        val secondAndFourthPairs = secondAndFourth.pairs
        for (column in 0 until width) {
            val pixel = source[start + column]
            firstAndThirdPairs[padding + column] = firstAndThirdChannels(pixel)
            secondAndFourthPairs[padding + column] = secondAndFourthChannels(pixel)
        }
    }

    private fun store(target: IntArray, start: Int, step: Int, width: Int) {
        val firstAndThirdPairs = firstAndThird.pairs
        val secondAndFourthPairs = secondAndFourth.pairs
        for (column in 0 until width) {
            target[start + column * step] = pixelOf(firstAndThirdPairs[padding + column], secondAndFourthPairs[padding + column])
        }
    }

    private inner class PaddedLine(size: Int) {

        var pairs = LongArray(size)
            private set
        private var averaged = LongArray(size)

        fun blur(width: Int) {
            val end = padding + width
            pairs.fill(pairs[padding], 0, padding)
            pairs.fill(pairs[end - 1], end, end + padding)

            for (paddingStillNeeded in padding - box.reach downTo 0 step box.reach) {
                average(pairs, averaged, from = padding - paddingStillNeeded, until = end + paddingStillNeeded)
                averaged = pairs.also { pairs = averaged }
            }
        }
    }

    private fun average(source: LongArray, target: LongArray, from: Int, until: Int) {
        val radius = box.radius
        val innerWeight = box.innerWeight
        val edgeWeight = box.edgeWeight

        var inner = 0L
        for (index in from - radius..from + radius) inner += source[index]
        var before = source[from - radius - 1]

        for (index in from until until) {
            val after = source[index + radius + 1]
            target[index] = weightedAverage(inner, innerWeight, before + after, edgeWeight)
            before = source[index - radius]
            inner += after - before
        }
    }
}
