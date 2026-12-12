// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class NoiseTest {

    @Test
    fun `noise from 0 to 1 is accepted`() {
        assertEquals(0f, requireNoise(0f))
        assertEquals(1f, requireNoise(1f))
    }

    @Test
    fun `noise outside 0 to 1 is rejected`() {
        listOf(-0.01f, 1.01f, Float.NaN).forEach { noise ->
            assertFailsWith<IllegalArgumentException>("noise $noise was let through") { requireNoise(noise) }
        }
    }
}
