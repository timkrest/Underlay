// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BoxBlurTest {

    @Test
    fun `an edge spreads by the requested sigma`() {
        for (hostRadius in 3..200) {
            val sigma = snapshotSigmaOf(hostRadius)

            assertEquals(1f, spreadOfAnEdge(sigma) / sigma, 0.015f, "radius $hostRadius, sigma $sigma")
        }
    }

    @Test
    fun `without a sigma nothing changes`() {
        val image = randomImage(width = 13, height = 7)

        assertContentEquals(image, blurred(image, width = 13, height = 7, sigma = 0f))
    }

    @Test
    fun `a tiny growth of sigma never makes a visible jump`() {
        val width = 160
        val height = 40
        val edge = IntArray(width * height) { if (it % width < width / 2) BLACK else WHITE }
        var previous = blurred(edge, width, height, sigma = 0.5f)

        for (step in 1..1_500) {
            val sigma = 0.5f + step * 0.01f
            val next = blurred(edge, width, height, sigma)

            val jump = next.indices.maxOf { abs(firstChannel(next[it]) - firstChannel(previous[it])) }
            assertTrue(jump <= 2, "$jump levels at sigma $sigma")
            previous = next
        }
    }

    @Test
    fun `a uniform image stays the same at every sigma`() {
        for (color in listOf(WHITE, BLACK, 0, 0x01010101, 0x0A040000, 0xFF1E3C5A.toInt())) {
            val image = IntArray(9 * 5) { color }

            for (step in 0..700) {
                val sigma = step * 0.1f
                assertContentEquals(image, blurred(image, width = 9, height = 5, sigma), "sigma $sigma")
            }
        }
    }

    @Test
    fun `the brightest channel does not overflow into its neighbours at the strongest sigma`() {
        for (channel in 0 until 4) {
            val image = IntArray(9 * 5) { 0xFF shl channel * 8 }

            assertContentEquals(image, blurred(image, width = 9, height = 5, STRONGEST_SIGMA), "channel $channel")
        }
    }

    @Test(timeout = 5_000)
    fun `a sigma past the strongest blurs like the strongest`() {
        val image = randomImage(width = 20, height = 10)

        assertContentEquals(
            blurred(image, width = 20, height = 10, STRONGEST_SIGMA),
            blurred(image, width = 20, height = 10, Float.MAX_VALUE),
        )
    }

    @Test
    fun `the order of the channels does not matter`() {
        val image = randomImage(width = 31, height = 17)
        val reordered = IntArray(image.size) { Integer.reverseBytes(image[it]).rotateLeft(8) }

        val blurred = blurred(image, width = 31, height = 17, sigma = 2.3f)

        assertContentEquals(
            IntArray(image.size) { Integer.reverseBytes(blurred[it]).rotateLeft(8) },
            blurred(reordered, width = 31, height = 17, sigma = 2.3f),
        )
    }

    @Test
    fun `a color never exceeds its alpha`() {
        val random = Random(1)
        val image = IntArray(40 * 30) {
            val alpha = random.nextInt(256)
            argb(alpha, random.nextInt(alpha + 1), random.nextInt(alpha + 1), alpha)
        }

        for (sigma in SIGMAS) {
            for (pixel in blurred(image, width = 40, height = 30, sigma)) {
                val alpha = pixel ushr 24
                assertTrue(pixel ushr 16 and 0xFF <= alpha && pixel ushr 8 and 0xFF <= alpha, "sigma $sigma")
                assertEquals(alpha, pixel and 0xFF, "a channel equal to alpha drifted from it at sigma $sigma")
            }
        }
    }

    @Test
    fun `the edge repeats past the image`() {
        val width = 11
        val height = 6
        val margin = 40
        val image = randomImage(width, height)
        val extendedWidth = width + 2 * margin
        val extendedHeight = height + 2 * margin
        val extended = IntArray(extendedWidth * extendedHeight) { index ->
            val x = (index % extendedWidth - margin).coerceIn(0, width - 1)
            val y = (index / extendedWidth - margin).coerceIn(0, height - 1)
            image[y * width + x]
        }

        for (sigma in listOf(0.6f, 3f, 9f)) {
            val expected = blurred(extended, extendedWidth, extendedHeight, sigma)

            assertContentEquals(
                IntArray(image.size) { expected[(it / width + margin) * extendedWidth + it % width + margin] },
                blurred(image, width, height, sigma),
                "sigma $sigma",
            )
        }
    }

    @Test
    fun `a mirrored image blurs into the mirrored result`() {
        val width = 23
        val image = randomImage(width, height = 9)

        for (sigma in SIGMAS) {
            assertContentEquals(
                mirrored(blurred(image, width, height = 9, sigma), width),
                blurred(mirrored(image, width), width, height = 9, sigma),
                "sigma $sigma",
            )
        }
    }

    @Test
    fun `rows and columns blur alike`() {
        val width = 17
        val height = 8
        val image = randomImage(width, height)

        for (sigma in SIGMAS) {
            val blurred = turned(blurred(image, width, height, sigma), width, height)
            val blurredOnceTurned = blurred(turned(image, width, height), height, width, sigma)

            val difference = blurred.indices.maxOf { abs(firstChannel(blurred[it]) - firstChannel(blurredOnceTurned[it])) }
            assertTrue(difference <= 1, "$difference levels apart at sigma $sigma")
        }
    }

    @Test
    fun `the smallest images blur`() {
        assertContentEquals(intArrayOf(WHITE), blurred(intArrayOf(WHITE), width = 1, height = 1, sigma = 10f))

        val line = intArrayOf(BLACK, WHITE)
        val lying = blurred(line, width = 2, height = 1, sigma = 10f)
        val standing = blurred(line, width = 1, height = 2, sigma = 10f)
        assertContentEquals(lying, standing)
        assertEquals(WHITE_LEVEL, firstChannel(lying[0]) + firstChannel(lying[1]))
        assertTrue(firstChannel(lying[0]) in 110..127, "the two pixels were not mixed: ${firstChannel(lying[0])}")
    }

    @Test
    fun `the blur keeps the brightness`() {
        val image = IntArray(64 * 64) { if (it % 64 in 24 until 40 && it / 64 in 24 until 40) WHITE else BLACK }

        val blurred = blurred(image, width = 64, height = 64, sigma = 5f)

        val drift = (blurred.sumOf { firstChannel(it) } - image.sumOf { firstChannel(it) }).toDouble() / image.size
        assertTrue(abs(drift) <= 0.1, "the blur shifted brightness by $drift levels per pixel")
    }

    private companion object {
        const val WHITE = -1
        const val WHITE_LEVEL = 255
        const val EDGE_LINE = 401
        val BLACK = argb(OPAQUE, 0, 0, 0)
        val SIGMAS = listOf(0.3f, 0.8f, 1.7f, 4f, 11f, 30f)

        fun snapshotSigmaOf(hostRadius: Int): Float = sigmaForPlatformRadius(hostRadius.toFloat()) / 4

        fun blurred(image: IntArray, width: Int, height: Int, sigma: Float): IntArray =
            image.copyOf().also { blurPixels(it, width, height, sigma) }

        fun randomImage(width: Int, height: Int): IntArray = Random(7).let { random -> IntArray(width * height) { random.nextInt() } }

        fun mirrored(image: IntArray, width: Int): IntArray =
            IntArray(image.size) { image[it / width * width + width - 1 - it % width] }

        fun turned(image: IntArray, width: Int, height: Int): IntArray =
            IntArray(image.size) { image[it % height * width + it / height] }

        fun firstChannel(pixel: Int): Int = pixel and 0xFF

        fun spreadOfAnEdge(sigma: Float): Float {
            var weight = 0.0
            var weightedSquares = 0.0
            for (level in 200..WHITE_LEVEL) {
                val line = blurred(IntArray(EDGE_LINE) { if (it < EDGE_LINE / 2) 0 else level }, EDGE_LINE, height = 1, sigma)
                for (index in 1 until EDGE_LINE) {
                    val rise = firstChannel(line[index]) - firstChannel(line[index - 1])
                    val distance = index - EDGE_LINE / 2
                    weight += rise
                    weightedSquares += rise.toDouble() * distance * distance
                }
            }
            return sqrt(weightedSquares / weight).toFloat()
        }
    }
}
