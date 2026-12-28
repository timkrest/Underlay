// Copyright 2026 Timofey Krestyanov
// SPDX-License-Identifier: Apache-2.0
package com.timkrest.underlay.edge

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CornerRadiiTest {

    @Test
    fun `a rectangle has square corners`() {
        val corners = Outline.Rectangle(SIZE.toRect()).cornerRadiiOver(SIZE)

        assertEquals(CornerRadii.Square, corners)
        assertEquals(0f, corners?.uniformPx)
    }

    @Test
    fun `equal round corners give their radius`() {
        val outline = Outline.Rounded(RoundRect(SIZE.toRect(), CornerRadius(RADIUS_PX)))

        assertEquals(RADIUS_PX, outline.cornerRadiiOver(SIZE)?.uniformPx)
    }

    @Test
    fun `uneven corners keep a radius each and have no single one`() {
        val roundRect = RoundRect(
            rect = SIZE.toRect(),
            topLeft = CornerRadius(RADIUS_PX),
            topRight = CornerRadius(RADIUS_PX),
            bottomRight = CornerRadius.Zero,
            bottomLeft = CornerRadius.Zero,
        )

        val corners = roundRect.cornerRadiiOver(SIZE)

        assertEquals(CornerRadii(RADIUS_PX, RADIUS_PX, 0f, 0f), corners)
        assertNull(corners?.uniformPx)
    }

    @Test
    fun `elliptical corners have no radii`() {
        val roundRect = RoundRect(SIZE.toRect(), CornerRadius(RADIUS_PX, RADIUS_PX / 2))

        assertNull(roundRect.cornerRadiiOver(SIZE))
    }

    @Test
    fun `a smaller outline has no radii`() {
        val inset = Rect(1f, 1f, SIZE.width - 1f, SIZE.height - 1f)

        assertNull(Outline.Rectangle(inset).cornerRadiiOver(SIZE))
        assertNull(Outline.Rounded(RoundRect(inset, CornerRadius(RADIUS_PX))).cornerRadiiOver(SIZE))
    }

    @Test
    fun `radii that fit stay as they are`() {
        val corners = CornerRadii(RADIUS_PX, RADIUS_PX, 0f, 0f)

        assertEquals(corners, corners.fittedInto(SIZE))
    }

    @Test
    fun `radii too large for a side shrink together`() {
        val pill = CornerRadii(SIZE.height, SIZE.height, SIZE.height, SIZE.height)

        assertEquals(SIZE.width / 2, pill.fittedInto(SIZE).uniformPx)
    }

    private companion object {
        const val RADIUS_PX = 24f
        val SIZE = Size(320f, 480f)
    }
}
