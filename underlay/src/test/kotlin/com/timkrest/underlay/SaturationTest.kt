// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import com.timkrest.underlay.snapshot.requireSaturation
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SaturationTest {

    @Test
    fun `any saturation from 0 up is accepted`() {
        listOf(0f, 1f, 1.8f).forEach { saturation -> assertEquals(saturation, requireSaturation(saturation)) }
    }

    @Test
    fun `a negative or not finite saturation is rejected`() {
        listOf(-0.01f, Float.NaN, Float.POSITIVE_INFINITY).forEach { saturation ->
            assertFailsWith<IllegalArgumentException>("saturation $saturation was let through") { requireSaturation(saturation) }
        }
    }
}
