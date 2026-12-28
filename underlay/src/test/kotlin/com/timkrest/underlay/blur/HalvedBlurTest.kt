// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import org.junit.Test
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HalvedBlurTest {

    @Test
    fun `from the threshold on halving looks as close to a gaussian as blurring every pixel`() {
        for (sigma in listOf(HALVING_FROM_SIGMA, 5f, 7f, 14.5f)) {
            val everyPixel = errorAwayFromTheEdge(sigma, ::blurredOnScreen)
            val halved = errorAwayFromTheEdge(sigma, ::halvedAndBlurredOnScreen)

            assertTrue(halved <= everyPixel + 0.4, "sigma $sigma: $halved levels halved, $everyPixel on every pixel")
        }
    }

    @Test
    fun `halving stays within two levels of a gaussian with the edge counted in`() {
        for (sigma in listOf(HALVING_FROM_SIGMA, 5f, 7f, 14.5f, 29f)) {
            val halved = errorOnScreen(sigma, margin = 0, ::halvedAndBlurredOnScreen)

            assertTrue(halved <= 2.0, "sigma $sigma: $halved levels")
        }
    }

    @Test
    fun `well below the threshold halving would show`() {
        val sigma = HALVING_FROM_SIGMA * 0.7f

        val everyPixel = errorAwayFromTheEdge(sigma, ::blurredOnScreen)
        val halved = errorAwayFromTheEdge(sigma, ::halvedAndBlurredOnScreen)

        assertTrue(halved >= everyPixel * 2, "$halved levels halved, $everyPixel on every pixel")
    }

    @Test
    fun `pixels are halved until the rest of the blur is below the threshold`() {
        assertEquals(HalvedSigma(halvings = 0, sigma = 3.9f), HalvedSigma.of(3.9f))
        assertEquals(HalvedSigma(halvings = 1, sigma = sigmaOnHalvedPixels(5f)), HalvedSigma.of(5f))
        assertEquals(HalvedSigma(halvings = 2, sigma = sigmaOnHalvedPixels(sigmaOnHalvedPixels(14.5f))), HalvedSigma.of(14.5f))
    }

    @Test
    fun `the strength does not change where halving starts`() {
        val everyPixel = spreadOnScreen { edge -> magnified(gaussian(edge, HALVING_FROM_SIGMA), HOST_PER_SNAPSHOT) }
        val halved = spreadOnScreen { edge ->
            val pairs = DoubleArray(edge.size / 2) { (edge[2 * it] + edge[2 * it + 1]) / 2 }
            magnified(gaussian(pairs, sigmaOnHalvedPixels(HALVING_FROM_SIGMA)), 2 * HOST_PER_SNAPSHOT)
        }

        assertEquals(1.0, halved / everyPixel, 0.001)
    }

    private companion object {
        const val SIZE = 128
        const val HOST_PER_SNAPSHOT = 4

        val CAPTURES = List(4) { seed ->
            val random = Random(seed)
            val image = IntArray(SIZE * SIZE) { 235 }
            repeat(14) {
                val left = random.nextInt(SIZE)
                val top = random.nextInt(SIZE)
                val right = minOf(SIZE, left + random.nextInt(8, 68))
                val bottom = minOf(SIZE, top + random.nextInt(4, 34))
                val level = random.nextInt(256)
                for (y in top until bottom) image.fill(level, y * SIZE + left, y * SIZE + right)
            }
            for (y in 3 until SIZE step 7) {
                for (x in 4 until SIZE - 20) if (random.nextBoolean()) image[y * SIZE + x] = 20
            }
            image
        }

        fun errorAwayFromTheEdge(sigma: Float, blur: (IntArray, Float) -> DoubleArray): Double =
            errorOnScreen(sigma, margin = ceil(3 * sigma * HOST_PER_SNAPSHOT).toInt(), blur)

        fun errorOnScreen(sigma: Float, margin: Int, blur: (IntArray, Float) -> DoubleArray): Double {
            val sizeOnScreen = SIZE * HOST_PER_SNAPSHOT
            val compared = margin until sizeOnScreen - margin
            val errors = CAPTURES.flatMap { capture ->
                val gaussian = onBothAxes(capture.toLevels(), SIZE) { magnified(gaussian(it, sigma), HOST_PER_SNAPSHOT) }
                val shown = blur(capture, sigma)
                compared.flatMap { y -> compared.map { x -> shown[y * sizeOnScreen + x] - gaussian[y * sizeOnScreen + x] } }
            }
            return sqrt(errors.sumOf { it * it } / errors.size)
        }

        fun blurredOnScreen(capture: IntArray, sigma: Float): DoubleArray {
            val pixels = capture.copyOf().also { blurPixels(it, SIZE, SIZE, sigma) }
            return onBothAxes(pixels.toLevels(), SIZE) { magnified(it, HOST_PER_SNAPSHOT) }
        }

        fun halvedAndBlurredOnScreen(capture: IntArray, sigma: Float): DoubleArray {
            val size = SIZE / 2
            val pixels = IntArray(size * size) { index ->
                val corner = index / size * 2 * SIZE + index % size * 2
                (capture[corner] + capture[corner + 1] + capture[corner + SIZE] + capture[corner + SIZE + 1] + 2) / 4
            }
            blurPixels(pixels, size, size, sigmaOnHalvedPixels(sigma))
            return onBothAxes(pixels.toLevels(), size) { magnified(it, 2 * HOST_PER_SNAPSHOT) }
        }

        fun spreadOnScreen(show: (DoubleArray) -> DoubleArray): Double {
            val variances = listOf(SIZE / 2, SIZE / 2 + 1).map { edgeAt ->
                val shown = show(DoubleArray(SIZE) { if (it < edgeAt) 0.0 else 1.0 })
                (1 until shown.size).sumOf { index ->
                    val distance = index - edgeAt * HOST_PER_SNAPSHOT
                    (shown[index] - shown[index - 1]) * distance * distance
                }
            }
            return sqrt(variances.average())
        }

        fun onBothAxes(image: DoubleArray, width: Int, transform: (DoubleArray) -> DoubleArray): DoubleArray =
            rowsIntoColumns(rowsIntoColumns(image, width, transform), width, transform)

        fun rowsIntoColumns(image: DoubleArray, width: Int, transform: (DoubleArray) -> DoubleArray): DoubleArray {
            val rows = List(image.size / width) { transform(image.copyOfRange(it * width, (it + 1) * width)) }
            return DoubleArray(rows.size * rows.first().size) { rows[it % rows.size][it / rows.size] }
        }

        fun gaussian(line: DoubleArray, sigma: Float): DoubleArray {
            val reach = ceil(5 * sigma).toInt()
            val weights = DoubleArray(2 * reach + 1) { exp(-(it - reach) * (it - reach) / (2.0 * sigma * sigma)) }
            val total = weights.sum()
            return DoubleArray(line.size) { center ->
                weights.indices.sumOf { weights[it] * line[(center + it - reach).coerceIn(line.indices)] } / total
            }
        }

        fun magnified(line: DoubleArray, times: Int): DoubleArray = DoubleArray(line.size * times) { index ->
            val position = (index + 0.5) / times - 0.5
            val left = floor(position).toInt()
            val share = position - left
            line[left.coerceIn(line.indices)] * (1 - share) + line[(left + 1).coerceIn(line.indices)] * share
        }

        fun IntArray.toLevels(): DoubleArray = DoubleArray(size) { (this[it] and 0xFF).toDouble() }
    }
}
