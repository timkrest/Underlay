// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.luminance

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Test
import kotlin.test.assertEquals

class AverageColorTest {

    @Test
    fun `one color is its own average`() {
        val pixels = IntArray(12) { Color.Red.toArgb() }

        assertEquals(Color.Red, averageColorOf(pixels))
    }

    @Test
    fun `the average weighs colors by how many pixels they take`() {
        val pixels = IntArray(4) { if (it == 0) Color.White.toArgb() else Color.Black.toArgb() }

        assertEquals(Color(0.25f, 0.25f, 0.25f), averageColorOf(pixels))
    }

    @Test
    fun `channels are averaged apart`() {
        val pixels = intArrayOf(Color.Red.toArgb(), Color.Blue.toArgb())

        assertEquals(Color(0.5f, 0f, 0.5f), averageColorOf(pixels))
    }
}
