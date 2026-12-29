// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ArgumentsTest {

    @Test
    fun `a fraction from 0 to 1 is accepted`() {
        listOf(0f, 0.5f, 1f).forEach { fraction -> assertEquals(fraction, requireFraction("noise", fraction)) }
    }

    @Test
    fun `a fraction outside 0 to 1 is rejected`() {
        listOf(-0.01f, 1.01f, Float.NaN).forEach { fraction ->
            assertFailsWith<IllegalArgumentException>("$fraction was let through") { requireFraction("noise", fraction) }
        }
    }

    @Test
    fun `any value from 0 up is accepted`() {
        listOf(0f, 1f, 1.8f).forEach { value -> assertEquals(value, requireNotNegative("saturation", value)) }
    }

    @Test
    fun `a negative or not finite value is rejected`() {
        listOf(-0.01f, Float.NaN, Float.POSITIVE_INFINITY).forEach { value ->
            assertFailsWith<IllegalArgumentException>("$value was let through") { requireNotNegative("saturation", value) }
        }
    }
}
