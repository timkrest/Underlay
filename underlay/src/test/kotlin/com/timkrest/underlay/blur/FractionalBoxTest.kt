// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.blur

import org.junit.Test
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FractionalBoxTest {

    @Test
    fun `three boxes spread by the requested sigma`() {
        for (hostRadius in 3..200) {
            val sigma = sigmaForPlatformRadius(hostRadius.toFloat()) / 4

            assertEquals(1.0, spreadOfThree(FractionalBox(sigma)) / sigma, 0.001, "radius $hostRadius, sigma $sigma")
            if (sigma >= HALVING_FROM_SIGMA) {
                val halvedSigma = sigmaOnHalvedPixels(sigma)
                assertEquals(1.0, spreadOfThree(FractionalBox(halvedSigma)) / halvedSigma, 0.001, "radius $hostRadius, halved")
            }
        }
    }

    @Test
    fun `the spread never shrinks while sigma grows`() {
        var previous = 0.0
        for (step in 0..(STRONGEST_SIGMA * STEPS_PER_SIGMA).toInt()) {
            val spread = spreadOfThree(FractionalBox(step.toFloat() / STEPS_PER_SIGMA))

            assertTrue(spread >= previous, "sigma ${step.toFloat() / STEPS_PER_SIGMA} spreads by $spread after $previous")
            previous = spread
        }
    }

    @Test
    fun `the weights add up to a whole and fit a lane at every sigma`() {
        for (step in 0..(STRONGEST_SIGMA * STEPS_PER_SIGMA).toInt()) {
            val box = FractionalBox(step.toFloat() / STEPS_PER_SIGMA)
            val innerPixels = 2L * box.radius + 1

            assertTrue(box.innerWeight > 0 && box.edgeWeight >= 0)
            assertEquals(WHOLE_WEIGHT, innerPixels * box.innerWeight + 2 * box.edgeWeight)
            assertTrue(innerPixels * BRIGHTEST_FINE_LEVEL < LANE_LIMIT, "the sum over $innerPixels pixels overflows")
        }
        assertTrue(BRIGHTEST_FINE_LEVEL * WHOLE_WEIGHT + WHOLE_WEIGHT / 2 < LANE_LIMIT, "the weighted sum overflows")
    }

    private companion object {
        const val STEPS_PER_SIGMA = 1_000
        const val BRIGHTEST_FINE_LEVEL = 255L shl 8
        const val LANE_LIMIT = 1L shl 32

        fun spreadOfThree(box: FractionalBox): Double {
            val inner = (-box.radius..box.radius).sumOf { it.toDouble() * it * box.innerWeight }
            val edges = 2.0 * box.reach * box.reach * box.edgeWeight
            return sqrt(3 * (inner + edges) / WHOLE_WEIGHT)
        }
    }
}
