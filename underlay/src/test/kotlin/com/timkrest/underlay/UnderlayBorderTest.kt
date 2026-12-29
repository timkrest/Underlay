// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class UnderlayBorderTest {

    @Test
    fun `a border without a width or a brightening is no border`() {
        assertNull(UnderlayBorder(width = 0.dp, brightening = 0.4f).lookIn(Density(2f)))
        assertNull(UnderlayBorder(width = 1.dp, brightening = 0f).lookIn(Density(2f)))
    }

    @Test
    fun `a width or a brightening out of range is rejected`() {
        listOf((-1).dp, Dp.Unspecified, Dp.Infinity).forEach { width ->
            assertFailsWith<IllegalArgumentException>("width $width was let through") { UnderlayBorder(width, brightening = 0.4f) }
        }
        listOf(-0.01f, 1.01f, Float.NaN).forEach { brightening ->
            assertFailsWith<IllegalArgumentException>("$brightening was let through") { UnderlayBorder(1.dp, brightening) }
        }
    }

    @Test
    fun `borders of the same width and brightening are the same border`() {
        assertEquals(UnderlayBorder(1.dp, 0.4f), UnderlayBorder(1.dp, 0.4f))
        assertEquals(UnderlayBorder(1.dp, 0.4f).hashCode(), UnderlayBorder(1.dp, 0.4f).hashCode())
        assertNotEquals(UnderlayBorder(1.dp, 0.4f), UnderlayBorder(2.dp, 0.4f))
        assertNotEquals(UnderlayBorder(1.dp, 0.4f), UnderlayBorder(1.dp, 0.5f))
    }
}
