// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.timkrest.underlay.backdrop.BlurRadius
import com.timkrest.underlay.edge.EdgeLook
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class UnderlayEdgeTest {

    @Test
    fun `an edge is measured in the density it is drawn in`() {
        val look = UnderlayEdge(width = 14.dp, refraction = 10.dp, blurRadius = 2.dp, dispersion = 0.5f).lookIn(Density(2f))

        assertEquals(EdgeLook(widthPx = 28f, refractionPx = 20f, blurRadius = BlurRadius.ofPx(4f), dispersion = 0.5f), look)
    }

    @Test
    fun `an edge without a width is no edge`() {
        assertNull(UnderlayEdge(width = 0.dp).lookIn(Density(2f)))
    }

    @Test
    fun `a negative or missing length is rejected`() {
        listOf((-1).dp, Dp.Unspecified, Dp.Infinity).forEach { length ->
            assertFailsWith<IllegalArgumentException>("width $length was let through") { UnderlayEdge(width = length) }
            assertFailsWith<IllegalArgumentException>("refraction $length was let through") { UnderlayEdge(refraction = length) }
            assertFailsWith<IllegalArgumentException>("blurRadius $length was let through") { UnderlayEdge(blurRadius = length) }
        }
    }

    @Test
    fun `a dispersion outside 0 to 1 is rejected`() {
        listOf(-0.01f, 1.01f, Float.NaN).forEach { dispersion ->
            assertFailsWith<IllegalArgumentException>("$dispersion was let through") { UnderlayEdge(dispersion = dispersion) }
        }
    }

    @Test
    fun `edges of the same lengths and dispersion are the same edge`() {
        assertEquals(UnderlayEdge(), UnderlayEdge(width = 14.dp))
        assertEquals(UnderlayEdge().hashCode(), UnderlayEdge(width = 14.dp).hashCode())
        assertNotEquals(UnderlayEdge(), UnderlayEdge(refraction = 11.dp))
        assertNotEquals(UnderlayEdge(), UnderlayEdge(dispersion = 0.1f))
    }

    @Test
    fun `the edge bends and blurs more as the gesture goes on`() {
        val full = EdgeLook(widthPx = 28f, refractionPx = 20f, blurRadius = BlurRadius.ofPx(4f), dispersion = 0.5f)

        assertEquals(EdgeLook(28f, 10f, BlurRadius.ofPx(2f), dispersion = 0.5f), UnderlayProgress.of(0.5f).edgeOf(full))
        assertEquals(full, UnderlayProgress.Complete.edgeOf(full))
    }
}
