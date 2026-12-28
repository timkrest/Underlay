// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay

import com.timkrest.underlay.backdrop.BlurRadius
import org.junit.Test
import kotlin.test.assertEquals

class UnderlayProgressTest {

    @Test
    fun `a value past either end stays at that end`() {
        assertEquals(0f, UnderlayProgress.of(-0.2f).fraction)
        assertEquals(1f, UnderlayProgress.of(1.3f).fraction)
        assertEquals(1f, UnderlayProgress.of(Float.POSITIVE_INFINITY).fraction)
    }

    @Test
    fun `a gesture without a position yet has not started`() {
        assertEquals(0f, UnderlayProgress.of(Float.NaN).fraction)
    }

    @Test
    fun `the radius and the paints grow with the progress`() {
        val half = UnderlayProgress.of(0.5f)

        assertEquals(24, half.radiusOf(BlurRadius.ofPx(48f)).windowPx)
        assertEquals(100, half.alphaOf(200))
        assertEquals(BlurRadius.None, UnderlayProgress.of(0f).radiusOf(BlurRadius.ofPx(48f)))
    }

    @Test
    fun `the saturation moves away from the host's own with the progress`() {
        assertEquals(1f, UnderlayProgress.of(0f).saturationOf(1.8f))
        assertEquals(1.4f, UnderlayProgress.of(0.5f).saturationOf(1.8f), 0.001f)
        assertEquals(0f, UnderlayProgress.Complete.saturationOf(0f))
        assertEquals(1f, UnderlayProgress.of(0.3f).saturationOf(1f))
    }

    @Test
    fun `the snapshot is opaque once the blur hides its pixels`() {
        val radius = BlurRadius.ofPx(48f)

        assertEquals(0f, UnderlayProgress.of(0f).snapshotOpacity(radius))
        assertEquals(0.5f, UnderlayProgress.of(4f / 48f).snapshotOpacity(radius), 0.001f)
        assertEquals(1f, UnderlayProgress.of(8f / 48f).snapshotOpacity(radius), 0.001f)
        assertEquals(1f, UnderlayProgress.Complete.snapshotOpacity(radius))
    }

    @Test
    fun `a radius too small to hide the pixels fades in over the whole gesture`() {
        val radius = BlurRadius.ofPx(4f)

        assertEquals(0.5f, UnderlayProgress.of(0.5f).snapshotOpacity(radius))
        assertEquals(1f, UnderlayProgress.Complete.snapshotOpacity(radius))
        assertEquals(0.5f, UnderlayProgress.of(0.5f).snapshotOpacity(BlurRadius.None))
    }
}
